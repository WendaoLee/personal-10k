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
        securePrefs.edit().clear().apply()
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

    companion object {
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
    }
}
