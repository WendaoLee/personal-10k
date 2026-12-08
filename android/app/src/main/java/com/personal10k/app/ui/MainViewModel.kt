package com.personal10k.app.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.personal10k.app.data.LedgerRepository
import com.personal10k.app.data.local.AccountCacheEntity
import com.personal10k.app.data.local.AppDatabase
import com.personal10k.app.data.local.PendingEntryEntity
import com.personal10k.app.data.local.SyncedTxEntity
import com.personal10k.app.data.remote.ApiClient
import com.personal10k.app.data.remote.MobileSnapshotDto
import com.personal10k.app.data.remote.UnauthorizedException
import com.personal10k.app.data.security.CredentialStore
import com.personal10k.app.data.security.PairedCredentials
import com.personal10k.app.data.security.ThemeMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class UiBanner(val message: String, val isError: Boolean = false, val id: Long = System.currentTimeMillis())

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val creds = CredentialStore(application)
    private val db = AppDatabase.getInstance(application)
    private val api = ApiClient()
    private val repo = LedgerRepository(db, api, creds)

    private val _credentials = MutableStateFlow(creds.getCredentials())
    val credentials: StateFlow<PairedCredentials?> = _credentials.asStateFlow()

    private val _themeMode = MutableStateFlow(creds.getThemeMode())
    val themeMode: StateFlow<ThemeMode> = _themeMode.asStateFlow()

    private val _plainTerm = MutableStateFlow(creds.isPlainTerm())
    val plainTerm: StateFlow<Boolean> = _plainTerm.asStateFlow()

    private val _masked = MutableStateFlow(creds.isMasked())
    val masked: StateFlow<Boolean> = _masked.asStateFlow()

    private val _lastSyncTime = MutableStateFlow(creds.getLastSyncTime())
    val lastSyncTime: StateFlow<String?> = _lastSyncTime.asStateFlow()

    private val _isSyncing = MutableStateFlow(false)
    val isSyncing: StateFlow<Boolean> = _isSyncing.asStateFlow()

    private val _isPairing = MutableStateFlow(false)
    val isPairing: StateFlow<Boolean> = _isPairing.asStateFlow()

    private val _pairingError = MutableStateFlow<String?>(null)
    val pairingError: StateFlow<String?> = _pairingError.asStateFlow()

    private val _authExpired = MutableStateFlow(false)
    val authExpired: StateFlow<Boolean> = _authExpired.asStateFlow()

    private val _banner = MutableStateFlow<UiBanner?>(null)
    val banner: StateFlow<UiBanner?> = _banner.asStateFlow()

    val unsyncedEntries: StateFlow<List<PendingEntryEntity>> = repo.unsyncedEntries
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val cachedAccounts: StateFlow<List<AccountCacheEntity>> = repo.cachedAccounts
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val syncedTxs: StateFlow<List<SyncedTxEntity>> = repo.syncedTxs
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val snapshot: StateFlow<MobileSnapshotDto?> = repo.cachedSnapshot
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    init {
        if (_credentials.value != null) {
            syncNow(silent = true)
        }
    }

    fun clearBanner() {
        _banner.value = null
    }

    fun clearPairingError() {
        _pairingError.value = null
    }

    fun toggleMask() {
        val next = !_masked.value
        _masked.value = next
        creds.setMasked(next)
    }

    fun togglePlainTerm() {
        val next = !_plainTerm.value
        _plainTerm.value = next
        creds.setPlainTerm(next)
        _banner.value = UiBanner(if (next) "已切换：生活白话术语" else "已切换：标准财报术语 (10-K)")
    }

    fun setThemeMode(mode: ThemeMode) {
        _themeMode.value = mode
        creds.setThemeMode(mode)
    }

    fun cycleTheme() {
        val next = when (_themeMode.value) {
            ThemeMode.SYSTEM -> ThemeMode.DARK
            ThemeMode.DARK -> ThemeMode.LIGHT
            ThemeMode.LIGHT -> ThemeMode.SYSTEM
        }
        setThemeMode(next)
    }

    fun pairByPassword(serverUrl: String, password: String) {
        if (_isPairing.value) return
        if (serverUrl.isBlank() || password.isBlank()) {
            _pairingError.value = "请填写服务器地址和访问密码"
            return
        }
        viewModelScope.launch {
            _isPairing.value = true
            _pairingError.value = null
            try {
                val out = repo.pairByPassword(serverUrl, password)
                _credentials.value = creds.getCredentials()
                _lastSyncTime.value = out.serverTime.ifBlank { creds.getLastSyncTime() }
                _authExpired.value = false
                _banner.value = UiBanner("绑定成功，已完成首次同步")
            } catch (e: Exception) {
                _pairingError.value = e.message ?: "绑定失败，请检查地址与密码"
            } finally {
                _isPairing.value = false
            }
        }
    }

    fun pairByQr(rawQr: String) {
        if (_isPairing.value) return
        viewModelScope.launch {
            _isPairing.value = true
            _pairingError.value = null
            try {
                val out = repo.pairByQrRaw(rawQr)
                _credentials.value = creds.getCredentials()
                _lastSyncTime.value = out.serverTime.ifBlank { creds.getLastSyncTime() }
                _authExpired.value = false
                _banner.value = UiBanner("扫码绑定成功，已同步最新账本")
            } catch (e: Exception) {
                _pairingError.value = e.message ?: "扫码配对失败"
            } finally {
                _isPairing.value = false
            }
        }
    }

    fun recordEntry(
        date: String,
        type: String,
        payee: String,
        memo: String,
        amount: Double,
        category: String,
        payAccount: String,
        onSaved: () -> Unit = {}
    ) {
        viewModelScope.launch {
            try {
                repo.saveEntryLocally(
                    date = date,
                    type = type,
                    payee = payee,
                    memo = memo,
                    amount = amount,
                    category = category,
                    payAccount = payAccount
                )
                onSaved()
                _banner.value = UiBanner("已存入本机 SQLite，正在后台同步...")
                syncNow(silent = true)
            } catch (e: Exception) {
                _banner.value = UiBanner("本地保存失败：${e.message}", isError = true)
            }
        }
    }

    fun syncNow(silent: Boolean = false) {
        if (_isSyncing.value || _credentials.value == null) return
        viewModelScope.launch {
            _isSyncing.value = true
            try {
                val out = repo.syncNow()
                _lastSyncTime.value = out.serverTime.ifBlank { creds.getLastSyncTime() }
                _authExpired.value = false
                if (!silent || out.syncedCount > 0 || out.rejectedCount > 0) {
                    val msg = buildString {
                        if (out.syncedCount > 0) append("已同步 ${out.syncedCount} 笔")
                        else append("账本已是最新")
                        if (out.rejectedCount > 0) append("，${out.rejectedCount} 笔被拒需检查")
                    }
                    _banner.value = UiBanner(msg, isError = out.rejectedCount > 0)
                }
            } catch (e: UnauthorizedException) {
                _authExpired.value = true
                _banner.value = UiBanner("设备凭证已失效或被吊销，请重新扫码绑定（本地数据已保留）", isError = true)
            } catch (e: Exception) {
                if (!silent) {
                    _banner.value = UiBanner("离线或网络不可达，记账仍保存在本机：${e.message}", isError = true)
                }
            } finally {
                _isSyncing.value = false
            }
        }
    }

    fun deleteUnsynced(clientId: String) {
        viewModelScope.launch {
            repo.deleteUnsynced(clientId)
            _banner.value = UiBanner("已删除本地待同步记录")
        }
    }

    fun retryRejected(clientId: String) {
        viewModelScope.launch {
            repo.retryEntry(clientId)
            syncNow(silent = false)
        }
    }

    fun unbindDevice() {
        viewModelScope.launch {
            repo.unbindDevice()
            _credentials.value = null
            _authExpired.value = false
            _lastSyncTime.value = null
            _banner.value = UiBanner("已清除本机设备凭证")
        }
    }

    suspend fun buildExportText(): String = repo.buildLocalBeancountExport()
}
