package com.nexoracloud.app.data.tdlib

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Base64
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.drinkless.tdlib.Client
import org.drinkless.tdlib.TdApi
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

private class SendOutcome(val message: TdApi.Message?, val error: String?)

/**
 * Pengganti NexoraTdlibPlugin.java: seluruh logika TDLib (login, channel, riwayat,
 * unggah, unduh, hapus) sebagai Kotlin murni + coroutine, tanpa Capacitor/WebView.
 */
class TdRepository(context: Context) {
    private val ctx = context.applicationContext
    private val prefs = ctx.getSharedPreferences("nexora_tdlib_prefs", Context.MODE_PRIVATE)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lock = Any()
    private val parametersSent = AtomicBoolean(false)

    private val sendWaiters = ConcurrentHashMap<Long, CompletableDeferred<SendOutcome>>()
    private val earlyOutcomes = ConcurrentHashMap<Long, SendOutcome>()
    private val progress = ConcurrentHashMap<Int, (uploaded: Long, downloaded: Long, total: Long) -> Unit>()

    @Volatile private var client: Client? = null
    @Volatile private var needParameters = false
    @Volatile private var wipeOnClose = false
    @Volatile private var restartOnClose = true
    @Volatile private var cfgApiId = 0
    @Volatile private var cfgApiHash = ""
    @Volatile private var cfgUseTestDc = false

    private val _auth = MutableStateFlow(AuthState(linked = isNativeLinked()))
    val auth: StateFlow<AuthState> = _auth.asStateFlow()

    // ---------------------------------------------------------------- util

    private fun isNativeLinked(): Boolean = try {
        Class.forName("org.drinkless.tdlib.Client")
        Class.forName("org.drinkless.tdlib.TdApi")
        System.loadLibrary("tdjni")
        true
    } catch (_: Throwable) {
        false
    }

    private fun dbKey(): ByteArray {
        val saved = prefs.getString("tdlib_db_aes_b64", "") ?: ""
        if (saved.isNotEmpty()) {
            runCatching { Base64.decode(saved, Base64.NO_WRAP) }.getOrNull()?.let { if (it.size == 32) return it }
        }
        val fresh = ByteArray(32).also { SecureRandom().nextBytes(it) }
        prefs.edit().putString("tdlib_db_aes_b64", Base64.encodeToString(fresh, Base64.NO_WRAP)).apply()
        return fresh
    }

    private fun setState(block: (AuthState) -> AuthState) = _auth.update(block)

    /** Memanggil fungsi TDLib dan menunggu hasilnya (melempar IOException bila TDLib mengembalikan Error). */
    private suspend fun <T : TdApi.Object> call(fn: TdApi.Function<T>, timeoutMs: Long = 45_000): T {
        val active = client ?: throw IllegalStateException("TDLib belum aktif.")
        return withTimeout(timeoutMs) {
            suspendCancellableCoroutine<T> { cont ->
                active.send(fn) { res ->
                    if (res is TdApi.Error) {
                        cont.resumeWithException(IOException("Telegram [${res.code}]: ${res.message}"))
                    } else {
                        @Suppress("UNCHECKED_CAST")
                        cont.resume(res as T)
                    }
                }
            }
        }
    }

    private suspend fun resolveTargetChatId(chatId: Long): Long {
        if (chatId != 0L) return chatId
        val known = _auth.value.selfChatId
        if (known != 0L) return known
        val me = call(TdApi.GetMe(), 30_000)
        val chat = call(TdApi.CreatePrivateChat(me.id, false), 30_000)
        setState { it.copy(selfChatId = chat.id) }
        return chat.id
    }

    // ------------------------------------------------------------- updates

    private fun onUpdate(update: TdApi.Object) {
        when (update) {
            is TdApi.UpdateAuthorizationState -> handleAuthorization(update.authorizationState)
            is TdApi.UpdateFile -> {
                val f = update.file ?: return
                val total = if (f.size > 0L) f.size else f.expectedSize
                val up = f.remote?.uploadedSize ?: 0L
                val down = f.local?.downloadedSize ?: 0L
                progress[f.id]?.invoke(up, down, total)
            }
            is TdApi.UpdateMessageSendSucceeded -> deliver(update.oldMessageId, SendOutcome(update.message, null))
            is TdApi.UpdateMessageSendFailed ->
                deliver(update.oldMessageId, SendOutcome(null, update.error?.message ?: "Telegram menolak unggahan."))
            else -> Unit
        }
    }

    private fun deliver(oldId: Long, outcome: SendOutcome) {
        val waiter = sendWaiters[oldId]
        if (waiter != null) waiter.complete(outcome) else earlyOutcomes[oldId] = outcome
    }

    private fun handleAuthorization(st: TdApi.AuthorizationState) {
        when (st) {
            is TdApi.AuthorizationStateWaitTdlibParameters -> {
                needParameters = true
                trySendParameters()
            }
            is TdApi.AuthorizationStateWaitPhoneNumber -> setState { it.copy(step = "WaitPhoneNumber", qrLink = "", error = "") }
            is TdApi.AuthorizationStateWaitCode -> {
                val p = st.codeInfo?.phoneNumber
                setState { it.copy(step = "WaitCode", phone = if (!p.isNullOrEmpty()) p else it.phone, error = "") }
            }
            is TdApi.AuthorizationStateWaitOtherDeviceConfirmation ->
                setState { it.copy(step = "WaitQr", qrLink = st.link ?: "", error = "") }
            is TdApi.AuthorizationStateWaitPassword ->
                setState { it.copy(step = "WaitPassword", passwordHint = st.passwordHint ?: "", error = "") }
            is TdApi.AuthorizationStateWaitRegistration -> setState { it.copy(step = "WaitRegistration", error = "") }
            is TdApi.AuthorizationStateReady -> {
                setState { it.copy(step = "Ready", qrLink = "", error = "") }
                scope.launch {
                    runCatching {
                        val me = call(TdApi.GetMe(), 30_000)
                        val full = "${me.firstName ?: ""} ${me.lastName ?: ""}".trim()
                        val uname = me.usernames?.editableUsername.orEmpty()
                        val chat = call(TdApi.CreatePrivateChat(me.id, false), 30_000)
                        setState {
                            it.copy(
                                displayName = full.ifEmpty { "Telegram User" },
                                username = if (uname.isNotEmpty()) "@$uname" else "",
                                selfChatId = chat.id,
                            )
                        }
                    }
                }
            }
            is TdApi.AuthorizationStateLoggingOut -> setState { it.copy(step = "LoggingOut") }
            is TdApi.AuthorizationStateClosed -> onClosed()
            else -> Unit
        }
    }

    private fun onClosed() {
        synchronized(lock) {
            client = null
            needParameters = false
            parametersSent.set(false)
        }
        if (wipeOnClose) {
            wipeOnClose = false
            deleteRecursive(File(ctx.filesDir, "tdlib"))
        }
        if (restartOnClose && cfgApiId > 0 && cfgApiHash.length == 32) {
            scope.launch { startInternal() }
        } else {
            setState { it.copy(step = "LoggedOut", displayName = "", username = "", selfChatId = 0L) }
        }
    }

    private fun trySendParameters() {
        val active = client ?: return
        if (!needParameters || !parametersSent.compareAndSet(false, true)) return
        if (cfgApiId <= 0 || cfgApiHash.trim().length != 32) {
            setState { it.copy(step = "MissingCredentials", error = "API ID atau API Hash Telegram belum valid.") }
            return
        }
        val root = File(ctx.filesDir, "tdlib")
        val suffix = if (cfgUseTestDc) "_test" else ""
        val dbDir = File(root, "db$suffix").also { it.mkdirs() }
        val filesDir = File(root, "files$suffix").also { it.mkdirs() }

        val params = TdApi.SetTdlibParameters()
        params.useTestDc = cfgUseTestDc
        params.databaseDirectory = dbDir.absolutePath
        params.filesDirectory = filesDir.absolutePath
        params.databaseEncryptionKey = dbKey()
        params.useFileDatabase = true
        params.useChatInfoDatabase = true
        params.useMessageDatabase = true
        params.useSecretChats = false
        params.apiId = cfgApiId
        params.apiHash = cfgApiHash.trim()
        params.systemLanguageCode = Locale.getDefault().language
        params.deviceModel = Build.MODEL ?: "Android"
        params.systemVersion = Build.VERSION.RELEASE ?: "14"
        params.applicationVersion = "6.0.0"

        active.send(params) { res ->
            if (res is TdApi.Error) {
                if (res.code == 401 || (res.message ?: "").lowercase(Locale.US).contains("encryption")) {
                    wipeOnClose = true
                    active.send(TdApi.Close()) { }
                } else {
                    setState { it.copy(step = "Error", error = res.message ?: "Gagal SetTdlibParameters") }
                }
            }
        }
    }

    private fun startInternal() {
        synchronized(lock) {
            if (client != null) {
                trySendParameters()
                return
            }
            if (!isNativeLinked()) {
                setState {
                    it.copy(
                        step = "NativeUnavailable",
                        error = "libtdjni.so tidak tersedia untuk ABI perangkat (${Build.SUPPORTED_ABIS.joinToString()}).",
                    )
                }
                return
            }
            needParameters = false
            parametersSent.set(false)
            restartOnClose = true
            try {
                val c = Client.create(Client.ResultHandler { obj -> onUpdate(obj) }, null, null)
                client = c
                val lvl = TdApi.SetLogVerbosityLevel()
                lvl.newVerbosityLevel = 1
                c.send(lvl) { }
            } catch (t: Throwable) {
                client = null
                setState { it.copy(step = "Error", error = t.message ?: t.javaClass.simpleName) }
                return
            }
        }
        trySendParameters()
    }

    // ----------------------------------------------------------- auth API

    /** Menyalakan TDLib. Sesi yang tersimpan otomatis dilanjutkan. */
    fun start(apiId: Int, apiHash: String, useTestDc: Boolean = false, proxy: ProxyConfig? = null) {
        require(apiId > 0 && apiHash.trim().length == 32) {
            "Telegram API ID (angka) & API Hash (32 karakter hex) wajib diisi."
        }
        cfgApiId = apiId
        cfgApiHash = apiHash.trim()
        cfgUseTestDc = useTestDc
        scope.launch {
            startInternal()
            if (proxy != null && proxy.host.isNotBlank() && client != null) {
                runCatching {
                    when (proxy.type) {
                        "socks5" -> call(
                            TdApi.AddProxy(TdApi.Proxy(proxy.host.trim(), proxy.port, TdApi.ProxyTypeSocks5(proxy.user, proxy.pass)), true, "Nexora"),
                            15_000,
                        )
                        "mtproto" -> call(
                            TdApi.AddProxy(TdApi.Proxy(proxy.host.trim(), proxy.port, TdApi.ProxyTypeMtproto(proxy.secret)), true, "Nexora"),
                            15_000,
                        )
                        else -> Unit
                    }
                }
            }
        }
    }

    suspend fun submitPhone(phone: String) {
        require(phone.isNotBlank()) { "Nomor telepon wajib diisi." }
        setState { it.copy(phone = phone.trim()) }
        call(TdApi.SetAuthenticationPhoneNumber(phone.trim(), null))
    }

    suspend fun submitCode(code: String) {
        require(code.isNotBlank()) { "Kode OTP wajib diisi." }
        call(TdApi.CheckAuthenticationCode(code.trim()))
    }

    suspend fun submitPassword(password: String) {
        require(password.isNotEmpty()) { "Kata sandi 2FA wajib diisi." }
        call(TdApi.CheckAuthenticationPassword(password))
    }

    suspend fun requestQr() {
        call(TdApi.RequestQrCodeAuthentication(longArrayOf()))
    }

    suspend fun registerUser(first: String, last: String) {
        require(first.isNotBlank()) { "Nama depan wajib diisi." }
        call(TdApi.RegisterUser(first.trim(), last.trim(), false))
    }

    suspend fun logout() {
        call(TdApi.LogOut())
    }

    fun resetSession() {
        scope.launch {
            wipeOnClose = true
            val c = client
            if (c != null) c.send(TdApi.Close()) { } else deleteRecursive(File(ctx.filesDir, "tdlib"))
        }
    }

    // ------------------------------------------------------------- chats

    private suspend fun describeChat(cid: Long): CloudChat? {
        val c = call(TdApi.GetChat(cid), 15_000)
        var type = "channel"
        var canPost = false
        var members = 1
        val topics = ArrayList<String>()
        when (val t = c.type) {
            is TdApi.ChatTypeSupergroup -> {
                val sg = call(TdApi.GetSupergroup(t.supergroupId), 15_000)
                members = sg.memberCount
                val isForum = sg.isForum
                type = if (isForum) "forum" else if (t.isChannel) "channel" else "supergroup"
                when (val st = sg.status) {
                    is TdApi.ChatMemberStatusCreator -> canPost = true
                    is TdApi.ChatMemberStatusAdministrator -> canPost = !t.isChannel || (st.rights?.canPostMessages == true)
                    is TdApi.ChatMemberStatusMember -> canPost = !t.isChannel
                    else -> Unit
                }
                if (isForum) {
                    runCatching {
                        val ft = call(TdApi.GetForumTopics(cid, "", 0, 0L, 0, 50), 15_000)
                        ft.topics?.forEach { tp -> tp.info?.name?.let { topics += it } }
                    }
                }
            }
            is TdApi.ChatTypeBasicGroup -> { type = "supergroup"; canPost = true }
            else -> { type = "saved"; canPost = true }
        }
        if (!canPost) return null
        return CloudChat(c.id, c.id, c.title.takeUnless { it.isNullOrEmpty() } ?: "Chat ${c.id}", type, members, topics)
    }

    /** Daftar channel/grup tempat Anda boleh mengunggah (termasuk "Saved Messages"). */
    suspend fun getChats(limit: Int = 100): List<CloudChat> {
        val lim = limit.coerceIn(10, 300)
        runCatching { call(TdApi.LoadChats(TdApi.ChatListMain(), lim), 30_000) }
        val chats = call(TdApi.GetChats(TdApi.ChatListMain(), lim), 45_000)
        val selfId = runCatching { resolveTargetChatId(0L) }.getOrDefault(0L)
        val gate = Semaphore(8)
        val rows = coroutineScope {
            chats.chatIds.filter { selfId == 0L || it != selfId }.map { cid ->
                async { gate.withPermit { runCatching { describeChat(cid) }.getOrNull() } }
            }.awaitAll()
        }
        return listOf(CloudChat(0L, selfId, "Saved Messages (Pribadi)", "saved", 1, emptyList())) + rows.filterNotNull()
    }

    suspend fun createPrivateChannel(title: String): CloudChat {
        val clean = title.trim().ifEmpty { "Nexora Cloud" }
        val c = call(TdApi.CreateNewSupergroupChat(clean, false, true, "NEXORA CLOUD private storage", null, 0, false))
        return CloudChat(c.id, c.id, c.title, "channel", 1, emptyList())
    }

    suspend fun searchChat(reference: String): CloudChat {
        val clean = reference.trim()
        require(clean.isNotEmpty()) { "Referensi chat tidak valid." }
        val chat = if (Regex("^-?\\d+$").matches(clean)) {
            call(TdApi.GetChat(clean.toLong()), 30_000)
        } else {
            call(TdApi.SearchPublicChat(clean.replace("https://t.me/", "").replace("@", "")), 30_000)
        }
        return CloudChat(chat.id, chat.id, chat.title, "channel", 1, emptyList())
    }

    // ----------------------------------------------------------- history

    suspend fun getChatHistory(chatId: Long, limit: Int = 200): List<CloudFile> {
        val maxItems = limit.coerceIn(20, 1000)
        val tdChatId = resolveTargetChatId(chatId)
        val seen = HashSet<Long>()
        val collected = ArrayList<TdApi.Message>()
        var fromId = 0L
        var pages = 0
        while (pages++ < 15 && collected.size < maxItems) {
            val page = call(TdApi.GetChatHistory(tdChatId, fromId, 0, 100, false), 60_000)
            val msgs = page.messages
            if (msgs == null || msgs.isEmpty()) break
            var added = 0
            var minId = Long.MAX_VALUE
            for (m in msgs) {
                if (m.id < minId) minId = m.id
                if (seen.add(m.id)) { collected += m; added++ }
            }
            if (added == 0 || minId == Long.MAX_VALUE) break
            fromId = minId
        }

        val out = ArrayList<CloudFile>(collected.size)
        for (msg in collected) {
            var tdFile: TdApi.File? = null
            var rawName: String? = null
            var rawMime: String? = null
            var caption = ""
            var width = 0
            var height = 0
            var duration = 0
            when (val c = msg.content) {
                is TdApi.MessageDocument -> {
                    tdFile = c.document.document; rawName = c.document.fileName; rawMime = c.document.mimeType
                    caption = c.caption?.text.orEmpty()
                }
                is TdApi.MessageVideo -> {
                    tdFile = c.video.video; rawName = c.video.fileName
                    rawMime = c.video.mimeType?.takeIf { it.isNotEmpty() } ?: "video/mp4"
                    width = c.video.width; height = c.video.height; duration = c.video.duration
                    caption = c.caption?.text.orEmpty()
                }
                is TdApi.MessageAudio -> {
                    tdFile = c.audio.audio; rawName = c.audio.fileName
                    rawMime = c.audio.mimeType?.takeIf { it.isNotEmpty() } ?: "audio/mpeg"
                    duration = c.audio.duration
                    caption = c.caption?.text.orEmpty()
                }
                is TdApi.MessagePhoto -> {
                    val sizes = c.photo?.sizes
                    if (sizes != null && sizes.isNotEmpty()) {
                        val best = sizes.maxByOrNull { it.width.toLong() * it.height }!!
                        tdFile = best.photo; width = best.width; height = best.height
                    }
                    rawName = "photo-${msg.id}.jpg"; rawMime = "image/jpeg"
                    caption = c.caption?.text.orEmpty()
                }
                else -> Unit
            }
            val f = tdFile ?: continue

            var capFolder: String? = null
            var capFile: String? = null
            var capSha = ""
            for (raw in caption.split("\n")) {
                val line = raw.trim()
                when {
                    line.startsWith("Folder:") -> {
                        val v = line.removePrefix("Folder:").trim().trim('/')
                        capFolder = if (v == "-") "" else v
                    }
                    line.startsWith("File:") -> capFile = line.removePrefix("File:").trim()
                    line.startsWith("SHA256:") -> capSha = line.removePrefix("SHA256:").trim()
                }
            }
            val name = capFile?.takeIf { it.isNotEmpty() } ?: rawName?.takeIf { it.isNotEmpty() } ?: "telegram-file-${msg.id}"
            out += CloudFile(
                messageId = msg.id,
                fileId = f.id,
                chatId = chatId,
                name = name,
                mime = rawMime ?: "application/octet-stream",
                sizeBytes = if (f.size > 0L) f.size else f.expectedSize,
                dateMs = msg.date * 1000L,
                folder = capFolder ?: "",
                sha256 = capSha,
                width = width, height = height, durationSec = duration,
                localPath = if (f.local != null && f.local.isDownloadingCompleted) f.local.path else "",
            )
        }
        return out
    }

    // --------------------------------------------------------- transfers

    /** Mengunggah berkas lokal ke channel sebagai dokumen dengan caption format Nexora. */
    suspend fun uploadFile(
        chatId: Long,
        uri: Uri,
        fileName: String,
        folder: String,
        onProgress: (done: Long, total: Long) -> Unit,
    ): UploadResult {
        val stage = File(ctx.cacheDir, "td_upload_stage").also { it.mkdirs() }
        val safeName = fileName.ifEmpty { "file.bin" }.replace(Regex("[\\\\/:*?\"<>|]"), "_")
        val temp = File(stage, "${System.currentTimeMillis()}_$safeName")
        var pendingId = 0L
        var targetChat = 0L
        try {
            targetChat = resolveTargetChatId(chatId)
            val md = MessageDigest.getInstance("SHA-256")
            withContext(Dispatchers.IO) {
                ctx.contentResolver.openInputStream(uri).use { input ->
                    if (input == null) throw IOException("Tidak dapat membuka berkas lokal.")
                    FileOutputStream(temp).use { output ->
                        val buf = ByteArray(65536)
                        while (true) {
                            val n = input.read(buf)
                            if (n <= 0) break
                            output.write(buf, 0, n)
                            md.update(buf, 0, n)
                        }
                    }
                }
            }
            val sha = md.digest().joinToString("") { "%02x".format(it) }
            val cleanFolder = folder.trim().trim('/')
            val caption = "NEXORA CLOUD\nFolder: ${cleanFolder.ifEmpty { "/" }}\nFile: $safeName\nSHA256: $sha"

            val doc = TdApi.InputDocument(TdApi.InputFileLocal(temp.absolutePath), null, false)
            val content = TdApi.InputMessageDocument(doc, TdApi.FormattedText(caption, emptyArray<TdApi.TextEntity>()))
            val pending = call(TdApi.SendMessage(targetChat, null, null, null, null, content), 60_000)
            pendingId = pending.id

            val docFileId = (pending.content as? TdApi.MessageDocument)?.document?.document?.id ?: 0
            val waiter = CompletableDeferred<SendOutcome>()
            sendWaiters[pending.id] = waiter
            earlyOutcomes.remove(pending.id)?.let { waiter.complete(it) }
            if (docFileId != 0) progress[docFileId] = { up, _, total -> if (total > 0) onProgress(up, total) }

            val outcome = try {
                withTimeout(2 * 60 * 60 * 1000L) { waiter.await() }
            } finally {
                sendWaiters.remove(pending.id)
                if (docFileId != 0) progress.remove(docFileId)
            }
            if (outcome.error != null) throw IOException(outcome.error)
            val sent = outcome.message
            val finalFileId = (sent?.content as? TdApi.MessageDocument)?.document?.document?.id ?: docFileId
            onProgress(temp.length(), temp.length())
            return UploadResult(sent?.id ?: pending.id, finalFileId, sha, temp.length())
        } catch (e: TimeoutCancellationException) {
            if (pendingId != 0L && targetChat != 0L) {
                withContext(NonCancellable) {
                    runCatching { call(TdApi.DeleteMessages(targetChat, longArrayOf(pendingId), true)) }
                }
            }
            throw IOException("Unggahan Telegram timeout.")
        } catch (e: kotlinx.coroutines.CancellationException) {
            // Batalkan pengiriman yang sedang berjalan (best-effort)
            if (pendingId != 0L && targetChat != 0L) {
                withContext(NonCancellable) {
                    runCatching { call(TdApi.DeleteMessages(targetChat, longArrayOf(pendingId), true)) }
                }
            }
            throw e
        } finally {
            temp.delete()
        }
    }

    suspend fun downloadFile(
        fileId: Int,
        fileName: String,
        mimeType: String,
        saveToDownloads: Boolean,
        onProgress: (done: Long, total: Long) -> Unit,
    ): DownloadResult {
        require(fileId > 0) { "TDLib fileId tidak valid." }
        progress[fileId] = { _, down, total -> if (total > 0) onProgress(down, total) }
        try {
            val td = call(TdApi.DownloadFile(fileId, 32, 0L, 0L, true), 3_600_000)
            val path = td.local?.path.orEmpty()
            if (path.isEmpty()) throw IOException("Berkas hasil unduhan TDLib belum tersedia di disk.")
            val f = File(path)
            if (!f.isFile) throw IOException("Berkas TDLib tidak ditemukan: $path")
            val saved = if (saveToDownloads) withContext(Dispatchers.IO) { copyToDownloads(f, fileName, mimeType) } else ""
            onProgress(f.length(), f.length())
            return DownloadResult(f.absolutePath, saved, f.length())
        } finally {
            progress.remove(fileId)
        }
    }

    suspend fun deleteMessages(chatId: Long, messageIds: List<Long>) {
        if (messageIds.isEmpty()) return
        val tdChat = resolveTargetChatId(chatId)
        call(TdApi.DeleteMessages(tdChat, messageIds.toLongArray(), true))
    }

    // ---------------------------------------------------------- helpers

    private fun copyToDownloads(src: File, fileName: String, mimeType: String): String {
        val safe = fileName.ifEmpty { src.name }
        val mime = mimeType.ifEmpty { "application/octet-stream" }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val cv = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, safe)
                put(MediaStore.Downloads.MIME_TYPE, mime)
                put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/Nexora Cloud")
            }
            val cr = ctx.contentResolver
            val outUri = cr.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, cv)
                ?: throw IOException("Gagal membuat file di Downloads.")
            src.inputStream().use { input ->
                (cr.openOutputStream(outUri) ?: throw IOException("Gagal membuka output Downloads.")).use { input.copyTo(it) }
            }
            return outUri.toString()
        }
        @Suppress("DEPRECATION")
        val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "Nexora Cloud").also { it.mkdirs() }
        val dst = File(dir, safe)
        src.inputStream().use { input -> FileOutputStream(dst).use { input.copyTo(it) } }
        return Uri.fromFile(dst).toString()
    }

    private fun deleteRecursive(f: File?) {
        if (f == null || !f.exists()) return
        f.listFiles()?.forEach { deleteRecursive(it) }
        f.delete()
    }
}
