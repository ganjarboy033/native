package com.nexoracloud.app.ui.components

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.media3.common.MediaItem as PlayerItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.nexoracloud.app.ui.theme.Nx
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

/** Pratinjau layar penuh: gambar, video/audio (Media3), PDF (PdfRenderer), teks/kode. */
@Composable
fun FilePreviewDialog(
    title: String,
    file: File,
    mime: String,
    onDismiss: () -> Unit,
    actions: @Composable () -> Unit = {},
) {
    val t = Nx.tokens
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.96f))) {
            when {
                mime.startsWith("image/") -> ImageBody(file)
                mime.startsWith("video/") || mime.startsWith("audio/") -> PlayerBody(file)
                mime == "application/pdf" -> PdfBody(file)
                mime.startsWith("text/") || mime == "application/json" -> TextBody(file)
                else -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("Tidak ada pratinjau untuk jenis berkas ini.\nGunakan Unduh untuk membukanya di aplikasi lain.", color = Color.White, modifier = Modifier.padding(32.dp))
                }
            }
            Row(
                Modifier.fillMaxWidth().statusBarsPadding().padding(12.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                GlassSurface(Modifier.size(46.dp), shape = CircleShape, strong = true, onClick = onDismiss) {
                    Box(Modifier.size(46.dp), contentAlignment = Alignment.Center) { Icon(Icons.Rounded.Close, "Tutup", tint = t.palette.text) }
                }
                Text(title, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            }
            Row(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) { actions() }
        }
    }
}

@Composable
private fun ImageBody(file: File) {
    val bmp by produceState<Bitmap?>(null, file) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                val b = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(file.absolutePath, b)
                var s = 1
                while (b.outWidth / (s * 2) >= 2048 || b.outHeight / (s * 2) >= 2048) s *= 2
                BitmapFactory.decodeFile(file.absolutePath, BitmapFactory.Options().apply { inSampleSize = s })
            }.getOrNull()
        }
    }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        val b = bmp
        if (b == null) CircularProgressIndicator(color = Color.White)
        else Image(b.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
    }
}

@Composable
private fun PlayerBody(file: File) {
    val ctx = LocalContext.current
    val player = remember { ExoPlayer.Builder(ctx).build().apply { setMediaItem(PlayerItem.fromUri(android.net.Uri.fromFile(file))); prepare(); playWhenReady = true } }
    DisposableEffect(Unit) { onDispose { player.release() } }
    AndroidView(factory = { PlayerView(it).apply { this.player = player; useController = true } }, modifier = Modifier.fillMaxSize())
}

@Composable
private fun PdfBody(file: File) {
    val holder = remember(file) {
        runCatching {
            val pfd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
            Pair(pfd, PdfRenderer(pfd))
        }.getOrNull()
    }
    DisposableEffect(holder) { onDispose { holder?.let { runCatching { it.second.close(); it.first.close() } } } }
    val mutex = remember { Mutex() }
    if (holder == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("PDF tidak dapat dibuka.", color = Color.White) }
        return
    }
    val renderer = holder.second
    LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp), contentPadding = androidx.compose.foundation.layout.PaddingValues(top = 72.dp, bottom = 100.dp, start = 8.dp, end = 8.dp)) {
        items((0 until renderer.pageCount).toList()) { index ->
            val page by produceState<Bitmap?>(null, index) {
                value = mutex.withLock {
                    withContext(Dispatchers.IO) {
                        runCatching {
                            renderer.openPage(index).use { p ->
                                val w = 1080
                                val h = (w.toFloat() * p.height / p.width).toInt()
                                Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { bm ->
                                    bm.eraseColor(android.graphics.Color.WHITE)
                                    p.render(bm, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                                }
                            }
                        }.getOrNull()
                    }
                }
            }
            Box(Modifier.fillMaxWidth().background(Color.White), contentAlignment = Alignment.Center) {
                val b = page
                if (b == null) CircularProgressIndicator(Modifier.padding(60.dp)) else Image(b.asImageBitmap(), null, Modifier.fillMaxWidth(), contentScale = ContentScale.FillWidth)
            }
        }
    }
}

@Composable
private fun TextBody(file: File) {
    val text by produceState("", file) {
        value = withContext(Dispatchers.IO) { runCatching { file.inputStream().use { i -> val buf = ByteArray(256 * 1024); val n = i.read(buf); String(buf, 0, maxOf(n, 0), Charsets.UTF_8) } }.getOrDefault("Gagal membaca berkas.") }
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(top = 72.dp, bottom = 100.dp, start = 14.dp, end = 14.dp)) {
        Text(text, color = Color(0xFFE5E7EB), fontFamily = FontFamily.Monospace, fontSize = 12.sp)
    }
}
