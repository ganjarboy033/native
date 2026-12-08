package com.nexoracloud.app.ui.screens

import android.widget.Toast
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PieChart
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nexoracloud.app.data.backup.AutoBackup
import com.nexoracloud.app.ui.components.GlassSurface
import com.nexoracloud.app.ui.components.groupShape
import com.nexoracloud.app.ui.components.pressable
import com.nexoracloud.app.ui.components.staggerIn
import com.nexoracloud.app.ui.theme.Nx

private data class SettingRow(val icon: ImageVector, val title: String, val subtitle: String? = null, val route: String? = null)

private val PengaturanRows = listOf(
    SettingRow(Icons.Rounded.Settings, "Umum", "Folder unggahan, tujuan", route = "general"),
    SettingRow(Icons.Rounded.Shield, "Privasi & Keamanan", "Kunci aplikasi, enkripsi", route = "privacy"),
    SettingRow(Icons.Rounded.Palette, "Tampilan & Nuansa", "Tema, mode, animasi", route = "appearance"),
    SettingRow(Icons.Rounded.Tune, "Perilaku", "Konfirmasi hapus, brankas", route = "behavior"),
    SettingRow(Icons.Rounded.Storage, "Memori & Penyimpanan", "Cache & pemakaian", route = "memory"),
)
private val CloudRows = listOf(
    SettingRow(Icons.Rounded.Send, "Telegram & Channel", "Login, tujuan, berkas cloud", route = "cloud"),
    SettingRow(Icons.Rounded.Cloud, "Google Drive & GitHub", "Token, repo, unggah & unduh", route = "sources"),
    SettingRow(Icons.Rounded.SwapVert, "Transfer & Antrean", "Progres unggah & unduh", route = "transfers"),
    SettingRow(Icons.Rounded.ContentCopy, "Deteksi Duplikat", "Cloud & perangkat (SHA-256)", route = "duplicates"),
    SettingRow(Icons.Rounded.Delete, "Sampah", "Pulihkan dalam 30 hari", route = "trash"),
    SettingRow(Icons.Rounded.History, "Riwayat Aktivitas", route = "activity"),
    SettingRow(Icons.Rounded.PieChart, "Storage & Analitik", "Jenis, tren, terbesar", route = "storage"),
)
private val AboutRows = listOf(
    SettingRow(Icons.Rounded.Info, "Tentang", "Nexora Cloud 6.0.0-native", route = "about"),
)

@Composable
fun ScreenHeader(title: String, onBack: () -> Unit) {
    val t = Nx.tokens
    Row(
        Modifier.statusBarsPadding().padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        GlassSurface(Modifier.size(46.dp), shape = CircleShape, strong = true, onClick = onBack) {
            Box(Modifier.size(46.dp), contentAlignment = Alignment.Center) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Kembali", tint = t.palette.text)
            }
        }
        Text(title, color = t.palette.text, fontWeight = FontWeight.ExtraBold, fontSize = 22.sp)
    }
}

@Composable
private fun Section(title: String) {
    Text(
        title, color = Nx.tokens.accent, fontWeight = FontWeight.Bold, fontSize = 15.sp,
        modifier = Modifier.padding(start = 10.dp, top = 22.dp, bottom = 8.dp),
    )
}

@Composable
private fun Group(rows: List<SettingRow>, startIndex: Int, onRoute: (String) -> Unit) {
    val t = Nx.tokens
    val ctx = LocalContext.current
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        rows.forEachIndexed { i, row ->
            GlassSurface(
                Modifier.fillMaxWidth().staggerIn(startIndex + i),
                shape = groupShape(i, rows.size),
                onClick = {
                    if (row.route != null) onRoute(row.route)
                    else Toast.makeText(ctx, "${row.title}: sedang dipindah ke native", Toast.LENGTH_SHORT).show()
                },
            ) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Icon(row.icon, null, tint = t.accent, modifier = Modifier.size(24.dp))
                    Column(Modifier.weight(1f)) {
                        Text(row.title, color = t.palette.text, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                        if (row.subtitle != null) Text(row.subtitle, color = t.palette.muted, fontSize = 12.5.sp)
                    }
                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = t.palette.muted)
                }
            }
        }
    }
}

@Composable
fun SettingsScreen(padding: PaddingValues, onBack: () -> Unit, onRoute: (String) -> Unit) {
    val t = Nx.tokens
    val ctx = LocalContext.current
    Column(Modifier.verticalScroll(rememberScrollState())) {
        ScreenHeader("Pengaturan", onBack)
        Column(Modifier.padding(horizontal = 14.dp).padding(bottom = padding.calculateBottomPadding())) {
            Box(Modifier.fillMaxWidth().padding(top = 8.dp), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        Modifier.size(96.dp).clip(CircleShape).background(t.accent.copy(alpha = 0.22f)),
                        contentAlignment = Alignment.Center,
                    ) { Icon(Icons.Rounded.Cloud, null, tint = t.accent, modifier = Modifier.size(46.dp)) }
                    Text("Nexora Cloud", color = t.palette.text, fontWeight = FontWeight.ExtraBold, fontSize = 24.sp, modifier = Modifier.padding(top = 12.dp))
                    Text("Galeri multi-cloud native", color = t.palette.muted, fontSize = 13.sp)
                }
            }

            Section("Data & Cadangan")
            Row(Modifier.fillMaxWidth().height(64.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GlassSurface(
                    Modifier.weight(1f).height(64.dp), shape = RoundedCornerShape(topStart = t.radius, bottomStart = t.radius, topEnd = 8.dp, bottomEnd = 8.dp),
                    onClick = { onRoute("backup") },
                ) {
                    Row(Modifier.padding(horizontal = 18.dp).height(64.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        Icon(Icons.Rounded.Storage, null, tint = t.accent)
                        Text("Data & Cadangan", color = t.palette.text, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                    }
                }
                Box(
                    Modifier.width(72.dp).height(64.dp)
                        .clip(RoundedCornerShape(topStart = 8.dp, bottomStart = 8.dp, topEnd = t.radius, bottomEnd = t.radius))
                        .background(t.accent)
                        .pressable { AutoBackup.runNow(ctx); Toast.makeText(ctx, "Auto-backup dimulai di latar belakang", Toast.LENGTH_SHORT).show() },
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Rounded.CloudUpload, null, tint = Color.White) }
            }

            Section("Pengaturan")
            Group(PengaturanRows, 1, onRoute)
            Section("Cloud & Alat")
            Group(CloudRows, 6, onRoute)
            Section("Tentang & Pembaruan")
            Group(AboutRows, 11, onRoute)
        }
    }
}
