package com.nexoracloud.app

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.fragment.app.FragmentActivity
import com.nexoracloud.app.data.SettingsStore
import com.nexoracloud.app.ui.theme.NexoraTheme

/** FragmentActivity (bukan ComponentActivity biasa) karena BiometricPrompt membutuhkannya. */
class MainActivity : FragmentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val settings = SettingsStore(applicationContext)
        setContent {
            NexoraTheme(settings) {
                NexoraApp(settings)
            }
        }
    }
}
