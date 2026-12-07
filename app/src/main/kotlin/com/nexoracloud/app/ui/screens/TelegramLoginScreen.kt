package com.nexoracloud.app.ui.screens

import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import com.nexoracloud.app.ui.components.pressable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nexoracloud.app.Graph
import com.nexoracloud.app.data.SettingsStore
import com.nexoracloud.app.ui.components.GlassField
import com.nexoracloud.app.ui.components.GlassSurface
import com.nexoracloud.app.ui.components.PrimaryButton
import com.nexoracloud.app.ui.components.QrCode
import com.nexoracloud.app.ui.theme.MotionLevel
import com.nexoracloud.app.ui.theme.Nx
import kotlinx.coroutines.launch

private fun stepOrder(step: String) = when (step) {
    "WaitPhoneNumber" -> 1
    "WaitQr" -> 2
    "WaitCode" -> 2
    "WaitPassword" -> 3
    "WaitRegistration" -> 3
    "Ready" -> 4
    else -> 0
}

@Composable
fun TelegramLoginScreen(settings: SettingsStore, padding: PaddingValues, onBack: () -> Unit, onDone: () -> Unit) {
    val t = Nx.tokens
    val ctx = LocalContext.current
    val auth by Graph.td.auth.collectAsState()
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }

    var apiId by remember { mutableStateOf(settings.apiId) }
    var apiHash by remember { mutableStateOf(settings.apiHash) }
    var phone by remember { mutableStateOf(auth.phone) }
    var code by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var first by remember { mutableStateOf("") }
    var last by remember { mutableStateOf("") }
    var showProxy by remember { mutableStateOf(settings.proxyType != "none") }
    var pxType by remember { mutableStateOf(settings.proxyType) }
    var pxHost by remember { mutableStateOf(settings.proxyHost) }
    var pxPort by remember { mutableStateOf(settings.proxyPort) }
    var pxUser by remember { mutableStateOf(settings.proxyUser) }
    var pxPass by remember { mutableStateOf(settings.proxyPass) }
    var pxSecret by remember { mutableStateOf(settings.proxySecret) }

    LaunchedEffect(auth.step) { if (auth.step == "Ready") onDone() }

    fun run(block: suspend () -> Unit) {
        scope.launch {
            busy = true
            try { block() } catch (e: Exception) {
                Toast.makeText(ctx, e.message ?: "Terjadi kesalahan", Toast.LENGTH_LONG).show()
            } finally { busy = false }
        }
    }

    Column(Modifier.verticalScroll(rememberScrollState())) {
        ScreenHeader("Masuk Telegram", onBack)
        Column(
            Modifier.padding(horizontal = 16.dp).padding(bottom = padding.calculateBottomPadding()),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            AnimatedContent(
                targetState = auth.step,
                label = "loginStep",
                transitionSpec = {
                    if (t.motion == MotionLevel.OFF) fadeIn() togetherWith fadeOut()
                    else {
                        val fwd = stepOrder(targetState) >= stepOrder(initialState)
                        (slideInHorizontally { if (fwd) it / 3 else -it / 3 } + fadeIn()) togetherWith
                            (slideOutHorizontally { if (fwd) -it / 3 else it / 3 } + fadeOut())
                    }
                },
            ) { step ->
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    when (step) {
                        "WaitPhoneNumber" -> {
                            Intro("Nomor telepon", "Masukkan nomor Telegram Anda dengan kode negara, mis. +62812xxxx.")
                            GlassField(phone, { phone = it }, "Nomor telepon", keyboardType = KeyboardType.Phone)
                            PrimaryButton("Kirim kode", { run { Graph.td.submitPhone(phone) } }, loading = busy, enabled = phone.isNotBlank())
                            PrimaryButton("Masuk dengan kode QR", { run { Graph.td.requestQr() } }, tonal = true, enabled = !busy)
                        }
                        "WaitCode" -> {
                            Intro("Kode verifikasi", "Kode dikirim ke aplikasi Telegram atau SMS untuk ${auth.phone}.")
                            GlassField(code, { code = it }, "Kode OTP", keyboardType = KeyboardType.NumberPassword)
                            PrimaryButton("Verifikasi", { run { Graph.td.submitCode(code) } }, loading = busy, enabled = code.isNotBlank())
                        }
                        "WaitQr" -> {
                            Intro("Pindai dengan HP lain", "Di Telegram HP lain: Pengaturan → Perangkat → Hubungkan perangkat, lalu pindai kode ini.")
                            if (auth.qrLink.isNotEmpty()) {
                                QrCode(auth.qrLink, Modifier.widthIn(max = 280.dp).fillMaxWidth().aspectRatio(1f).align(Alignment.CenterHorizontally))
                            }
                            PrimaryButton("Mulai ulang", { Graph.td.resetSession() }, tonal = true)
                        }
                        "WaitPassword" -> {
                            Intro("Verifikasi 2 langkah", if (auth.passwordHint.isNotEmpty()) "Petunjuk: ${auth.passwordHint}" else "Masukkan kata sandi akun Telegram Anda.")
                            GlassField(password, { password = it }, "Kata sandi", password = true)
                            PrimaryButton("Masuk", { run { Graph.td.submitPassword(password) } }, loading = busy, enabled = password.isNotEmpty())
                        }
                        "WaitRegistration" -> {
                            Intro("Akun baru", "Nomor ini belum terdaftar. Lengkapi nama untuk membuat akun.")
                            GlassField(first, { first = it }, "Nama depan")
                            GlassField(last, { last = it }, "Nama belakang (opsional)")
                            PrimaryButton("Daftar", { run { Graph.td.registerUser(first, last) } }, loading = busy, enabled = first.isNotBlank())
                        }
                        "Ready" -> Intro("Terhubung", "Mengalihkan…")
                        else -> {
                            Intro(
                                "Hubungkan Telegram",
                                "Nexora menyimpan berkas ke channel Telegram Anda sendiri. Dapatkan API ID & API Hash gratis di my.telegram.org → API development tools.",
                            )
                            GlassField(apiId, { apiId = it.filter(Char::isDigit) }, "API ID", keyboardType = KeyboardType.Number)
                            GlassField(apiHash, { apiHash = it.trim() }, "API Hash (32 karakter)")
                            Row(
                                Modifier.clip(CircleShape)
                                    .background(t.accent.copy(alpha = 0.14f))
                                    .pressable { showProxy = !showProxy }
                                    .padding(horizontal = 16.dp, vertical = 9.dp),
                            ) {
                                Text(
                                    if (showProxy) "Sembunyikan proxy" else "Proxy (opsional) — jika Telegram lambat/diblokir",
                                    color = t.accent, fontWeight = FontWeight.Bold, fontSize = 13.sp,
                                )
                            }
                            if (showProxy) {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    listOf("none" to "Tanpa", "socks5" to "SOCKS5", "mtproto" to "MTProto").forEach { (id, label) ->
                                        val sel = pxType == id
                                        Box(
                                            Modifier.weight(1f).height(42.dp).clip(CircleShape)
                                                .background(if (sel) t.accent else t.accent.copy(alpha = 0.12f))
                                                .pressable { pxType = id },
                                            contentAlignment = Alignment.Center,
                                        ) { Text(label, color = if (sel) Color.White else t.palette.text, fontWeight = FontWeight.Bold, fontSize = 13.sp) }
                                    }
                                }
                                if (pxType != "none") {
                                    GlassField(pxHost, { pxHost = it }, "Host / IP server")
                                    GlassField(pxPort, { pxPort = it.filter(Char::isDigit) }, "Port", keyboardType = KeyboardType.Number)
                                    if (pxType == "socks5") {
                                        GlassField(pxUser, { pxUser = it }, "Username (opsional)")
                                        GlassField(pxPass, { pxPass = it }, "Password (opsional)", password = true)
                                    } else {
                                        GlassField(pxSecret, { pxSecret = it }, "Secret MTProto")
                                    }
                                }
                            }
                            PrimaryButton(
                                "Hubungkan",
                                {
                                    run {
                                        val id = apiId.toIntOrNull() ?: 0
                                        settings.setTelegramCreds(apiId, apiHash)
                                        settings.setProxy(pxType, pxHost, pxPort, pxUser, pxPass, pxSecret)
                                        Graph.td.start(id, apiHash, proxy = settings.proxyConfig())
                                    }
                                },
                                loading = busy || step == "LoggingOut",
                                enabled = apiId.isNotBlank() && apiHash.length == 32,
                            )
                        }
                    }
                    if (auth.error.isNotEmpty()) {
                        GlassSurface(Modifier.fillMaxWidth(), shape = androidx.compose.foundation.shape.RoundedCornerShape(18.dp)) {
                            Text(auth.error, color = Color(0xFFDC2626), fontSize = 13.sp, modifier = Modifier.padding(14.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Intro(title: String, body: String) {
    val t = Nx.tokens
    Column(Modifier.padding(vertical = 6.dp, horizontal = 4.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(title, color = t.palette.text, fontWeight = FontWeight.ExtraBold, fontSize = 24.sp)
        Text(body, color = t.palette.muted, fontSize = 14.sp)
    }
}
