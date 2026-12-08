package com.nexoracloud.app.ui.screens

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nexoracloud.app.Graph
import com.nexoracloud.app.data.MediaRepository
import com.nexoracloud.app.data.SettingsStore
import com.nexoracloud.app.data.backup.AutoBackup
import com.nexoracloud.app.data.backup.BackupCodec
import com.nexoracloud.app.data.backup.BackupLedger
import com.nexoracloud.app.data.backup.BackupManager
import com.nexoracloud.app.ui.components.GlassField
import com.nexoracloud.app.ui.components.GlassSurface
import com.nexoracloud.app.ui.components.PrimaryButton
import com.nexoracloud.app.ui.components.pressable
import com.nexoracloud.app.ui.theme.Nx
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.runtime.rememberCoroutineScope
import java.text.DateFormat
import java.util.Date
import kotlin.math.roundToInt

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
private fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = Nx.tokens.palette.text, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
fun BackupScreen(settings: SettingsStore, padding: PaddingValues, onBack: () -> Unit) {
    val t = Nx.tokens
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()

    // ---- Ekspor / impor konfigurasi ----
    var pass by remember { mutableStateOf("") }
    var withSecrets by remember { mutableStateOf(false) }
    var pendingImport by remember { mutableStateOf<String?>(null) }

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) scope.launch {
            try {
                val text = withContext(Dispatchers.Default) { BackupCodec.encode(BackupManager.build(settings, withSecrets), pass) }
                withContext(Dispatchers.IO) { ctx.contentResolver.openOutputStream(uri)?.use { it.write(text.toByteArray()) } }
                Graph.log.ok("Ekspor konfigurasi ${if (pass.isNotBlank()) "terenkripsi" else "polos"} selesai")
                Toast.makeText(ctx, "Cadangan konfigurasi tersimpan", Toast.LENGTH_SHORT).show()
            } catch (e: Exception) { Toast.makeText(ctx, e.message ?: "Gagal mengekspor", Toast.LENGTH_LONG).show() }
        }
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            try {
                val text = withContext(Dispatchers.IO) { ctx.contentResolver.openInputStream(uri)?.use { it.readBytes().toString(Charsets.UTF_8) } ?: "" }
                pendingImport = text
                val obj = withContext(Dispatchers.Default) { BackupCodec.decode(text, pass) }
                val msg = BackupManager.apply(settings, obj)
                Graph.log.ok(msg); Toast.makeText(ctx, msg, Toast.LENGTH_LONG).show()
                pendingImport = null
                AutoBackup.apply(ctx, settings)
            } catch (e: Exception) { Toast.makeText(ctx, e.message ?: "Gagal memulihkan", Toast.LENGTH_LONG).show() }
        }
    }

    // ---- Auto-backup ----
    var enabled by remember { mutableStateOf(settings.bool("ab_enabled")) }
    var hours by remember { mutableStateOf(settings.int("ab_hours", 12)) }
    var wifi by remember { mutableStateOf(settings.bool("ab_wifi", true)) }
    var charging by remember { mutableStateOf(settings.bool("ab_charging")) }
    var target by remember { mutableStateOf(settings.str("ab_target", "telegram")) }
    var prefix by remember { mutableStateOf(settings.str("upload_prefix", "Cadangan")) }
    var buckets by remember { mutableStateOf<List<String>>(emptyList()) }
    var chosen by remember { mutableStateOf(settings.strSet("ab_buckets")) }
    val ledger = remember { BackupLedger(ctx) }
    val lastRun = settings.long("ab_last_run")

    androidx.compose.runtime.LaunchedEffect(Unit) {
        buckets = runCatching { MediaRepository.load(ctx).groupingBy { it.bucket }.eachCount().entries.sortedByDescending { it.value }.map { it.key } }.getOrDefault(emptyList())
    }
    fun commit() {
        settings.put("ab_enabled", enabled); settings.put("ab_hours", hours); settings.put("ab_wifi", wifi); settings.put("ab_charging", charging)
        settings.put("ab_target", target); settings.put("upload_prefix", prefix.trim().ifEmpty { "Cadangan" }); settings.putStrSet("ab_buckets", chosen)
        AutoBackup.apply(ctx, settings)
    }

    Column(Modifier.verticalScroll(rememberScrollState())) {
        ScreenHeader("Data & Cadangan", onBack)
        Column(Modifier.padding(horizontal = 14.dp).padding(bottom = padding.calculateBottomPadding()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Card("Auto-backup foto & video") {
                SwitchRow("Aktifkan auto-backup", enabled) { enabled = it; commit() }
                Text("Tujuan", color = t.palette.muted, fontSize = 12.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("telegram" to "Telegram", "gdrive" to "Drive", "github" to "GitHub").forEach { (id, label) ->
                        val sel = target == id
                        Box(
                            Modifier.weight(1f).height(40.dp).clip(CircleShape).background(if (sel) t.accent else t.accent.copy(alpha = 0.12f))
                                .pressable { target = id; commit() },
                            contentAlignment = Alignment.Center,
                        ) { Text(label, color = if (sel) Color.White else t.palette.text, fontWeight = FontWeight.Bold, fontSize = 13.sp) }
                    }
                }
                Text("Jalankan setiap $hours jam", color = t.palette.text, fontWeight = FontWeight.SemiBold)
                Slider(value = hours.toFloat(), onValueChange = { hours = it.roundToInt() }, onValueChangeFinished = { commit() }, valueRange = 1f..24f, steps = 22)
                SwitchRow("Hanya saat Wi-Fi", wifi) { wifi = it; commit() }
                SwitchRow("Hanya saat mengisi daya", charging) { charging = it; commit() }
                GlassField(prefix, { prefix = it }, "Folder awalan (mis. Cadangan)")
                if (buckets.isNotEmpty()) {
                    Text(if (chosen.isEmpty()) "Album: semua" else "Album: ${chosen.size} dipilih", color = t.palette.muted, fontSize = 12.sp)
                    buckets.take(40).forEach { b ->
                        val sel = b in chosen
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(if (sel) t.accent.copy(alpha = 0.16f) else Color.Transparent)
                                .pressable { chosen = if (sel) chosen - b else chosen + b; commit() }.padding(horizontal = 12.dp, vertical = 10.dp),
                        ) { Text(b, color = t.palette.text, fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium, modifier = Modifier.weight(1f)); if (sel) Text("✓", color = t.accent, fontWeight = FontWeight.Bold) }
                    }
                }
                Text(
                    "Terakhir: ${if (lastRun > 0) DateFormat.getDateTimeInstance().format(Date(lastRun)) else "belum pernah"}" +
                        "  •  tercatat ${ledger.count(target)} berkas",
                    color = t.palette.muted, fontSize = 12.sp,
                )
                PrimaryButton("Cadangkan sekarang", { commit(); AutoBackup.runNow(ctx); Toast.makeText(ctx, "Auto-backup dimulai di latar belakang", Toast.LENGTH_SHORT).show() }, tonal = true)
                PrimaryButton("Reset catatan (unggah ulang semua)", { ledger.reset(target); Toast.makeText(ctx, "Catatan $target dihapus", Toast.LENGTH_SHORT).show() }, tonal = true)
            }

            Card("Cadangan konfigurasi (.nexora)") {
                Text("Format sama dengan versi web: PBKDF2-SHA256 + AES-256-GCM. Kosongkan passphrase untuk JSON polos.", color = t.palette.muted, fontSize = 12.5.sp)
                GlassField(pass, { pass = it }, "Passphrase", password = true)
                SwitchRow("Sertakan rahasia (API Hash, token)", withSecrets) { withSecrets = it }
                PrimaryButton("Ekspor konfigurasi", {
                    exportLauncher.launch("nexora-config-${System.currentTimeMillis()}.${if (pass.isNotBlank()) "nexora" else "json"}")
                })
                PrimaryButton("Pulihkan dari file", { importLauncher.launch(arrayOf("*/*")) }, tonal = true)
            }
        }
    }
}
