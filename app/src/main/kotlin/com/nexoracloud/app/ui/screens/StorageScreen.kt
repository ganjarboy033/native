package com.nexoracloud.app.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nexoracloud.app.Graph
import com.nexoracloud.app.data.MediaRepository
import com.nexoracloud.app.data.SettingsStore
import com.nexoracloud.app.data.hasMediaAccess
import com.nexoracloud.app.data.tdlib.CloudFile
import com.nexoracloud.app.ui.components.GlassSurface
import com.nexoracloud.app.ui.theme.Nx
import com.nexoracloud.app.util.categoryOf
import com.nexoracloud.app.util.humanSize
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

private val CatColors = mapOf(
    "Foto" to Color(0xFF4F6BED), "Video" to Color(0xFFEA580C), "Audio" to Color(0xFF059669),
    "Dokumen" to Color(0xFFDB2777), "Arsip" to Color(0xFF7C3AED), "Lainnya" to Color(0xFF94A3B8),
)

@Composable
fun StorageScreen(settings: SettingsStore, padding: PaddingValues, onBack: () -> Unit) {
    val t = Nx.tokens
    val ctx = LocalContext.current
    val auth by Graph.td.auth.collectAsState()
    var files by remember { mutableStateOf<List<CloudFile>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var localCount by remember { mutableStateOf(0) }
    var localBytes by remember { mutableStateOf(0L) }
    val trashed by Graph.trash.items.collectAsState()

    LaunchedEffect(auth.ready) {
        if (hasMediaAccess(ctx)) runCatching { MediaRepository.load(ctx) }.onSuccess { m -> localCount = m.size; localBytes = m.sumOf { it.size } }
        if (auth.ready) {
            loading = true
            runCatching {
                val hidden = Graph.trash.hiddenIds(settings.cloudChatId)
                files = Graph.td.getChatHistory(settings.cloudChatId, 1000).filter { it.messageId !in hidden }
            }
            loading = false
        }
    }

    val byCat = remember(files) { files.groupBy { categoryOf(it.mime, it.name) }.mapValues { (_, v) -> v.sumOf { it.sizeBytes } } }
    val total = byCat.values.sum()

    Column(Modifier.verticalScroll(rememberScrollState())) {
        ScreenHeader("Storage & Analitik", onBack)
        Column(Modifier.padding(horizontal = 14.dp).padding(bottom = padding.calculateBottomPadding()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            GlassSurface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp)) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Ringkasan", color = t.palette.text, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Stat("Di cloud", files.size.toString(), humanSize(total))
                        Stat("Di perangkat", localCount.toString(), humanSize(localBytes))
                        Stat("Sampah", trashed.size.toString(), humanSize(trashed.sumOf { it.sizeBytes }))
                    }
                }
            }
            if (!auth.ready) Text("Masuk Telegram untuk melihat analitik cloud.", color = t.palette.muted, modifier = Modifier.padding(8.dp))
            if (loading) Box(Modifier.fillMaxWidth().padding(20.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = t.accent) }

            if (total > 0) {
                GlassSurface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp)) {
                    Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Berdasarkan jenis", color = t.palette.text, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp)
                        Canvas(Modifier.fillMaxWidth().height(18.dp).clip(CircleShape)) {
                            var x = 0f
                            byCat.entries.sortedByDescending { it.value }.forEach { (k, v) ->
                                val w = size.width * (v.toFloat() / total)
                                drawRect(CatColors[k] ?: Color.Gray, Offset(x, 0f), Size(w, size.height)); x += w
                            }
                        }
                        byCat.entries.sortedByDescending { it.value }.forEach { (k, v) ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(Modifier.size(12.dp).clip(CircleShape).background(CatColors[k] ?: Color.Gray))
                                Text("  $k", color = t.palette.text, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                                Text("${humanSize(v)}  (${(v * 100f / total).toInt()}%)", color = t.palette.muted, fontSize = 13.sp)
                            }
                        }
                    }
                }

                // Tren unggahan 6 bulan terakhir
                val months = remember(files) {
                    val fmt = SimpleDateFormat("MMM", Locale("id"))
                    val cal = Calendar.getInstance()
                    (5 downTo 0).map { back ->
                        val c = (cal.clone() as Calendar).apply { add(Calendar.MONTH, -back); set(Calendar.DAY_OF_MONTH, 1); set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0) }
                        val start = c.timeInMillis
                        val end = (c.clone() as Calendar).apply { add(Calendar.MONTH, 1) }.timeInMillis
                        fmt.format(c.time) to files.count { it.dateMs in start until end }
                    }
                }
                GlassSurface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp)) {
                    Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Unggahan 6 bulan terakhir", color = t.palette.text, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp)
                        val maxV = (months.maxOfOrNull { it.second } ?: 1).coerceAtLeast(1)
                        Canvas(Modifier.fillMaxWidth().height(120.dp)) {
                            val bw = size.width / (months.size * 2f)
                            months.forEachIndexed { i, (_, v) ->
                                val h = size.height * (v.toFloat() / maxV)
                                drawRoundRect(t.accent, Offset(bw * (i * 2 + 0.5f), size.height - h), Size(bw, h.coerceAtLeast(3f)), CornerRadius(10f))
                            }
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceAround) {
                            months.forEach { (m, v) -> Column(horizontalAlignment = Alignment.CenterHorizontally) { Text("$v", color = t.palette.text, fontSize = 11.sp, fontWeight = FontWeight.Bold); Text(m, color = t.palette.muted, fontSize = 11.sp) } }
                        }
                    }
                }

                GlassSurface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp)) {
                    Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("10 berkas terbesar", color = t.palette.text, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp)
                        files.sortedByDescending { it.sizeBytes }.take(10).forEach { f ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(f.name, color = t.palette.text, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f), fontSize = 14.sp)
                                Text(humanSize(f.sizeBytes), color = t.palette.muted, fontSize = 13.sp)
                            }
                        }
                        val folders = files.groupBy { it.folder.ifEmpty { "/" } }.mapValues { (_, v) -> v.sumOf { it.sizeBytes } }.entries.sortedByDescending { it.value }.take(5)
                        Text("Folder terbesar", color = t.palette.text, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp, modifier = Modifier.padding(top = 10.dp))
                        folders.forEach { (k, v) ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(k, color = t.palette.text, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f), fontSize = 14.sp)
                                Text(humanSize(v), color = t.palette.muted, fontSize = 13.sp)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Stat(label: String, count: String, size: String) {
    val t = Nx.tokens
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(count, color = t.accent, fontWeight = FontWeight.ExtraBold, fontSize = 26.sp)
        Text(label, color = t.palette.text, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
        Text(size, color = t.palette.muted, fontSize = 12.sp)
    }
}
