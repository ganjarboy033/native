package com.nexoracloud.app.data.cloud

import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL

/** Klien HTTP sederhana (blocking; panggil dari Dispatchers.IO). Pengganti NexoraCloudHttpPlugin. */
object Http {
    class Response(val code: Int, val headers: Map<String, String>, val text: String) {
        val ok: Boolean get() = code in 200..299
    }

    private fun open(method: String, url: String, headers: Map<String, String>, timeoutMs: Int): HttpURLConnection {
        val c = URL(url).openConnection() as HttpURLConnection
        c.requestMethod = method
        c.connectTimeout = 30_000
        c.readTimeout = timeoutMs
        c.instanceFollowRedirects = true
        headers.forEach { (k, v) -> c.setRequestProperty(k, v) }
        return c
    }

    private fun read(c: HttpURLConnection): Response {
        val code = c.responseCode
        val stream = if (code in 200..399) c.inputStream else c.errorStream
        val text = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
        val hdr = HashMap<String, String>()
        c.headerFields.forEach { (k, v) -> if (k != null && v != null && v.isNotEmpty()) hdr[k.lowercase()] = v.last() }
        c.disconnect()
        return Response(code, hdr, text)
    }

    fun request(
        method: String, url: String, headers: Map<String, String> = emptyMap(),
        body: ByteArray? = null, timeoutMs: Int = 60_000,
    ): Response {
        val c = open(method, url, headers, timeoutMs)
        if (body != null) {
            c.doOutput = true
            c.setFixedLengthStreamingMode(body.size)
            c.outputStream.use { it.write(body) }
        }
        return read(c)
    }

    /** PUT/POST dengan isi dari stream (panjang diketahui) + callback progres. */
    fun sendStream(
        method: String, url: String, headers: Map<String, String>, input: InputStream, length: Long,
        timeoutMs: Int = 300_000, onProgress: (Long) -> Unit,
    ): Response {
        val c = open(method, url, headers, timeoutMs)
        c.doOutput = true
        c.setFixedLengthStreamingMode(length)
        c.outputStream.use { out ->
            val buf = ByteArray(65536)
            var sent = 0L
            while (true) {
                val n = input.read(buf)
                if (n <= 0) break
                out.write(buf, 0, n)
                sent += n
                onProgress(sent)
            }
        }
        return read(c)
    }

    /** Mengunduh ke file; mengembalikan kode HTTP. */
    fun download(url: String, headers: Map<String, String>, dest: File, timeoutMs: Int = 180_000, onProgress: (done: Long, total: Long) -> Unit): Int {
        val c = open("GET", url, headers, timeoutMs)
        val code = c.responseCode
        if (code !in 200..299) { val e = c.errorStream?.bufferedReader()?.use { it.readText() }.orEmpty(); c.disconnect(); throw java.io.IOException("HTTP $code ${e.take(140)}") }
        val total = c.contentLengthLong
        c.inputStream.use { input ->
            FileOutputStream(dest).use { out ->
                val buf = ByteArray(65536)
                var done = 0L
                while (true) {
                    val n = input.read(buf)
                    if (n <= 0) break
                    out.write(buf, 0, n)
                    done += n
                    onProgress(done, total)
                }
            }
        }
        c.disconnect()
        return code
    }
}
