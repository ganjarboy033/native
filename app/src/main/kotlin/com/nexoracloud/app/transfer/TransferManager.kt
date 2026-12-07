package com.nexoracloud.app.transfer

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.ContextCompat
import com.nexoracloud.app.data.tdlib.CloudFile
import com.nexoracloud.app.data.tdlib.TdRepository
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
) {
    val active: Boolean get() = status == TransferStatus.QUEUED || status == TransferStatus.RUNNING
    val fraction: Float get() = if (total > 0) (done.toFloat() / total).coerceIn(0f, 1f) else 0f
}

data class UploadRequest(val uri: Uri, val name: String, val folder: String, val chatId: Long, val size: Long)

/** Antrean unggah/unduh (maks 2 paralel) + foreground service agar tetap jalan saat app ditutup. */
class TransferManager(context: Context, private val td: TdRepository) {
    private val ctx = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val gate = Semaphore(2)
    private val jobs = ConcurrentHashMap<String, Job>()
    private val retryers = ConcurrentHashMap<String, () -> Unit>()
    private val counter = AtomicLong(0)

    private val _transfers = MutableStateFlow<List<Transfer>>(emptyList())
    val transfers: StateFlow<List<Transfer>> = _transfers.asStateFlow()

    /** Naik setiap kali daftar cloud berubah (unggah selesai) agar layar Cloud memuat ulang. */
    private val _changeTick = MutableStateFlow(0)
    val changeTick: StateFlow<Int> = _changeTick.asStateFlow()

    private fun patch(id: String, f: (Transfer) -> Transfer) =
        _transfers.update { list -> list.map { if (it.id == id) f(it) else it } }

    private fun newId(prefix: String) = "${prefix}_${System.currentTimeMillis()}_${counter.incrementAndGet()}"

    /** Membatasi laju update progres (maks ~5x/detik per transfer). */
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

    fun enqueueUploads(requests: List<UploadRequest>) {
        requests.forEach { r ->
            val id = newId("up")
            _transfers.update { it + Transfer(id, r.name, true, 0L, r.size, TransferStatus.QUEUED) }
            retryers[id] = { enqueueUploads(listOf(r)) }
            jobs[id] = scope.launch {
                gate.withPermit {
                    patch(id) { it.copy(status = TransferStatus.RUNNING) }
                    try {
                        td.uploadFile(r.chatId, r.uri, r.name, r.folder, throttled(id))
                        patch(id) { it.copy(status = TransferStatus.DONE, done = it.total.coerceAtLeast(it.done)) }
                        _changeTick.update { it + 1 }
                    } catch (e: CancellationException) {
                        patch(id) { it.copy(status = TransferStatus.CANCELED) }
                        throw e
                    } catch (e: Exception) {
                        patch(id) { it.copy(status = TransferStatus.FAILED, error = e.message ?: "Gagal mengunggah") }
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
                    patch(id) {
                        it.copy(
                            status = TransferStatus.DONE, done = res.sizeBytes, total = res.sizeBytes,
                            savedUri = res.downloadsUri.ifEmpty { null },
                        )
                    }
                } catch (e: CancellationException) {
                    patch(id) { it.copy(status = TransferStatus.CANCELED) }
                    throw e
                } catch (e: Exception) {
                    patch(id) { it.copy(status = TransferStatus.FAILED, error = e.message ?: "Gagal mengunduh") }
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

    fun clearFinished() {
        _transfers.update { list -> list.filter { it.active } }
    }

    fun notifyCloudChanged() = _changeTick.update { it + 1 }

    private fun ensureService() {
        runCatching { ContextCompat.startForegroundService(ctx, Intent(ctx, TransferService::class.java)) }
    }
}
