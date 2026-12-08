package com.nexoracloud.app.ui.screens

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.fragment.app.FragmentActivity
import com.nexoracloud.app.Graph
import com.nexoracloud.app.data.SettingsStore
import com.nexoracloud.app.data.ThumbCache
import com.nexoracloud.app.ui.components.GlassField
import com.nexoracloud.app.ui.components.GlassSurface
import com.nexoracloud.app.ui.components.PrimaryButton
import com.nexoracloud.app.ui.theme.Nx
import com.nexoracloud.app.util.authenticate
import com.nexoracloud.app.util.humanSize
import java.io.File

private fun dirSize(f: File): Long = if (f.isFile) f.length() else f.listFiles()?.sumOf { dirSize(it) } ?: 0L

@Composable
private fun Card(title: String, content: @Composable () -> Unit) {
    GlassSurface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(title, color = Nx.tokens.palette.text, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp)
            content()
        }
    }
}

@Composable
private fun Toggle(label: String, hint: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    val t = Nx.tokens
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(label, color = t.palette.text, fontWeight = FontWeight.SemiBold)
            Text(hint, color = t.palette.muted, fontSize = 12.sp)
        }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

/** kind: general | behavior | privacy | memory | about */
@Composable
fun GeneralScreen(kind: String, settings: SettingsStore, padding: PaddingValues, onBack: () -> Unit) {
    val t = Nx.tokens
    val ctx = LocalContext.current
    val title = when (kind) { "general" -> "Umum"; "behavior" -> "Perilaku"; "privacy" -> "Privasi & Keamanan"; "memory" -> "Memori & Penyimpanan"; else -> "Tentang" }

    Column(Modifier.verticalScroll(rememberScrollState())) {
        ScreenHeader(title, onBack)
        Column(Modifier.padding(horizontal = 14.dp).padding(bottom = padding.calculateBottomPadding()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            when (kind) {
                "general" -> {
                    var prefix by remember { mutableStateOf(settings.str("upload_prefix", "Cadangan")) }
                    Card("Folder unggahan") {
                        Text("Foto yang diunggah dari galeri diletakkan di <awalan>/<nama album>.", color = t.palette.muted, fontSize = 12.5.sp)
                        GlassField(prefix, { prefix = it; settings.put("upload_prefix", it.trim().ifEmpty { "Cadangan" }) }, "Awalan folder")
                    }
                    Card("Tujuan Telegram") {
                        Text(settings.cloudChatTitle, color = t.palette.text, fontWeight = FontWeight.SemiBold)
                        Text("Ubah di Pengaturan → Telegram & Channel.", color = t.palette.muted, fontSize = 12.sp)
                    }
                }
                "behavior" -> Card("Perilaku aplikasi") {
                    var confirm by remember { mutableStateOf(settings.bool("confirm_delete", true)) }
                    var delOrig by remember { mutableStateOf(settings.bool("vault_delete_original")) }
                    Toggle("Konfirmasi sebelum hapus", "Tanya dulu saat memindahkan berkas cloud ke sampah", confirm) { confirm = it; settings.put("confirm_delete", it) }
                    Toggle("Hapus asli setelah ke Aman", "Minta izin menghapus foto asli dari galeri setelah dienkripsi", delOrig) { delOrig = it; settings.put("vault_delete_original", it) }
                }
                "privacy" -> {
                    var lock by remember { mutableStateOf(settings.bool("app_lock")) }
                    Card("Kunci aplikasi") {
                        Toggle("Kunci saat dibuka", "Minta sidik jari / wajah / kunci layar setiap membuka atau kembali ke aplikasi", lock) { want ->
                            if (!want) { lock = false; settings.put("app_lock", false) }
                            else (ctx as? FragmentActivity)?.let { act ->
                                authenticate(act, "Aktifkan kunci aplikasi") { ok, err ->
                                    if (ok) { lock = true; settings.put("app_lock", true) } else Toast.makeText(ctx, err ?: "Dibatalkan", Toast.LENGTH_SHORT).show()
                                }
                            }
                        }
                    }
                    Card("Enkripsi") {
                        Text("• Brankas Aman: AES-256-GCM, kunci di Android Keystore.\n• Database TDLib: dienkripsi dengan kunci acak per-instalasi.\n• Berkas di Telegram bukan end-to-end terenkripsi; gunakan Aman untuk data sensitif.\n• API Hash & token disimpan di penyimpanan privat aplikasi.", color = t.palette.muted, fontSize = 13.sp)
                    }
                }
                "memory" -> {
                    var tick by remember { mutableLongStateOf(0L) }
                    val cache = remember(tick) { dirSize(ctx.cacheDir) }
                    val td = remember(tick) { dirSize(File(ctx.filesDir, "tdlib")) }
                    val vault = remember(tick) { dirSize(File(ctx.filesDir, "vault")) }
                    Card("Pemakaian penyimpanan app") {
                        Text("Cache sementara: ${humanSize(cache)}\nData TDLib (sesi + berkas): ${humanSize(td)}\nBrankas terenkripsi: ${humanSize(vault)}", color = t.palette.text, fontSize = 14.sp)
                        PrimaryButton("Bersihkan cache & thumbnail", {
                            ThumbCache.clear(); Graph.vault.clearCache()
                            ctx.cacheDir.listFiles()?.forEach { it.deleteRecursively() }
                            tick++
                            Toast.makeText(ctx, "Cache dibersihkan", Toast.LENGTH_SHORT).show()
                        }, tonal = true)
                    }
                }
                else -> Card("Nexora Cloud") {
                    Text("Versi 6.0.0-native\nUI native Jetpack Compose + Material 3\n\nPenyimpanan: Telegram (TDLib), Google Drive, GitHub\nFitur: auto-backup, brankas AES-256, deteksi duplikat, sampah 30 hari, analitik, pratinjau (gambar/video/audio/PDF/teks), backup .nexora kompatibel versi web.", color = t.palette.text, fontSize = 14.sp)
                }
            }
        }
    }
}
