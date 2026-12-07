package com.nexoracloud.app.ui.screens

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nexoracloud.app.Graph
import com.nexoracloud.app.transfer.Transfer
import com.nexoracloud.app.transfer.TransferStatus
import com.nexoracloud.app.ui.components.EmptyState
import com.nexoracloud.app.ui.components.GlassSurface
import com.nexoracloud.app.ui.components.pressable
import com.nexoracloud.app.ui.components.staggerIn
import com.nexoracloud.app.ui.theme.Nx
import com.nexoracloud.app.util.humanSize

@Composable
fun TransfersScreen(padding: PaddingValues, onBack: () -> Unit) {
    val t = Nx.tokens
    val ctx = LocalContext.current
    val list by Graph.transfers.transfers.collectAsState()

    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) { ScreenHeader("Transfer & Antrean", onBack) }
            if (list.any { !it.active }) {
                Box(
                    Modifier.padding(end = 14.dp).size(46.dp).clip(CircleShape).pressable { Graph.transfers.clearFinished() },
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Rounded.DeleteSweep, "Bersihkan selesai", tint = t.palette.text) }
            }
        }
        if (list.isEmpty()) {
            EmptyState(Icons.Rounded.Upload, "Belum ada transfer", "Unggahan dan unduhan Anda akan muncul di sini lengkap dengan progresnya.", modifier = Modifier.weight(1f))
        } else {
            LazyColumn(
                contentPadding = PaddingValues(start = 14.dp, end = 14.dp, bottom = padding.calculateBottomPadding()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                itemsIndexed(list.asReversed(), key = { _, tr -> tr.id }) { i, tr ->
                    TransferRow(tr, i) { uri, mime ->
                        runCatching {
                            ctx.startActivity(
                                Intent(Intent.ACTION_VIEW).setDataAndType(Uri.parse(uri), mime.ifEmpty { "*/*" })
                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION),
                            )
                        }.onFailure { Toast.makeText(ctx, "Tidak ada aplikasi untuk membuka berkas ini", Toast.LENGTH_SHORT).show() }
                    }
                }
            }
        }
    }
}

@Composable
private fun TransferRow(tr: Transfer, index: Int, onOpen: (String, String) -> Unit) {
    val t = Nx.tokens
    val frac by animateFloatAsState(tr.fraction, label = "frac")
    val statusText = when (tr.status) {
        TransferStatus.QUEUED -> "Menunggu antrean"
        TransferStatus.RUNNING -> "${humanSize(tr.done)} / ${humanSize(tr.total)}  •  ${(tr.fraction * 100).toInt()}%"
        TransferStatus.DONE -> "Selesai • ${humanSize(tr.total)}"
        TransferStatus.FAILED -> tr.error ?: "Gagal"
        TransferStatus.CANCELED -> "Dibatalkan"
    }
    GlassSurface(Modifier.fillMaxWidth().staggerIn(index), shape = RoundedCornerShape(20.dp)) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(
                    Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(t.accent.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center,
                ) { Icon(if (tr.upload) Icons.Rounded.Upload else Icons.Rounded.Download, null, tint = t.accent) }
                Column(Modifier.weight(1f)) {
                    Text(tr.name, color = t.palette.text, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        statusText,
                        color = if (tr.status == TransferStatus.FAILED) Color(0xFFDC2626) else t.palette.muted,
                        fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    )
                }
                when {
                    tr.active -> IconAction(Icons.Rounded.Cancel, "Batal") { Graph.transfers.cancel(tr.id) }
                    tr.status == TransferStatus.FAILED || tr.status == TransferStatus.CANCELED ->
                        IconAction(Icons.Rounded.Replay, "Ulangi") { Graph.transfers.retry(tr.id) }
                    tr.status == TransferStatus.DONE && !tr.upload && tr.savedUri != null ->
                        IconAction(Icons.AutoMirrored.Rounded.OpenInNew, "Buka") { onOpen(tr.savedUri, tr.mime) }
                }
            }
            if (tr.active) {
                if (tr.status == TransferStatus.RUNNING && tr.total > 0) {
                    LinearProgressIndicator(progress = { frac }, modifier = Modifier.fillMaxWidth(), color = t.accent, trackColor = t.accent.copy(alpha = 0.16f))
                } else {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = t.accent, trackColor = t.accent.copy(alpha = 0.16f))
                }
            }
        }
    }
}

@Composable
private fun IconAction(icon: androidx.compose.ui.graphics.vector.ImageVector, desc: String, onClick: () -> Unit) {
    Box(Modifier.size(42.dp).clip(CircleShape).pressable(onClick = onClick), contentAlignment = Alignment.Center) {
        Icon(icon, desc, tint = Nx.tokens.accent)
    }
}
