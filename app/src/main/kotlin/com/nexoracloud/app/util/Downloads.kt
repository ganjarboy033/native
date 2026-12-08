package com.nexoracloud.app.util

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import java.io.File
import java.io.FileOutputStream
import java.io.IOException

/** Menyalin berkas ke Download/Nexora Cloud (MediaStore di Android 10+). */
fun copyToDownloads(ctx: Context, src: File, fileName: String, mimeType: String): String {
    val safe = fileName.ifEmpty { src.name }
    val mime = mimeType.ifEmpty { "application/octet-stream" }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        val cv = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, safe)
            put(MediaStore.Downloads.MIME_TYPE, mime)
            put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/Nexora Cloud")
        }
        val cr = ctx.contentResolver
        val out = cr.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, cv) ?: throw IOException("Gagal membuat file di Downloads.")
        src.inputStream().use { i -> (cr.openOutputStream(out) ?: throw IOException("Gagal membuka output Downloads.")).use { i.copyTo(it) } }
        return out.toString()
    }
    @Suppress("DEPRECATION")
    val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "Nexora Cloud").also { it.mkdirs() }
    val dst = File(dir, safe)
    src.inputStream().use { i -> FileOutputStream(dst).use { i.copyTo(it) } }
    return Uri.fromFile(dst).toString()
}
