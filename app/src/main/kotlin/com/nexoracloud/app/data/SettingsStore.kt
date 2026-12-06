package com.nexoracloud.app.data

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.nexoracloud.app.ui.theme.DarkMode
import com.nexoracloud.app.ui.theme.MotionLevel
import com.nexoracloud.app.ui.theme.UiThemeId

/** Pengaturan tampilan; tersimpan di SharedPreferences dan reaktif untuk Compose. */
class SettingsStore(context: Context) {
    private val sp = context.getSharedPreferences("nexora_native_settings", Context.MODE_PRIVATE)

    private fun <E : Enum<E>> readEnum(key: String, default: E, parse: (String) -> E): E =
        runCatching { parse(sp.getString(key, default.name) ?: default.name) }.getOrDefault(default)

    var themeId by mutableStateOf(readEnum("theme", UiThemeId.LIQUID) { UiThemeId.valueOf(it) }); private set
    var darkMode by mutableStateOf(readEnum("dark", DarkMode.SYSTEM) { DarkMode.valueOf(it) }); private set
    var motion by mutableStateOf(readEnum("motion", MotionLevel.PREMIUM) { MotionLevel.valueOf(it) }); private set
    var animatedBg by mutableStateOf(sp.getBoolean("animbg", true)); private set
    var navLabels by mutableStateOf(sp.getBoolean("navlabels", true)); private set
    var gridColumns by mutableStateOf(sp.getInt("cols", 3)); private set
    var cardAlpha by mutableStateOf(sp.getFloat("alpha", 0.62f)); private set

    fun setTheme(v: UiThemeId) { themeId = v; sp.edit().putString("theme", v.name).apply() }
    fun setDarkMode(v: DarkMode) { darkMode = v; sp.edit().putString("dark", v.name).apply() }
    fun setMotion(v: MotionLevel) { motion = v; sp.edit().putString("motion", v.name).apply() }
    fun setAnimatedBg(v: Boolean) { animatedBg = v; sp.edit().putBoolean("animbg", v).apply() }
    fun setNavLabels(v: Boolean) { navLabels = v; sp.edit().putBoolean("navlabels", v).apply() }
    fun setGridColumns(v: Int) { gridColumns = v.coerceIn(2, 5); sp.edit().putInt("cols", gridColumns).apply() }
    fun setCardAlpha(v: Float) { cardAlpha = v.coerceIn(0.3f, 0.95f); sp.edit().putFloat("alpha", cardAlpha).apply() }
}
