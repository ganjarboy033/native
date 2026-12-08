package com.nexoracloud.app.transfer

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.ContextCompat
import com.nexoracloud.app.data.SettingsStore
import com.nexoracloud.app.data.cloud.DriveApi
import com.nexoracloud.app.data.cloud.GitHubApi
import com.nexoracloud.app.data.cloud.RemoteFile
import com.nexoracloud.app.data.store.ActivityLog
import com.nexoracloud.app.data.tdlib.CloudFile
import com.nexoracloud.app.data.tdlib.TdRepository
import com.nexoracloud.app.util.copyToDownloads
import com.nexoracloud.app.util.mimeFromName
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong
import kotlin.coroutines.cancellation.CancellationException

enum class TransferStatus { QUEUED, RUNNING, DONE, FAILED, CANCELED }

data class Transfer(
    val id: String,
    val name: String,
    val upload: Boolean,
    val done: Long = 0L,
    val total: Long = 0L,
    val status: TransferStatus = TransferStatus.QUEUED,
    val error: String? = null,
    val savedUri: String? = null,
    val mime: String = "",
    val target: String = "telegram",
) {
    val active: Boolean get() = status == TransferStatus.QUEUED || status == TransferStatus.RUNNING
    val fraction: Float get() = if (total > 0) (done.toFloat() / total).coerceIn(0f, 1f) else 0f
}

/** target: "telegram" | "gdrive" | "github" */
data class UploadRequest(
    val uri: Uri, val name: String, val folder: String, val chatId: Long, val size: Long,
    val target: String = "telegram", val mime: String = "",
)

private fun joinPath(vararg parts: String) = parts.map { it.trim('/') }.filter { it.isNotEmpty() }.joinToString("/")

/** Antrean unggah/unduh (maks 2 paralel) untuk Telegram, Google Drive & GitHub + foreground service. */
class TransferManager(context: Context, private val td: TdRepository, private val log: ActivityLog) {
    private val ctx = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val gate = Semaphore(2)
    private val jobs = ConcurrentHashMap<String, Job>()
    private val retryers = ConcurrentHashMap<String, () -> Unit>()
    private val counter = AtomicLong(0)

    private val _transfers = MutableStateFlow<List<Transfer>>(emptyList())
    val transfers: StateFlow<List<Transfer>> = _transfers.asStateFlow()

    private val _changeTick = MutableStateFlow(0)
    val changeTick: StateFlow<Int> = _changeTick.asStateFlow()

    private fun patch(id: String, f: (Transfer) -> Transfer) =
        _transfers.update { list -> list.map { if (it.id == id) f(it) else it } }

    private fun newId(prefix: String) = "${prefix}_${System.currentTimeMillis()}_${counter.incrementAndGet()}"

    private fun throttled(id: String): (Long, Long) -> Unit {
        var last = 0L
        return { done, total ->
            val now = System.currentTimeMillis()
            if (now - last >= 200 || done >= total) {
                last = now
                patch(id) { it.copy(done = done, total = total) }
            }
        }
    }

    private fun targetLabel(t: String) = when (t) { "gdrive" -> "Google Drive"; "github" -> "GitHub"; else -> "Telegram" }

    /** Unggah langsung (dipakai antrean & worker auto-backup). */
    suspend fun uploadNow(r: UploadRequest, progress: (Long, Long) -> Unit = { _, _ -> }) = doUpload(r, progress)

    private suspend fun doUpload(r: UploadRequest, progress: (Long, Long) -> Unit) {
        val s = SettingsStore(ctx)
        when (r.target) {
            "gdrive" -> DriveApi.upload(
                ctx, s.str("gdrive_token"), r.uri, r.name, r.mime.ifEmpty { mimeFromName(r.name) },
                joinPath(s.str("gdrive_folder", "Nexora"), r.folder), r.size, progress,
            )
            "github" -> {
                GitHubApi.putFile(
                    ctx, s.str("gh_repo"), s.str("gh_branch", "main"), s.str("gh_token"),
                    joinPath(s.str("gh_folder", "Nexora"), r.folder, r.name), r.uri, "Unggah ${r.name} via Nexora", s.str("gh_api"),
                )
                progress(r.size.coerceAtLeast(1), r.size.coerceAtLeast(1))
            }
            else -> td.uploadFile(r.chatId, r.uri, r.name, r.folder, progress)
        }
    }

    fun enqueueUploads(requests: List<UploadRequest>) {
        requests.forEach { r ->
            val id = newId("up")
            _transfers.update { it + Transfer(id, r.name, true, 0L, r.size, TransferStatus.QUEUED, target = r.target) }
            retryers[id] = { enqueueUploads(listOf(r)) }
            jobs[id] = scope.launch {
                gate.withPermit {
                    patch(id) { it.copy(status = TransferStatus.RUNNING) }
                    try {
                        doUpload(r, throttled(id))
                        patch(id) { it.copy(status = TransferStatus.DONE, done = it.total.coerceAtLeast(it.done)) }
                        log.ok("Unggah ${r.name} → ${targetLabel(r.target)} selesai")
                        _changeTick.update { it + 1 }
                    } catch (e: CancellationException) {
                        patch(id) { it.copy(status = TransferStatus.CANCELED) }
                        throw e
                    } catch (e: Exception) {
                        patch(id) { it.copy(status = TransferStatus.FAILED, error = e.message ?: "Gagal mengunggah") }
                        log.warn("Unggah ${r.name} gagal: ${e.message}")
                    }
                }
            }.also { job -> job.invokeOnCompletion { jobs.remove(id) } }
        }
        ensureService()
    }

    fun enqueueDownload(file: CloudFile) {
        val id = newId("dl")
        _transfers.update { it + Transfer(id, file.name, false, 0L, file.sizeBytes, TransferStatus.QUEUED, mime = file.mime) }
        retryers[id] = { enqueueDownload(file) }
        jobs[id] = scope.launch {
            gate.withPermit {
                patch(id) { it.copy(status = TransferStatus.RUNNING) }
                try {
                    val res = td.downloadFile(file.fileId, file.name, file.mime, true, throttled(id))
                    patch(id) { it.copy(status = TransferStatus.DONE, done = res.sizeBytes, total = res.sizeBytes, savedUri = res.downloadsUri.ifEmpty { null }) }
                    log.ok("Unduh ${file.name} selesai")
                } catch (e: CancellationException) {
                    patch(id) { it.copy(status = TransferStatus.CANCELED) }
                    throw e
                } catch (e: Exception) {
                    patch(id) { it.copy(status = TransferStatus.FAILED, error = e.message ?: "Gagal mengunduh") }
                    log.warn("Unduh ${file.name} gagal: ${e.message}")
                }
            }
        }.also { job -> job.invokeOnCompletion { jobs.remove(id) } }
        ensureService()
    }

    /** Unduh dari Google Drive / GitHub ke Download/Nexora Cloud. */
    fun enqueueRemoteDownload(f: RemoteFile) {
        val id = newId("dl")
        _transfers.update { it + Transfer(id, f.name, false, 0L, f.sizeBytes, TransferStatus.QUEUED, mime = f.mime, target = f.source) }
        retryers[id] = { enqueueRemoteDownload(f) }
        jobs[id] = scope.launch {
            gate.withPermit {
                patch(id) { it.copy(status = TransferStatus.RUNNING) }
                val tmp = File(ctx.cacheDir, "remote_dl").also { it.mkdirs() }.let { File(it, "${System.nanoTime()}_${f.name}") }
                try {
                    val s = SettingsStore(ctx)
                    val prog = throttled(id)
                    if (f.source == "gdrive") DriveApi.download(s.str("gdrive_token"), f.id, f.mime, tmp, prog)
                    else GitHubApi.download(s.str("gh_repo"), s.str("gh_branch", "main"), s.str("gh_token"), f.id, tmp, s.str("gh_api"), prog)
                    val uri = withContext(Dispatchers.IO) { copyToDownloads(ctx, tmp, f.name, f.mime) }
                    patch(id) { it.copy(status = TransferStatus.DONE, done = tmp.length(), total = tmp.length(), savedUri = uri) }
                    log.ok("Unduh ${f.name} dari ${targetLabel(f.source)} selesai")
                } catch (e: CancellationException) {
                    patch(id) { it.copy(status = TransferStatus.CANCELED) }
                    throw e
                } catch (e: Exception) {
                    patch(id) { it.copy(status = TransferStatus.FAILED, error = e.message ?: "Gagal mengunduh") }
                    log.warn("Unduh ${f.name} gagal: ${e.message}")
                } finally {
                    tmp.delete()
                }
            }
        }.also { job -> job.invokeOnCompletion { jobs.remove(id) } }
        ensureService()
    }

    fun cancel(id: String) {
        jobs[id]?.cancel()
        patch(id) { if (it.active) it.copy(status = TransferStatus.CANCELED) else it }
    }

    fun retry(id: String) {
        val action = retryers.remove(id) ?: return
        _transfers.update { list -> list.filterNot { it.id == id } }
        action()
    }

    fun clearFinished() { _transfers.update { list -> list.filter { it.active } } }

    fun notifyCloudChanged() = _changeTick.update { it + 1 }

    private fun ensureService() {
        runCatching { ContextCompat.startForegroundService(ctx, Intent(ctx, TransferService::class.java)) }
    }
}
