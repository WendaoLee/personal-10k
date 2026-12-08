package com.personal10k.app.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.personal10k.app.data.LedgerRepository
import com.personal10k.app.data.ai.AiChatMessage
import com.personal10k.app.data.ai.AiDraftEntry
import com.personal10k.app.data.ai.DeepSeekClient
import com.personal10k.app.data.ai.EncodedImage
import com.personal10k.app.data.ai.ImageEncoder
import com.personal10k.app.data.local.AccountCacheEntity
import com.personal10k.app.data.local.AppDatabase
import com.personal10k.app.data.local.PendingEntryEntity
import com.personal10k.app.data.local.SyncedTxEntity
import com.personal10k.app.data.remote.ApiClient
import com.personal10k.app.data.remote.MobileSnapshotDto
import com.personal10k.app.data.remote.UnauthorizedException
import com.personal10k.app.data.security.AiConfig
import com.personal10k.app.data.security.CredentialStore
import com.personal10k.app.data.security.PairedCredentials
import com.personal10k.app.data.security.ThemeMode
import com.personal10k.app.data.update.AppReleaseInfo
import com.personal10k.app.data.update.AppUpdater
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID

data class UiBanner(val message: String, val isError: Boolean = false, val id: Long = System.currentTimeMillis())

data class UpdateUiState(
    val checking: Boolean = false,
    val release: AppReleaseInfo? = null,
    val showSheet: Boolean = false,
    val downloading: Boolean = false,
    val downloadedBytes: Long = 0L,
    val totalBytes: Long = 0L,
    val verifiedFile: File? = null,
    val statusNote: String? = null,
    val error: String? = null
) {
    val hasUpdate: Boolean get() = release?.isNewer == true
    val progress: Float get() = if (totalBytes > 0L) (downloadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) else 0f
}

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val creds = CredentialStore(application)
    private val db = AppDatabase.getInstance(application)
    private val api = ApiClient()
    private val repo = LedgerRepository(db, api, creds)
    private val updater = AppUpdater()
    private val aiClient = DeepSeekClient()

    private val _credentials = MutableStateFlow(creds.getCredentials())
    val credentials: StateFlow<PairedCredentials?> = _credentials.asStateFlow()

    private val _themeMode = MutableStateFlow(creds.getThemeMode())
    val themeMode: StateFlow<ThemeMode> = _themeMode.asStateFlow()

    private val _plainTerm = MutableStateFlow(creds.isPlainTerm())
    val plainTerm: StateFlow<Boolean> = _plainTerm.asStateFlow()

    private val _masked = MutableStateFlow(creds.isMasked())
    val masked: StateFlow<Boolean> = _masked.asStateFlow()

    private val _accountOrder = MutableStateFlow(creds.getAccountOrder())
    val accountOrder: StateFlow<List<String>> = _accountOrder.asStateFlow()

    private val _selectedPeriodKey = MutableStateFlow(creds.getSelectedPeriodKey())
    val selectedPeriodKey: StateFlow<String> = _selectedPeriodKey.asStateFlow()

    private val _isMutating = MutableStateFlow(false)
    val isMutating: StateFlow<Boolean> = _isMutating.asStateFlow()

    private val _aiConfig = MutableStateFlow(creds.getAiConfig())
    val aiConfig: StateFlow<AiConfig> = _aiConfig.asStateFlow()

    private val _aiMessages = MutableStateFlow<List<AiChatMessage>>(emptyList())
    val aiMessages: StateFlow<List<AiChatMessage>> = _aiMessages.asStateFlow()

    private val _aiPendingImages = MutableStateFlow<List<EncodedImage>>(emptyList())
    val aiPendingImages: StateFlow<List<EncodedImage>> = _aiPendingImages.asStateFlow()

    private val _isAiSending = MutableStateFlow(false)
    val isAiSending: StateFlow<Boolean> = _isAiSending.asStateFlow()

    private val _isTestingAiConfig = MutableStateFlow(false)
    val isTestingAiConfig: StateFlow<Boolean> = _isTestingAiConfig.asStateFlow()

    private val _aiConfigTestResult = MutableStateFlow<String?>(null)
    val aiConfigTestResult: StateFlow<String?> = _aiConfigTestResult.asStateFlow()

    private val _aiUseReasoner = MutableStateFlow(false)
    val aiUseReasoner: StateFlow<Boolean> = _aiUseReasoner.asStateFlow()

    private val _openAiRequested = MutableStateFlow(false)
    val openAiRequested: StateFlow<Boolean> = _openAiRequested.asStateFlow()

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

    private val _updateState = MutableStateFlow(UpdateUiState())
    val updateState: StateFlow<UpdateUiState> = _updateState.asStateFlow()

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
        maybeCheckUpdatesSilently()
    }

    private fun maybeCheckUpdatesSilently() {
        val now = System.currentTimeMillis()
        val cooldownMs = 24L * 3600L * 1000L
        if (now - creds.getLastUpdateCheckMs() >= cooldownMs) {
            checkForUpdates(manual = false)
        }
    }

    fun checkForUpdates(manual: Boolean) {
        if (_updateState.value.checking || _updateState.value.downloading) return
        viewModelScope.launch {
            _updateState.value = _updateState.value.copy(
                checking = true,
                error = null,
                statusNote = if (manual) "正在连接 GitHub Releases..." else null
            )
            try {
                val info = updater.checkLatestRelease()
                creds.setLastUpdateCheckMs(System.currentTimeMillis())
                _updateState.value = _updateState.value.copy(
                    checking = false,
                    release = info,
                    showSheet = manual && info.isNewer,
                    statusNote = if (info.isNewer) "发现新版本 v${info.versionName}" else "当前已是最新版本",
                    error = null
                )
                if (manual && !info.isNewer) {
                    _banner.value = UiBanner("当前已是最新版本 (v${info.versionName})")
                }
            } catch (e: Exception) {
                _updateState.value = _updateState.value.copy(
                    checking = false,
                    error = e.message ?: "检查更新失败",
                    statusNote = null
                )
                if (manual) {
                    _banner.value = UiBanner("检查更新失败：${e.message}", isError = true)
                }
            }
        }
    }

    fun openUpdateSheet() {
        val st = _updateState.value
        if (st.release != null && st.release.isNewer) {
            _updateState.value = st.copy(showSheet = true, error = null)
        } else {
            checkForUpdates(manual = true)
        }
    }

    fun dismissUpdateSheet() {
        if (_updateState.value.downloading) return
        _updateState.value = _updateState.value.copy(showSheet = false)
    }

    fun downloadAndInstallUpdate() {
        val rel = _updateState.value.release ?: return
        if (_updateState.value.downloading) return

        // If already downloaded & verified, launch installer immediately
        val existing = _updateState.value.verifiedFile
        if (existing != null && existing.exists()) {
            val launched = updater.launchInstaller(getApplication(), existing)
            if (!launched) {
                _updateState.value = _updateState.value.copy(
                    statusNote = "请允许「安装未知应用」权限后再次点击安装"
                )
            }
            return
        }

        viewModelScope.launch {
            _updateState.value = _updateState.value.copy(
                downloading = true,
                downloadedBytes = 0L,
                totalBytes = rel.apkSizeBytes,
                error = null,
                statusNote = "正在从 GitHub 下载安装包..."
            )
            try {
                val file = updater.downloadAndVerifyApk(getApplication(), rel) { done, total ->
                    _updateState.value = _updateState.value.copy(
                        downloadedBytes = done,
                        totalBytes = total
                    )
                }
                _updateState.value = _updateState.value.copy(
                    downloading = false,
                    verifiedFile = file,
                    statusNote = "SHA-256 校验通过，正在调起安装器"
                )
                val launched = updater.launchInstaller(getApplication(), file)
                if (!launched) {
                    _updateState.value = _updateState.value.copy(
                        statusNote = "已打开权限页，请开启「允许来自此来源的应用」后返回点安装"
                    )
                }
            } catch (e: Exception) {
                _updateState.value = _updateState.value.copy(
                    downloading = false,
                    error = e.message ?: "下载或校验失败",
                    statusNote = null
                )
            }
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
    }

    fun setThemeMode(mode: ThemeMode) {
        _themeMode.value = mode
        creds.setThemeMode(mode)
    }

    fun updateAccountOrder(order: List<String>) {
        val clean = order.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        _accountOrder.value = clean
        creds.setAccountOrder(clean)
    }

    fun resetAccountOrder() {
        _accountOrder.value = emptyList()
        creds.setAccountOrder(emptyList())
        _banner.value = UiBanner("已恢复默认账户顺序")
    }

    fun selectPeriod(periodKey: String) {
        if (_isSyncing.value || _isMutating.value) return
        viewModelScope.launch {
            _isSyncing.value = true
            try {
                val snap = repo.switchPeriod(periodKey)
                _selectedPeriodKey.value = snap.activePeriodKey
                _lastSyncTime.value = snap.serverTime
                _authExpired.value = false
            } catch (e: UnauthorizedException) {
                _authExpired.value = true
                _banner.value = UiBanner("设备凭证已失效，请在设置中重新扫码绑定", isError = true)
            } catch (e: Exception) {
                _banner.value = UiBanner(e.message ?: "切换账期失败", isError = true)
            } finally {
                _isSyncing.value = false
            }
        }
    }

    fun closePeriod(endDate: String, label: String, onSuccess: () -> Unit = {}) {
        if (_isMutating.value) return
        viewModelScope.launch {
            _isMutating.value = true
            try {
                val snap = repo.closePeriod(endDate, label)
                _selectedPeriodKey.value = snap.activePeriodKey
                _lastSyncTime.value = snap.serverTime
                _authExpired.value = false
                onSuccess()
                _banner.value = UiBanner("已冻结至 $endDate 并写入余额快照")
            } catch (e: UnauthorizedException) {
                _authExpired.value = true
                _banner.value = UiBanner("设备凭证已失效，请重新扫码绑定", isError = true)
            } catch (e: Exception) {
                _banner.value = UiBanner(e.message ?: "结算冻结失败", isError = true)
            } finally {
                _isMutating.value = false
            }
        }
    }

    fun reopenLastPeriod(onSuccess: () -> Unit = {}) {
        if (_isMutating.value) return
        viewModelScope.launch {
            _isMutating.value = true
            try {
                val snap = repo.reopenLastPeriod()
                _selectedPeriodKey.value = snap.activePeriodKey
                _lastSyncTime.value = snap.serverTime
                _authExpired.value = false
                onSuccess()
                _banner.value = UiBanner("已撤销最近一次结算冻结")
            } catch (e: UnauthorizedException) {
                _authExpired.value = true
                _banner.value = UiBanner("设备凭证已失效，请重新扫码绑定", isError = true)
            } catch (e: Exception) {
                _banner.value = UiBanner(e.message ?: "撤销冻结失败", isError = true)
            } finally {
                _isMutating.value = false
            }
        }
    }

    fun updateSyncedTx(
        id: String,
        clientId: String?,
        date: String,
        type: String,
        payee: String,
        memo: String,
        amount: Double,
        category: String,
        payAccount: String,
        onSuccess: () -> Unit = {}
    ) {
        if (_isMutating.value) return
        viewModelScope.launch {
            _isMutating.value = true
            try {
                val snap = repo.updateSyncedTransaction(
                    id = id,
                    clientId = clientId,
                    periodKey = _selectedPeriodKey.value,
                    date = date,
                    type = type,
                    payee = payee,
                    memo = memo,
                    amount = amount,
                    category = category,
                    payAccount = payAccount
                )
                _lastSyncTime.value = snap.serverTime
                _authExpired.value = false
                onSuccess()
                _banner.value = UiBanner("已修改流水并更新报表")
            } catch (e: UnauthorizedException) {
                _authExpired.value = true
                _banner.value = UiBanner("设备凭证已失效，请重新扫码绑定", isError = true)
            } catch (e: Exception) {
                _banner.value = UiBanner(e.message ?: "修改失败", isError = true)
            } finally {
                _isMutating.value = false
            }
        }
    }

    fun deleteSyncedTx(id: String, clientId: String?, onSuccess: () -> Unit = {}) {
        if (_isMutating.value) return
        viewModelScope.launch {
            _isMutating.value = true
            try {
                val snap = repo.deleteSyncedTransaction(
                    id = id,
                    clientId = clientId,
                    periodKey = _selectedPeriodKey.value
                )
                _lastSyncTime.value = snap.serverTime
                _authExpired.value = false
                onSuccess()
                _banner.value = UiBanner("已删除该笔流水")
            } catch (e: UnauthorizedException) {
                _authExpired.value = true
                _banner.value = UiBanner("设备凭证已失效，请重新扫码绑定", isError = true)
            } catch (e: Exception) {
                _banner.value = UiBanner(e.message ?: "删除失败", isError = true)
            } finally {
                _isMutating.value = false
            }
        }
    }

    fun updatePendingEntry(entry: PendingEntryEntity, onSuccess: () -> Unit = {}) {
        viewModelScope.launch {
            try {
                repo.updatePendingEntry(entry)
                onSuccess()
                _banner.value = UiBanner("已更新草稿并尝试同步")
                syncNow(silent = true)
            } catch (e: Exception) {
                _banner.value = UiBanner("更新草稿失败：${e.message}", isError = true)
            }
        }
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
                _banner.value = UiBanner("已入账并同步")
                syncNow(silent = true)
            } catch (e: Exception) {
                _banner.value = UiBanner("保存失败：${e.message}", isError = true)
            }
        }
    }

    fun syncNow(silent: Boolean = false) {
        if (_isSyncing.value || _credentials.value == null) return
        viewModelScope.launch {
            _isSyncing.value = true
            try {
                val out = repo.syncNow(periodKey = _selectedPeriodKey.value)
                _lastSyncTime.value = out.serverTime.ifBlank { creds.getLastSyncTime() }
                _authExpired.value = false
                if (!silent || out.rejectedCount > 0) {
                    val msg = buildString {
                        if (out.syncedCount > 0) append("已同步 ${out.syncedCount} 笔记录")
                        else append("账本已是最新")
                        if (out.rejectedCount > 0) append("，${out.rejectedCount} 笔校验失败")
                    }
                    _banner.value = UiBanner(msg, isError = out.rejectedCount > 0)
                }
            } catch (e: UnauthorizedException) {
                _authExpired.value = true
                _banner.value = UiBanner("设备凭证已失效，请在设置中重新扫码绑定", isError = true)
            } catch (e: Exception) {
                if (!silent) {
                    _banner.value = UiBanner("当前离线，记录已安全存在本机", isError = true)
                }
            } finally {
                _isSyncing.value = false
            }
        }
    }

    fun deleteUnsynced(clientId: String) {
        viewModelScope.launch {
            repo.deleteUnsynced(clientId)
            _banner.value = UiBanner("已删除待同步草稿")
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
            _banner.value = UiBanner("已清除本机凭证")
        }
    }

    suspend fun buildExportText(): String = repo.buildLocalBeancountExport()

    // ===== Client-side DeepSeek AI Assistant =====

    fun consumeOpenAiRequest() {
        _openAiRequested.value = false
    }

    fun receiveSharedImages(uris: List<Uri>) {
        if (uris.isEmpty()) return
        _openAiRequested.value = true
        attachAiImages(uris)
    }

    fun saveAiConfig(cfg: AiConfig) {
        creds.saveAiConfig(cfg)
        _aiConfig.value = creds.getAiConfig()
        _banner.value = UiBanner("AI 配置已保存在本机 Keystore")
    }

    fun clearAiConfigTestResult() {
        _aiConfigTestResult.value = null
    }

    fun testAiConfig(cfg: AiConfig) {
        if (_isTestingAiConfig.value) return
        viewModelScope.launch {
            _isTestingAiConfig.value = true
            _aiConfigTestResult.value = null
            try {
                val models = aiClient.testConnection(cfg)
                val preview = models.take(5).joinToString(", ")
                _aiConfigTestResult.value = if (models.isNotEmpty()) {
                    "连接成功，可用模型：$preview"
                } else {
                    "连接成功"
                }
            } catch (e: Exception) {
                _aiConfigTestResult.value = e.message ?: "连接失败"
            } finally {
                _isTestingAiConfig.value = false
            }
        }
    }

    fun toggleAiReasoner() {
        _aiUseReasoner.value = !_aiUseReasoner.value
    }

    fun attachAiImages(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            val current = _aiPendingImages.value.toMutableList()
            for (u in uris) {
                if (current.size >= 4) break
                runCatching {
                    ImageEncoder.encodeUri(getApplication(), u, UUID.randomUUID().toString())
                }.onSuccess { encoded ->
                    current.add(encoded)
                }.onFailure { err ->
                    _banner.value = UiBanner("图片读取失败：${err.message}", isError = true)
                }
            }
            _aiPendingImages.value = current
        }
    }

    fun removeAiPendingImage(id: String) {
        _aiPendingImages.value = _aiPendingImages.value.filterNot { it.id == id }
    }

    fun clearAiChat() {
        if (_isAiSending.value) return
        _aiMessages.value = emptyList()
        _aiPendingImages.value = emptyList()
    }

    fun sendAiMessage(rawText: String) {
        if (_isAiSending.value) return
        val cfg = _aiConfig.value
        if (!cfg.isConfigured) {
            _banner.value = UiBanner("请先配置 DeepSeek API Key", isError = true)
            return
        }
        val text = rawText.trim()
        val images = _aiPendingImages.value
        if (text.isEmpty() && images.isEmpty()) return

        val historySnapshot = _aiMessages.value
        val userMsg = AiChatMessage(
            role = "user",
            text = text.ifEmpty { "请识别截图中的账单并整理记账草稿" },
            imagePreviews = images
        )
        _aiMessages.value = historySnapshot + userMsg
        _aiPendingImages.value = emptyList()

        viewModelScope.launch {
            _isAiSending.value = true
            try {
                val res = aiClient.chat(
                    config = cfg,
                    useReasoner = _aiUseReasoner.value,
                    history = historySnapshot,
                    userText = text,
                    attachedImages = images,
                    snapshot = snapshot.value,
                    accounts = cachedAccounts.value,
                    syncedTxs = syncedTxs.value,
                    unsynced = unsyncedEntries.value
                )
                val assistantMsg = AiChatMessage(
                    role = "assistant",
                    text = res.replyText,
                    reasoning = res.reasoningText,
                    modelUsed = res.modelUsed,
                    drafts = res.drafts
                )
                _aiMessages.value = _aiMessages.value + assistantMsg
            } catch (e: Exception) {
                val errMsg = AiChatMessage(
                    role = "assistant",
                    text = e.message ?: "请求 DeepSeek 失败，请检查网络或 API Key",
                    isError = true
                )
                _aiMessages.value = _aiMessages.value + errMsg
            } finally {
                _isAiSending.value = false
            }
        }
    }

    fun updateAiDraft(msgId: String, updated: AiDraftEntry) {
        _aiMessages.value = _aiMessages.value.map { msg ->
            if (msg.id != msgId) msg
            else msg.copy(drafts = msg.drafts.map { if (it.id == updated.id) updated else it })
        }
    }

    fun commitAiDraft(msgId: String, draft: AiDraftEntry) {
        if (draft.committed || draft.frozenWarning != null) return
        viewModelScope.launch {
            try {
                repo.saveEntryLocally(
                    date = draft.date,
                    type = draft.type,
                    payee = draft.payee,
                    memo = draft.memo,
                    amount = draft.amount,
                    category = draft.category,
                    payAccount = draft.payAccount
                )
                updateAiDraft(msgId, draft.copy(committed = true))
                _banner.value = UiBanner("已确认入账并同步")
                syncNow(silent = true)
            } catch (e: Exception) {
                _banner.value = UiBanner("入账失败：${e.message}", isError = true)
            }
        }
    }

    fun commitAllAiDrafts(msgId: String) {
        val msg = _aiMessages.value.firstOrNull { it.id == msgId } ?: return
        val targets = msg.drafts.filter { !it.committed && it.frozenWarning == null }
        if (targets.isEmpty()) return
        viewModelScope.launch {
            var count = 0
            val committedIds = mutableSetOf<String>()
            for (d in targets) {
                runCatching {
                    repo.saveEntryLocally(
                        date = d.date,
                        type = d.type,
                        payee = d.payee,
                        memo = d.memo,
                        amount = d.amount,
                        category = d.category,
                        payAccount = d.payAccount
                    )
                    committedIds.add(d.id)
                    count++
                }
            }
            if (committedIds.isNotEmpty()) {
                _aiMessages.value = _aiMessages.value.map { m ->
                    if (m.id != msgId) m
                    else m.copy(drafts = m.drafts.map { if (it.id in committedIds) it.copy(committed = true) else it })
                }
                _banner.value = UiBanner("已批量入账 $count 笔并同步")
                syncNow(silent = true)
            }
        }
    }
}
