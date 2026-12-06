package com.nexoracloud.app.ui.screens

import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import android.widget.Toast
import com.nexoracloud.app.ui.components.EmptyState

private const val AUTHENTICATORS = BiometricManager.Authenticators.BIOMETRIC_WEAK or BiometricManager.Authenticators.DEVICE_CREDENTIAL

private fun authenticate(activity: FragmentActivity, onResult: (Boolean, String?) -> Unit) {
    if (BiometricManager.from(activity).canAuthenticate(AUTHENTICATORS) != BiometricManager.BIOMETRIC_SUCCESS) {
        onResult(false, "Biometrik / kunci layar belum diatur di perangkat ini.")
        return
    }
    val executor = ContextCompat.getMainExecutor(activity)
    val prompt = BiometricPrompt(activity, executor, object : BiometricPrompt.AuthenticationCallback() {
        override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) = onResult(true, null)
        override fun onAuthenticationError(errorCode: Int, errString: CharSequence) = onResult(false, errString.toString())
    })
    val info = BiometricPrompt.PromptInfo.Builder()
        .setTitle("Buka Brankas Aman")
        .setSubtitle("Verifikasi identitas Anda")
        .setAllowedAuthenticators(AUTHENTICATORS)
        .build()
    prompt.authenticate(info)
}

@Composable
fun SafeScreen(padding: PaddingValues) {
    val ctx = LocalContext.current
    var unlocked by rememberSaveable { mutableStateOf(false) }
    if (!unlocked) {
        EmptyState(
            Icons.Rounded.Lock, "Brankas Aman terkunci",
            "Berkas pribadi disimpan terenkripsi dan hanya terbuka dengan sidik jari, wajah, atau kunci layar.",
            "Buka brankas",
            onAction = {
                (ctx as? FragmentActivity)?.let { act ->
                    authenticate(act) { ok, err ->
                        if (ok) unlocked = true else if (err != null) Toast.makeText(ctx, err, Toast.LENGTH_SHORT).show()
                    }
                }
            },
        )
    } else {
        EmptyState(
            Icons.Rounded.LockOpen, "Brankas terbuka",
            "Pemindahan berkas ke Aman (enkripsi AES-256-GCM seperti versi web) masuk tahap berikutnya.",
            "Kunci lagi", onAction = { unlocked = false },
        )
    }
}
