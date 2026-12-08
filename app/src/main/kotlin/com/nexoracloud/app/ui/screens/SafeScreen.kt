package com.nexoracloud.app.ui.screens

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.fragment.app.FragmentActivity
import com.nexoracloud.app.Graph
import com.nexoracloud.app.data.SettingsStore
import com.nexoracloud.app.data.vault.VaultItem
import com.nexoracloud.app.ui.components.EmptyState
import com.nexoracloud.app.ui.components.FilePreviewDialog
import com.nexoracloud.app.ui.components.GlassSurface
import com.nexoracloud.app.ui.components.PrimaryButton
import com.nexoracloud.app.ui.components.pressable
import com.nexoracloud.app.ui.components.staggerIn
import com.nexoracloud.app.ui.theme.Nx
import com.nexoracloud.app.util.authenticate
import kotlinx.coroutines.launch
import java.io.File

@Composable
private fun VaultThumb(item: VaultItem, modifier: Modifier) {
    val bmp by produceState<ImageBitmap?>(null, item.id) { value = Graph.vault.thumbnail(item, 360)?.asImageBitmap() }
    Box(modifier.background(Nx.tokens.palette.variant)) {
        bmp?.let { Image(it, item.name, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
        if (item.isVideo) Box(Modifier.align(Alignment.BottomStart).padding(6.dp).size(24.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.55f)), contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.PlayArrow, null, tint = Color.White, modifier = Modifier.size(16.dp))
        }
    }
}

@Composable
fun SafeScreen(settings: SettingsStore, padding: PaddingValues) {
    val t = Nx.tokens
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var unlocked by rememberSaveable { mutableStateOf(false) }
    val items by Graph.vault.items.collectAsState()
    var opened by remember { mutableStateOf<Pair<VaultItem, File>?>(null) }
    var busy by remember { mutableStateOf(false) }

    DisposableEffect(unlocked) { onDispose { if (!unlocked) Graph.vault.clearCache() } }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) scope.launch {
            busy = true
            var ok = 0
            uris.forEach { u -> try { Graph.vault.add(u); ok++ } catch (e: Exception) { Toast.makeText(ctx, e.message ?: "Gagal menambah", Toast.LENGTH_SHORT).show() } }
            busy = false
            Graph.log.ok("$ok berkas ditambahkan ke brankas Aman")
            Toast.makeText(ctx, "$ok berkas dienkripsi ke brankas", Toast.LENGTH_SHORT).show()
        }
    }

    if (!unlocked) {
        EmptyState(
            Icons.Rounded.Lock, "Brankas Aman terkunci",
            "Berkas pribadi dienkripsi AES-256-GCM dengan kunci Keystore perangkat dan hanya terbuka dengan sidik jari, wajah, atau kunci layar.",
            "Buka brankas",
            onAction = {
                (ctx as? FragmentActivity)?.let { act ->
                    authenticate(act, "Buka Brankas Aman") { ok, err -> if (ok) unlocked = true else if (err != null) Toast.makeText(ctx, err, Toast.LENGTH_SHORT).show() }
                }
            },
        )
        return
    }

    LazyVerticalGrid(
        columns = GridCells.Fixed(3),
        contentPadding = padding,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PrimaryButton("Tambah berkas", { picker.launch(arrayOf("image/*", "video/*", "*/*")) }, Modifier.weight(1f), loading = busy)
                PrimaryButton("Kunci", { unlocked = false }, Modifier.weight(0.5f), tonal = true)
            }
        }
        if (items.isEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Text("Brankas kosong. Tambahkan berkas di sini, atau pilih foto di tab Foto (tekan lama) lalu \"Aman\".", color = t.palette.muted, fontSize = 13.sp, modifier = Modifier.padding(16.dp))
            }
        }
        itemsIndexed(items, key = { _, it -> it.id }) { i, item ->
            VaultThumb(
                item,
                Modifier.fillMaxWidth().aspectRatio(1f).staggerIn(i).clip(RoundedCornerShape(12.dp)).pressable {
                    scope.launch { runCatching { Graph.vault.decryptToCache(item) }.onSuccess { opened = item to it }.onFailure { Toast.makeText(ctx, "Gagal membuka: ${it.message}", Toast.LENGTH_SHORT).show() } }
                },
            )
        }
    }

    opened?.let { (item, file) ->
        FilePreviewDialog(item.name, file, item.mime, onDismiss = { opened = null }) {
            PrimaryButton("Kembalikan ke galeri", {
                scope.launch {
                    try { Graph.vault.restoreToGallery(item); opened = null; Toast.makeText(ctx, "Dikembalikan ke galeri (Pictures/Nexora)", Toast.LENGTH_SHORT).show() }
                    catch (e: Exception) { Toast.makeText(ctx, e.message ?: "Gagal", Toast.LENGTH_LONG).show() }
                }
            }, Modifier.size(width = 190.dp, height = 52.dp))
            PrimaryButton("Hapus", { scope.launch { Graph.vault.delete(item); opened = null } }, Modifier.size(width = 110.dp, height = 52.dp), tonal = true)
        }
    }
}
