package com.nexoracloud.app.data.backup

import com.nexoracloud.app.data.SettingsStore
import com.nexoracloud.app.ui.theme.DarkMode
import com.nexoracloud.app.ui.theme.MotionLevel
import com.nexoracloud.app.ui.theme.UiThemeId
import org.json.JSONObject
import java.time.Instant

/** Membangun & menerapkan isi backup (kompatibel dengan kunci `secrets`/`tgConfig` versi web). */
object BackupManager {
    fun build(s: SettingsStore, includeSecrets: Boolean): JSONObject {
        val tg = JSONObject()
            .put("apiId", s.apiId).put("apiHash", if (includeSecrets) s.apiHash else "")
            .put("proxyType", s.proxyType).put("proxyHost", s.proxyHost).put("proxyPort", s.proxyPort)
            .put("proxyUser", s.proxyUser)
            .put("proxyPass", if (includeSecrets) s.proxyPass else "")
            .put("proxySecret", if (includeSecrets) s.proxySecret else "")
        val link = JSONObject()
            .put("githubRepo", s.str("gh_repo")).put("githubBranch", s.str("gh_branch", "main"))
            .put("githubToken", if (includeSecrets) s.str("gh_token") else "")
            .put("googleAccessToken", if (includeSecrets) s.str("gdrive_token") else "")
        val native = JSONObject()
            .put("theme", s.themeId.name).put("darkMode", s.darkMode.name).put("motion", s.motion.name)
            .put("animatedBg", s.animatedBg).put("navLabels", s.navLabels).put("gridColumns", s.gridColumns).put("cardAlpha", s.cardAlpha.toDouble())
            .put("cloudChatId", s.cloudChatId).put("cloudChatTitle", s.cloudChatTitle)
            .put("gdriveFolder", s.str("gdrive_folder", "Nexora")).put("githubFolder", s.str("gh_folder", "Nexora"))
            .put("uploadPrefix", s.str("upload_prefix", "Cadangan")).put("confirmDelete", s.bool("confirm_delete", true))
            .put("autoBackup", JSONObject()
                .put("enabled", s.bool("ab_enabled")).put("intervalHours", s.int("ab_hours", 12)).put("wifiOnly", s.bool("ab_wifi", true))
                .put("charging", s.bool("ab_charging")).put("target", s.str("ab_target", "telegram")).put("albums", s.str("ab_buckets")))
        val root = JSONObject()
            .put("format", "nexora-backup-v1").put("exportedAt", Instant.now().toString()).put("version", "6.0.0-native")
            .put("storageTitle", s.cloudChatTitle).put("storageChatId", s.cloudChatId)
            .put("tgConfig", tg).put("linkConfig", link).put("native", native)
        if (includeSecrets) {
            root.put("secrets", JSONObject()
                .put("telegram_app_api_id", s.apiId).put("telegram_app_api_hash", s.apiHash)
                .put("github_pat", s.str("gh_token")).put("github_repo", s.str("gh_repo"))
                .put("google_access_token", s.str("gdrive_token"))
                .put("proxy_secret", s.proxySecret).put("proxy_password", s.proxyPass))
        }
        return root
    }

    /** Menerapkan backup (native maupun dari versi web). Mengembalikan ringkasan. */
    fun apply(s: SettingsStore, p: JSONObject): String {
        var n = 0
        val sec = p.optJSONObject("secrets")
        val tg = p.optJSONObject("tgConfig")
        val link = p.optJSONObject("linkConfig")
        fun pick(vararg v: String?): String = v.firstOrNull { !it.isNullOrBlank() }.orEmpty()

        val apiId = pick(sec?.optString("telegram_app_api_id"), tg?.optString("apiId"))
        val apiHash = pick(sec?.optString("telegram_app_api_hash"), tg?.optString("apiHash"))
        if (apiId.isNotEmpty() || apiHash.isNotEmpty()) { s.setTelegramCreds(apiId.ifEmpty { s.apiId }, apiHash.ifEmpty { s.apiHash }); n++ }
        if (tg != null && tg.optString("proxyType").isNotEmpty()) {
            s.setProxy(
                tg.optString("proxyType", "none").let { if (it in listOf("none", "socks5", "mtproto")) it else "none" },
                tg.optString("proxyHost"), tg.optString("proxyPort", "1080"), tg.optString("proxyUser"),
                pick(sec?.optString("proxy_password"), tg.optString("proxyPass")), pick(sec?.optString("proxy_secret"), tg.optString("proxySecret")),
            ); n++
        }
        pick(sec?.optString("github_pat"), link?.optString("githubToken")).takeIf { it.isNotEmpty() }?.let { s.put("gh_token", it); n++ }
        pick(sec?.optString("github_repo"), link?.optString("githubRepo")).takeIf { it.isNotEmpty() }?.let { s.put("gh_repo", it); n++ }
        link?.optString("githubBranch")?.takeIf { it.isNotEmpty() }?.let { s.put("gh_branch", it) }
        pick(sec?.optString("google_access_token"), link?.optString("googleAccessToken")).takeIf { it.isNotEmpty() }?.let { s.put("gdrive_token", it); n++ }
        if (p.has("storageChatId")) { s.setCloudChat(p.optLong("storageChatId"), p.optString("storageTitle", "Saved Messages")); n++ }

        p.optJSONObject("native")?.let { nat ->
            runCatching { s.setTheme(UiThemeId.valueOf(nat.optString("theme"))) }
            runCatching { s.setDarkMode(DarkMode.valueOf(nat.optString("darkMode"))) }
            runCatching { s.setMotion(MotionLevel.valueOf(nat.optString("motion"))) }
            if (nat.has("animatedBg")) s.setAnimatedBg(nat.optBoolean("animatedBg", true))
            if (nat.has("navLabels")) s.setNavLabels(nat.optBoolean("navLabels", true))
            if (nat.has("gridColumns")) s.setGridColumns(nat.optInt("gridColumns", 3))
            if (nat.has("cardAlpha")) s.setCardAlpha(nat.optDouble("cardAlpha", 0.62).toFloat())
            nat.optString("gdriveFolder").takeIf { it.isNotEmpty() }?.let { s.put("gdrive_folder", it) }
            nat.optString("githubFolder").takeIf { it.isNotEmpty() }?.let { s.put("gh_folder", it) }
            nat.optString("uploadPrefix").takeIf { it.isNotEmpty() }?.let { s.put("upload_prefix", it) }
            if (nat.has("confirmDelete")) s.put("confirm_delete", nat.optBoolean("confirmDelete", true))
            nat.optJSONObject("autoBackup")?.let { ab ->
                s.put("ab_enabled", ab.optBoolean("enabled")); s.put("ab_hours", ab.optInt("intervalHours", 12))
                s.put("ab_wifi", ab.optBoolean("wifiOnly", true)); s.put("ab_charging", ab.optBoolean("charging"))
                s.put("ab_target", ab.optString("target", "telegram")); s.put("ab_buckets", ab.optString("albums"))
            }
            n++
        }
        return if (n == 0) "Tidak ada data yang dikenali di file ini." else "Pemulihan selesai ($n kelompok pengaturan diterapkan)."
    }
}
