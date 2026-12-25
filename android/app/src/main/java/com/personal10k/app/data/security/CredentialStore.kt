package com.personal10k.app.data.security

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

data class PairedCredentials(
    val serverUrl: String,
    val deviceToken: String,
    val deviceId: String,
    val deviceName: String
)

data class AiConfig(
    val apiKey: String = "",
    val baseUrl: String = DEFAULT_BASE_URL,
    val visionModel: String = DEFAULT_VISION_MODEL,
    val chatModel: String = DEFAULT_CHAT_MODEL,
    val reasonerModel: String = DEFAULT_REASONER_MODEL,
    val ttsVoice: String = DEFAULT_TTS_VOICE,
    val amapApiKey: String = ""
) {
    val isConfigured: Boolean get() = apiKey.isNotBlank()
    val isAmapConfigured: Boolean get() = amapApiKey.isNotBlank()

    companion object {
        const val DEFAULT_BASE_URL = "https://api.deepseek.com"
        const val DEFAULT_VISION_MODEL = "deepseek-flash"
        const val DEFAULT_CHAT_MODEL = "deepseek-flash"
        const val DEFAULT_REASONER_MODEL = "deepseek-v4-pro"
        const val DEFAULT_TTS_VOICE = "stella"
    }
}

enum class ThemeMode { SYSTEM, LIGHT, DARK }

class CredentialStore(context: Context) {

    private val appContext = context.applicationContext

    // Hardware-backed Keystore preferences for server URL & Bearer device token
    private val securePrefs: SharedPreferences = createSecurePrefs(appContext)

    // Non-sensitive UI preferences
    private val uiPrefs: SharedPreferences =
        appContext.getSharedPreferences("p10k_ui_prefs", Context.MODE_PRIVATE)

    private fun createSecurePrefs(ctx: Context): SharedPreferences {
        return try {
            val masterKey = MasterKey.Builder(ctx)
                .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                .build()
            EncryptedSharedPreferences.create(
                ctx,
                SECURE_FILE,
                masterKey,
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
            )
        } catch (_: Exception) {
            // Recover cleanly if Android Keystore key was invalidated after OS restore
            ctx.deleteSharedPreferences(SECURE_FILE)
            val masterKey = MasterKey.Builder(ctx)
                .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                .build()
            EncryptedSharedPreferences.create(
                ctx,
                SECURE_FILE,
                masterKey,
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
            )
        }
    }

    fun getCredentials(): PairedCredentials? {
        val url = securePrefs.getString(KEY_SERVER_URL, null)?.trim().orEmpty()
        val token = securePrefs.getString(KEY_DEVICE_TOKEN, null)?.trim().orEmpty()
        val id = securePrefs.getString(KEY_DEVICE_ID, null)?.trim().orEmpty()
        val name = securePrefs.getString(KEY_DEVICE_NAME, null)?.trim().orEmpty()
        if (url.isEmpty() || token.isEmpty()) return null
        return PairedCredentials(
            serverUrl = url,
            deviceToken = token,
            deviceId = id,
            deviceName = name.ifEmpty { "Android" }
        )
    }

    fun isPaired(): Boolean = getCredentials() != null

    fun saveCredentials(creds: PairedCredentials) {
        securePrefs.edit()
            .putString(KEY_SERVER_URL, creds.serverUrl.trimEnd('/'))
            .putString(KEY_DEVICE_TOKEN, creds.deviceToken)
            .putString(KEY_DEVICE_ID, creds.deviceId)
            .putString(KEY_DEVICE_NAME, creds.deviceName)
            .apply()
    }

    fun clearCredentials() {
        securePrefs.edit()
            .remove(KEY_SERVER_URL)
            .remove(KEY_DEVICE_TOKEN)
            .remove(KEY_DEVICE_ID)
            .remove(KEY_DEVICE_NAME)
            .apply()
    }

    fun getAiConfig(): AiConfig {
        val key = securePrefs.getString(KEY_AI_API_KEY, "").orEmpty().trim()
        val amapKey = securePrefs.getString(KEY_AMAP_API_KEY, "").orEmpty().trim()
        val baseUrl = uiPrefs.getString(KEY_AI_BASE_URL, AiConfig.DEFAULT_BASE_URL)
            .orEmpty().trim().ifEmpty { AiConfig.DEFAULT_BASE_URL }
        val vision = uiPrefs.getString(KEY_AI_VISION_MODEL, AiConfig.DEFAULT_VISION_MODEL)
            .orEmpty().trim().ifEmpty { AiConfig.DEFAULT_VISION_MODEL }
        val chat = uiPrefs.getString(KEY_AI_CHAT_MODEL, AiConfig.DEFAULT_CHAT_MODEL)
            .orEmpty().trim().ifEmpty { AiConfig.DEFAULT_CHAT_MODEL }
        val reasoner = uiPrefs.getString(KEY_AI_REASONER_MODEL, AiConfig.DEFAULT_REASONER_MODEL)
            .orEmpty().trim().ifEmpty { AiConfig.DEFAULT_REASONER_MODEL }
        val ttsVoice = uiPrefs.getString(KEY_AI_TTS_VOICE, AiConfig.DEFAULT_TTS_VOICE)
            .orEmpty().trim().ifEmpty { AiConfig.DEFAULT_TTS_VOICE }
        return AiConfig(
            apiKey = key,
            baseUrl = baseUrl,
            visionModel = vision,
            chatModel = chat,
            reasonerModel = reasoner,
            ttsVoice = ttsVoice,
            amapApiKey = amapKey
        )
    }

    fun saveAiConfig(cfg: AiConfig) {
        securePrefs.edit()
            .putString(KEY_AI_API_KEY, cfg.apiKey.trim())
            .putString(KEY_AMAP_API_KEY, cfg.amapApiKey.trim())
            .apply()
        uiPrefs.edit()
            .putString(KEY_AI_BASE_URL, cfg.baseUrl.trim().trimEnd('/').ifEmpty { AiConfig.DEFAULT_BASE_URL })
            .putString(KEY_AI_VISION_MODEL, cfg.visionModel.trim().ifEmpty { AiConfig.DEFAULT_VISION_MODEL })
            .putString(KEY_AI_CHAT_MODEL, cfg.chatModel.trim().ifEmpty { AiConfig.DEFAULT_CHAT_MODEL })
            .putString(KEY_AI_REASONER_MODEL, cfg.reasonerModel.trim().ifEmpty { AiConfig.DEFAULT_REASONER_MODEL })
            .putString(KEY_AI_TTS_VOICE, cfg.ttsVoice.trim().ifEmpty { AiConfig.DEFAULT_TTS_VOICE })
            .apply()
    }

    fun getThemeMode(): ThemeMode {
        val raw = uiPrefs.getString(KEY_THEME, ThemeMode.SYSTEM.name)
        return runCatching { ThemeMode.valueOf(raw ?: ThemeMode.SYSTEM.name) }
            .getOrDefault(ThemeMode.SYSTEM)
    }

    fun setThemeMode(mode: ThemeMode) {
        uiPrefs.edit().putString(KEY_THEME, mode.name).apply()
    }

    fun isPlainTerm(): Boolean = uiPrefs.getBoolean(KEY_PLAIN_TERM, false)

    fun setPlainTerm(plain: Boolean) {
        uiPrefs.edit().putBoolean(KEY_PLAIN_TERM, plain).apply()
    }

    fun isMasked(): Boolean = uiPrefs.getBoolean(KEY_MASKED, false)

    fun setMasked(masked: Boolean) {
        uiPrefs.edit().putBoolean(KEY_MASKED, masked).apply()
    }

    fun getLastSyncTime(): String? = uiPrefs.getString(KEY_LAST_SYNC, null)

    fun setLastSyncTime(iso: String) {
        uiPrefs.edit().putString(KEY_LAST_SYNC, iso).apply()
    }

    fun getLastUpdateCheckMs(): Long = uiPrefs.getLong(KEY_LAST_UPDATE_CHECK, 0L)

    fun setLastUpdateCheckMs(ms: Long) {
        uiPrefs.edit().putLong(KEY_LAST_UPDATE_CHECK, ms).apply()
    }

    fun getAccountOrder(): List<String> {
        val raw = uiPrefs.getString(KEY_ACCOUNT_ORDER, null).orEmpty()
        return raw.split('\n').map { it.trim() }.filter { it.isNotEmpty() }
    }

    fun setAccountOrder(order: List<String>) {
        val clean = order.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        uiPrefs.edit().putString(KEY_ACCOUNT_ORDER, clean.joinToString("\n")).apply()
    }

    fun getSelectedPeriodKey(): String = uiPrefs.getString(KEY_SELECTED_PERIOD, "LIVE").orEmpty().ifBlank { "LIVE" }

    fun setSelectedPeriodKey(key: String) {
        uiPrefs.edit().putString(KEY_SELECTED_PERIOD, key.ifBlank { "LIVE" }).apply()
    }

    fun getAiMemorySyncSince(): Long = uiPrefs.getLong(KEY_AI_MEMORY_SYNC_SINCE, 0L)

    fun setAiMemorySyncSince(ms: Long) {
        uiPrefs.edit().putLong(KEY_AI_MEMORY_SYNC_SINCE, ms).apply()
    }

    fun getHubLastNotifiedId(): Long = uiPrefs.getLong(KEY_HUB_LAST_NOTIFIED_ID, 0L)

    fun setHubLastNotifiedId(id: Long) {
        uiPrefs.edit().putLong(KEY_HUB_LAST_NOTIFIED_ID, id).apply()
    }

    fun isHubRealtimeBgEnabled(): Boolean = uiPrefs.getBoolean(KEY_HUB_REALTIME_BG, false)

    fun setHubRealtimeBgEnabled(enabled: Boolean) {
        uiPrefs.edit().putBoolean(KEY_HUB_REALTIME_BG, enabled).apply()
    }

    fun getActiveChatPersona(): String =
        uiPrefs.getString(KEY_ACTIVE_PERSONA, "little").orEmpty().ifBlank { "little" }

    fun setActiveChatPersona(persona: String) {
        val clean = if (persona == "big") "big" else "little"
        uiPrefs.edit().putString(KEY_ACTIVE_PERSONA, clean).apply()
    }

    fun getSessionDistilledCount(sessionId: String): Int {
        if (sessionId.isBlank()) return 0
        val raw = uiPrefs.getString(KEY_DISTILLED_WATERMARKS, null) ?: return 0
        return runCatching {
            org.json.JSONObject(raw).optInt(sessionId, 0)
        }.getOrDefault(0)
    }

    fun setSessionDistilledCount(sessionId: String, msgCount: Int) {
        if (sessionId.isBlank()) return
        val obj = runCatching {
            org.json.JSONObject(uiPrefs.getString(KEY_DISTILLED_WATERMARKS, null) ?: "{}")
        }.getOrElse { org.json.JSONObject() }
        obj.put(sessionId, msgCount.coerceAtLeast(0))
        // Keep last 80 entries so prefs stay tiny
        val keys = obj.keys().asSequence().toList()
        if (keys.size > 80) {
            keys.take(keys.size - 80).forEach { obj.remove(it) }
        }
        uiPrefs.edit().putString(KEY_DISTILLED_WATERMARKS, obj.toString()).apply()
    }

    fun getPersonalMemoCacheJson(): String? = uiPrefs.getString(KEY_PERSONAL_MEMO_CACHE, null)

    fun setPersonalMemoCacheJson(raw: String) {
        uiPrefs.edit().putString(KEY_PERSONAL_MEMO_CACHE, raw).apply()
    }

    companion object {
        private const val KEY_PERSONAL_MEMO_CACHE = "personal_memo_cache_json"
        private const val KEY_DISTILLED_WATERMARKS = "ai_distilled_watermarks"
        private const val KEY_HUB_LAST_NOTIFIED_ID = "hub_last_notified_id"
        private const val KEY_HUB_REALTIME_BG = "hub_realtime_bg"
        private const val KEY_ACTIVE_PERSONA = "active_chat_persona"
        private const val SECURE_FILE = "p10k_secure_creds"
        private const val KEY_SERVER_URL = "server_url"
        private const val KEY_DEVICE_TOKEN = "device_token"
        private const val KEY_DEVICE_ID = "device_id"
        private const val KEY_DEVICE_NAME = "device_name"
        private const val KEY_THEME = "theme_mode"
        private const val KEY_PLAIN_TERM = "plain_term"
        private const val KEY_MASKED = "masked"
        private const val KEY_LAST_SYNC = "last_sync"
        private const val KEY_LAST_UPDATE_CHECK = "last_update_check_ms"
        private const val KEY_ACCOUNT_ORDER = "account_order"
        private const val KEY_SELECTED_PERIOD = "selected_period"
        private const val KEY_AI_API_KEY = "ai_api_key"
        private const val KEY_AMAP_API_KEY = "ai_amap_api_key"
        private const val KEY_AI_BASE_URL = "ai_base_url"
        private const val KEY_AI_VISION_MODEL = "ai_vision_model"
        private const val KEY_AI_CHAT_MODEL = "ai_chat_model"
        private const val KEY_AI_REASONER_MODEL = "ai_reasoner_model"
        private const val KEY_AI_TTS_VOICE = "ai_tts_voice"
        private const val KEY_AI_MEMORY_SYNC_SINCE = "ai_memory_sync_since_ms"
    }
}
