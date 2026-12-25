package com.personal10k.app.ui

import android.app.Application
import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.personal10k.app.data.LedgerRepository
import com.personal10k.app.data.ai.AiChatMessage
import com.personal10k.app.data.ai.AiDraftEntry
import com.personal10k.app.data.ai.AiMemoryStore
import com.personal10k.app.data.ai.AttachedDocument
import com.personal10k.app.data.ai.BigJingjingClient
import com.personal10k.app.data.ai.ChatImageStore
import com.personal10k.app.data.ai.ConversationSearchHit
import com.personal10k.app.data.ai.DeepSeekBalanceResult
import com.personal10k.app.data.ai.DeepSeekClient
import com.personal10k.app.data.ai.EncodedImage
import com.personal10k.app.data.ai.HubActiveRunDto
import com.personal10k.app.data.ai.HubAttachmentDto
import com.personal10k.app.data.ai.HubConnectionState
import com.personal10k.app.data.ai.HubHealthDto
import com.personal10k.app.data.ai.HubMemorySnapshotDto
import com.personal10k.app.data.ai.HubMessageDto
import com.personal10k.app.data.ai.HubQueuedItemDto
import com.personal10k.app.data.ai.HubStepDto
import com.personal10k.app.data.ai.HubNotificationHelper
import com.personal10k.app.data.ai.HubPeerQueryEvent
import com.personal10k.app.data.ai.ImageEncoder
import com.personal10k.app.data.ai.PersonalMemoSnapshotDto
import com.personal10k.app.data.ai.SessionCarryOver
import com.personal10k.app.data.ai.TimelineSessionBlock
import com.personal10k.app.data.ai.UserMemoryBundle
import com.personal10k.app.data.ai.UserMemoryEngine
import com.personal10k.app.data.ai.WavAudioPlayer
import com.personal10k.app.data.ai.WavVoiceRecorder
import com.personal10k.app.data.local.AccountCacheEntity
import com.personal10k.app.data.local.AiSessionEntity
import com.personal10k.app.data.local.AiSessionFactEntity
import com.personal10k.app.data.local.AiTurnTraceEntity
import com.personal10k.app.data.local.AiWikiPageEntity
import com.personal10k.app.data.local.AppDatabase
import com.personal10k.app.data.local.HubKvCacheEntity
import com.personal10k.app.data.local.HubMessageCacheEntity
import com.personal10k.app.data.local.PendingEntryEntity
import com.personal10k.app.data.local.SyncedTxEntity
import com.personal10k.app.data.local.UserMemorySnapshotEntity
import com.personal10k.app.data.remote.ApiClient
import com.personal10k.app.data.remote.MobileSnapshotDto
import com.personal10k.app.data.remote.UnauthorizedException
import com.personal10k.app.data.security.AiConfig
import com.personal10k.app.data.security.CredentialStore
import com.personal10k.app.data.security.PairedCredentials
import com.personal10k.app.data.security.ThemeMode
import com.personal10k.app.data.update.AppReleaseInfo
import com.personal10k.app.data.update.AppUpdater
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import okhttp3.Call
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDate
import java.util.UUID

data class AiScrollTarget(
    val sessionId: String,
    val messageId: String? = null,
    val nonce: Long = System.nanoTime()
)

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
    private val hubClient = BigJingjingClient()
    private val hubCacheDao = db.hubCacheDao()
    private val aiMemory = AiMemoryStore(db.aiMemoryDao())
    private val voiceRecorder = WavVoiceRecorder()
    private val audioPlayer = WavAudioPlayer()
    private var activeAiJob: Job? = null
    private var hubSseJob: Job? = null
    private var hubSseCall: Call? = null
    private var hubChatJob: Job? = null
    private var hubChatCall: Call? = null
    @Volatile private var hubChatStreamDetached = false
    @Volatile private var hubDirectStreamConfirmedSaved = false
    @Volatile private var hubDirectStreamStartedAtMs = 0L
    @Volatile private var hubTurnConfirmedUserMsgId = 0L
    @Volatile private var activeCloudRunId: String = ""
    private val completedCloudRunIds = java.util.Collections.synchronizedSet(LinkedHashSet<String>())
    private var networkCallback: ConnectivityManager.NetworkCallback? = null

    private fun markCloudRunCompleted(runId: String) {
        if (runId.isBlank()) return
        synchronized(completedCloudRunIds) {
            completedCloudRunIds.add(runId)
            while (completedCloudRunIds.size > 64) {
                val first = completedCloudRunIds.firstOrNull() ?: break
                completedCloudRunIds.remove(first)
            }
        }
    }

    suspend fun resolveHubAttachmentPath(att: HubAttachmentDto): String? {
        val paired = _credentials.value
        return ChatImageStore.ensureHubAttachmentPath(
            context = getApplication(),
            att = att,
            serverUrl = paired?.serverUrl.orEmpty(),
            deviceToken = paired?.deviceToken.orEmpty(),
            hubClient = hubClient
        )
    }

    private data class PendingHubSend(
        val localId: Long,
        val clientReqId: String,
        val text: String,
        val images: List<EncodedImage>,
        val docs: List<AttachedDocument>,
        val userSavedOnServer: Boolean = false
    )
    private val pendingHubSends = java.util.concurrent.ConcurrentHashMap<Long, PendingHubSend>()
    private var isViewingBigJingjing = false
    private var hasRestoredInitialAiSession = false
    private var userStartedNewAiChat = false
    private var activeAiSessionDate: String = LocalDate.now().toString()
    private var activeAiLastMsgAtMs: Long = 0L
    // Frozen per-session prefix (for append-only DeepSeek KV Context Cache stability)
    private var cachedSessionPrefixId: String = ""
    private var cachedSessionMemoryPrompt: String = ""
    private var cachedSessionCarryOver: SessionCarryOver = SessionCarryOver("", emptyList())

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

    private val _activeAiSessionId = MutableStateFlow(UUID.randomUUID().toString())
    val activeAiSessionId: StateFlow<String> = _activeAiSessionId.asStateFlow()

    private val _aiMessages = MutableStateFlow<List<AiChatMessage>>(emptyList())
    val aiMessages: StateFlow<List<AiChatMessage>> = _aiMessages.asStateFlow()

    private val _aiPastTimelineBlocks = MutableStateFlow<List<TimelineSessionBlock>>(emptyList())
    val aiPastTimelineBlocks: StateFlow<List<TimelineSessionBlock>> = _aiPastTimelineBlocks.asStateFlow()

    private val _aiScrollTarget = MutableStateFlow<AiScrollTarget?>(null)
    val aiScrollTarget: StateFlow<AiScrollTarget?> = _aiScrollTarget.asStateFlow()

    private val _aiSearchHits = MutableStateFlow<List<ConversationSearchHit>>(emptyList())
    val aiSearchHits: StateFlow<List<ConversationSearchHit>> = _aiSearchHits.asStateFlow()

    private val _distillingSessionId = MutableStateFlow<String?>(null)
    val distillingSessionId: StateFlow<String?> = _distillingSessionId.asStateFlow()

    private val _isSyncingAiMemory = MutableStateFlow(false)
    val isSyncingAiMemory: StateFlow<Boolean> = _isSyncingAiMemory.asStateFlow()

    val aiSessions: StateFlow<List<AiSessionEntity>> = aiMemory.observeSessions()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val userMemory: StateFlow<UserMemoryBundle> = aiMemory.observeUserMemory()
        .map { state ->
            if (state == null) UserMemoryBundle(0, 0L, UserMemoryEngine.emptySections(), false)
            else UserMemoryBundle(state.version, state.updatedAt, UserMemoryEngine.parseSectionsJson(state.sectionsJson), state.dirty)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UserMemoryBundle(0, 0L, UserMemoryEngine.emptySections(), false))

    val userMemorySnapshots: StateFlow<List<UserMemorySnapshotEntity>> = aiMemory.observeMemorySnapshots()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val aiFacts: StateFlow<List<AiSessionFactEntity>> = aiMemory.observeFacts()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val aiWikiPages: StateFlow<List<AiWikiPageEntity>> = aiMemory.observeWikiPages()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _aiPendingImages = MutableStateFlow<List<EncodedImage>>(emptyList())
    val aiPendingImages: StateFlow<List<EncodedImage>> = _aiPendingImages.asStateFlow()

    private val _aiPendingDocs = MutableStateFlow<List<AttachedDocument>>(emptyList())
    val aiPendingDocs: StateFlow<List<AttachedDocument>> = _aiPendingDocs.asStateFlow()

    private val _isOcringDoc = MutableStateFlow(false)
    val isOcringDoc: StateFlow<Boolean> = _isOcringDoc.asStateFlow()

    private val _isAiSending = MutableStateFlow(false)
    val isAiSending: StateFlow<Boolean> = _isAiSending.asStateFlow()

    private val _isTestingAiConfig = MutableStateFlow(false)
    val isTestingAiConfig: StateFlow<Boolean> = _isTestingAiConfig.asStateFlow()

    private val _aiConfigTestResult = MutableStateFlow<String?>(null)
    val aiConfigTestResult: StateFlow<String?> = _aiConfigTestResult.asStateFlow()

    private val _isTestingAmapConfig = MutableStateFlow(false)
    val isTestingAmapConfig: StateFlow<Boolean> = _isTestingAmapConfig.asStateFlow()

    private val _amapConfigTestResult = MutableStateFlow<String?>(null)
    val amapConfigTestResult: StateFlow<String?> = _amapConfigTestResult.asStateFlow()

    private val _aiBalance = MutableStateFlow<DeepSeekBalanceResult?>(null)
    val aiBalance: StateFlow<DeepSeekBalanceResult?> = _aiBalance.asStateFlow()

    private val _isFetchingAiBalance = MutableStateFlow(false)
    val isFetchingAiBalance: StateFlow<Boolean> = _isFetchingAiBalance.asStateFlow()

    private val _aiBalanceError = MutableStateFlow<String?>(null)
    val aiBalanceError: StateFlow<String?> = _aiBalanceError.asStateFlow()

    private val _aiCelebrateNonce = MutableStateFlow(0)
    val aiCelebrateNonce: StateFlow<Int> = _aiCelebrateNonce.asStateFlow()

    private val _aiUseReasoner = MutableStateFlow(false)
    val aiUseReasoner: StateFlow<Boolean> = _aiUseReasoner.asStateFlow()

    private val _aiWebSearch = MutableStateFlow(true)
    val aiWebSearch: StateFlow<Boolean> = _aiWebSearch.asStateFlow()

    private val _isRecordingVoice = MutableStateFlow(false)
    val isRecordingVoice: StateFlow<Boolean> = _isRecordingVoice.asStateFlow()

    private val _isTranscribingVoice = MutableStateFlow(false)
    val isTranscribingVoice: StateFlow<Boolean> = _isTranscribingVoice.asStateFlow()

    private val _speakingMessageId = MutableStateFlow<String?>(null)
    val speakingMessageId: StateFlow<String?> = _speakingMessageId.asStateFlow()

    private val _loadingTtsMessageId = MutableStateFlow<String?>(null)
    val loadingTtsMessageId: StateFlow<String?> = _loadingTtsMessageId.asStateFlow()

    private val _openAiRequested = MutableStateFlow(false)
    val openAiRequested: StateFlow<Boolean> = _openAiRequested.asStateFlow()

    // Cloud Chief Steward 「大鲸鲸」 state (default persona stays 「鲸鲸」)
    private val _activeChatPersona = MutableStateFlow(creds.getActiveChatPersona())
    val activeChatPersona: StateFlow<String> = _activeChatPersona.asStateFlow()

    private val _hubMessages = MutableStateFlow<List<HubMessageDto>>(emptyList())
    val hubMessages: StateFlow<List<HubMessageDto>> = _hubMessages.asStateFlow()

    private val _hubStreamingText = MutableStateFlow("")
    val hubStreamingText: StateFlow<String> = _hubStreamingText.asStateFlow()

    private val _hubStatusNote = MutableStateFlow<String?>(null)
    val hubStatusNote: StateFlow<String?> = _hubStatusNote.asStateFlow()

    private val _hubLiveSteps = MutableStateFlow<List<HubStepDto>>(emptyList())
    val hubLiveSteps: StateFlow<List<HubStepDto>> = _hubLiveSteps.asStateFlow()

    private val _hubTurnStartMs = MutableStateFlow(0L)
    val hubTurnStartMs: StateFlow<Long> = _hubTurnStartMs.asStateFlow()

    private val _isHubSending = MutableStateFlow(false)
    val isHubSending: StateFlow<Boolean> = _isHubSending.asStateFlow()

    private val _hubConnectionState = MutableStateFlow(HubConnectionState.ONLINE)
    val hubConnectionState: StateFlow<HubConnectionState> = _hubConnectionState.asStateFlow()

    private val _hubConnectionError = MutableStateFlow<String?>(null)
    val hubConnectionError: StateFlow<String?> = _hubConnectionError.asStateFlow()

    private val _hubProactiveMessages = MutableStateFlow<List<HubMessageDto>>(emptyList())
    val hubProactiveMessages: StateFlow<List<HubMessageDto>> = _hubProactiveMessages.asStateFlow()

    private val _isHubLoadingProactive = MutableStateFlow(false)
    val isHubLoadingProactive: StateFlow<Boolean> = _isHubLoadingProactive.asStateFlow()

    private val _hubHasMoreHistory = MutableStateFlow(false)
    val hubHasMoreHistory: StateFlow<Boolean> = _hubHasMoreHistory.asStateFlow()

    private val _isHubLoadingOlder = MutableStateFlow(false)
    val isHubLoadingOlder: StateFlow<Boolean> = _isHubLoadingOlder.asStateFlow()

    private val _hubScrollTargetId = MutableStateFlow<Pair<Long, Long>?>(null)
    val hubScrollTargetId: StateFlow<Pair<Long, Long>?> = _hubScrollTargetId.asStateFlow()

    private val hubCacheHydrated = CompletableDeferred<Unit>()

    private data class FailedAiTurn(
        val userMsgId: String,
        val text: String,
        val images: List<EncodedImage>,
        val docs: List<AttachedDocument>
    )
    private data class FailedHubTurnPayload(
        val text: String,
        val images: List<EncodedImage> = emptyList(),
        val docs: List<AttachedDocument> = emptyList(),
        val fallbackAttachments: List<HubAttachmentDto> = emptyList()
    )
    private val failedAiTurns = java.util.concurrent.ConcurrentHashMap<String, FailedAiTurn>()
    private val failedHubCloudTurns = java.util.concurrent.ConcurrentHashMap<Long, FailedHubTurnPayload>()
    @Volatile private var lastDispatchedHubPayload: FailedHubTurnPayload? = null

    private val _hubQueuedItems = MutableStateFlow<List<HubQueuedItemDto>>(emptyList())
    val hubQueuedItems: StateFlow<List<HubQueuedItemDto>> = _hubQueuedItems.asStateFlow()

    private val _isHubLoading = MutableStateFlow(false)
    val isHubLoading: StateFlow<Boolean> = _isHubLoading.asStateFlow()

    private val _hubHealth = MutableStateFlow<HubHealthDto?>(null)
    val hubHealth: StateFlow<HubHealthDto?> = _hubHealth.asStateFlow()

    private val _hubMemorySnapshot = MutableStateFlow<HubMemorySnapshotDto?>(null)
    val hubMemorySnapshot: StateFlow<HubMemorySnapshotDto?> = _hubMemorySnapshot.asStateFlow()

    private val _hubUnreadCount = MutableStateFlow(0)
    val hubUnreadCount: StateFlow<Int> = _hubUnreadCount.asStateFlow()

    private val _hubRealtimeBgEnabled = MutableStateFlow(creds.isHubRealtimeBgEnabled())
    val hubRealtimeBgEnabled: StateFlow<Boolean> = _hubRealtimeBgEnabled.asStateFlow()

    private val _hubPendingImages = MutableStateFlow<List<EncodedImage>>(emptyList())
    val hubPendingImages: StateFlow<List<EncodedImage>> = _hubPendingImages.asStateFlow()

    private val _hubPendingDocs = MutableStateFlow<List<AttachedDocument>>(emptyList())
    val hubPendingDocs: StateFlow<List<AttachedDocument>> = _hubPendingDocs.asStateFlow()

    private val _isHubOcringDoc = MutableStateFlow(false)
    val isHubOcringDoc: StateFlow<Boolean> = _isHubOcringDoc.asStateFlow()

    private val _isHubReflecting = MutableStateFlow(false)
    val isHubReflecting: StateFlow<Boolean> = _isHubReflecting.asStateFlow()

    private val _isHubRunningSelfTask = MutableStateFlow(false)
    val isHubRunningSelfTask: StateFlow<Boolean> = _isHubRunningSelfTask.asStateFlow()

    private val _personalMemo = MutableStateFlow<PersonalMemoSnapshotDto?>(
        creds.getPersonalMemoCacheJson()?.let { hubClient.parsePersonalMemoJson(it) }
    )
    val personalMemo: StateFlow<PersonalMemoSnapshotDto?> = _personalMemo.asStateFlow()

    private val _isLoadingMemo = MutableStateFlow(false)
    val isLoadingMemo: StateFlow<Boolean> = _isLoadingMemo.asStateFlow()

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
        restoreLatestAiSession()
        hydrateBigJingjingCache()
        registerNetworkMonitor()
        if (_credentials.value != null) {
            syncNow(silent = true)
            syncAiMemoryNow(silent = true)
            startBigJingjingSubsystem()
        }
        maybeCheckUpdatesSilently()
    }

    private suspend fun refreshPastTimeline(includeSessionId: String? = null) {
        val excludeId = _activeAiSessionId.value
        _aiPastTimelineBlocks.value = aiMemory.loadPastTimelineBlocks(
            excludeSessionId = excludeId,
            includeSessionId = includeSessionId
        )
    }

    private fun normalizeRestoredAiMessages(msgs: List<AiChatMessage>): List<AiChatMessage> {
        if (msgs.isEmpty()) return msgs
        val sanitized = msgs.map { m ->
            if (m.isStreaming || m.statusNote != null) m.copy(isStreaming = false, statusNote = null) else m
        }
        return if (!_isAiSending.value && sanitized.last().role == "user") {
            sanitized + AiChatMessage(
                id = UUID.randomUUID().toString(),
                role = "assistant",
                text = "上次回复因熄屏或后台中断未完成，点击可重试",
                isStreaming = false,
                isError = true
            )
        } else {
            sanitized
        }
    }

    private fun restoreLatestAiSession() {
        viewModelScope.launch {
            runCatching {
                val latest = aiMemory.getLatestActiveSession()
                if (latest != null && _aiMessages.value.isEmpty() && !userStartedNewAiChat) {
                    val msgs = normalizeRestoredAiMessages(aiMemory.loadSessionMessages(latest.id))
                    if (msgs.isNotEmpty()) {
                        _activeAiSessionId.value = latest.id
                        _aiMessages.value = msgs
                        activeAiSessionDate = latest.sessionDate
                        activeAiLastMsgAtMs = latest.updatedAt
                        hasRestoredInitialAiSession = true
                    }
                }
                refreshPastTimeline()
            }
        }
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
                statusNote = if (manual) "正在检查新版本..." else null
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
                statusNote = "正在下载安装包..."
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
                    statusNote = "安装包安全校验通过，正在调起安装"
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
                startBigJingjingSubsystem()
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
                startBigJingjingSubsystem()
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
                syncAiMemoryNow(silent = true)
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
            runCatching { hubSseCall?.cancel() }
            hubSseJob?.cancel()
            HubNotificationHelper.stopKeepAliveService(getApplication())
            repo.unbindDevice()
            _credentials.value = null
            _authExpired.value = false
            _lastSyncTime.value = null
            _hubMessages.value = emptyList()
            _hubProactiveMessages.value = emptyList()
            _hubMemorySnapshot.value = null
            _hubQueuedItems.value = emptyList()
            _hubConnectionError.value = null
            _hubUnreadCount.value = 0
            pendingHubSends.clear()
            failedHubCloudTurns.clear()
            withContext(Dispatchers.IO) {
                runCatching { hubCacheDao.clearMessages() }
                runCatching { hubCacheDao.clearKv() }
            }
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
        val oldAmapKey = _aiConfig.value.amapApiKey.trim()
        val newAmapKey = cfg.amapApiKey.trim()
        creds.saveAiConfig(cfg)
        _aiConfig.value = creds.getAiConfig()
        if (oldAmapKey != newAmapKey) {
            com.personal10k.app.data.ai.AmapMcpClient.invalidateCache(oldAmapKey)
            if (newAmapKey.isNotEmpty()) {
                com.personal10k.app.data.ai.AmapMcpClient.invalidateCache(newAmapKey)
            }
        }
        _banner.value = UiBanner("已保存鲸鲸配置")
        if (cfg.isConfigured) {
            fetchAiBalance(cfg)
        } else {
            _aiBalance.value = null
            _aiBalanceError.value = null
        }
    }

    fun clearAiConfigTestResult() {
        _aiConfigTestResult.value = null
        _amapConfigTestResult.value = null
    }

    fun testAmapConfig(apiKey: String) {
        if (_isTestingAmapConfig.value) return
        val cleanKey = apiKey.trim()
        if (cleanKey.isBlank()) {
            _amapConfigTestResult.value = "请先填写高德地图 Web 服务 Key"
            return
        }
        viewModelScope.launch {
            _isTestingAmapConfig.value = true
            _amapConfigTestResult.value = null
            try {
                val res = com.personal10k.app.data.ai.AmapMcpClient.testConnection(cleanKey)
                val preview = res.sampleTools.take(4).joinToString("、")
                _amapConfigTestResult.value = if (preview.isNotBlank()) {
                    "连接成功，可用工具 ${res.toolCount} 个（$preview 等）"
                } else {
                    "连接成功，可用工具 ${res.toolCount} 个"
                }
            } catch (e: Exception) {
                _amapConfigTestResult.value = e.message ?: "高德连接失败"
            } finally {
                _isTestingAmapConfig.value = false
            }
        }
    }

    fun fetchAiBalance(cfg: AiConfig = _aiConfig.value) {
        if (_isFetchingAiBalance.value) return
        if (cfg.apiKey.isBlank()) {
            _aiBalance.value = null
            _aiBalanceError.value = null
            return
        }
        viewModelScope.launch {
            _isFetchingAiBalance.value = true
            _aiBalanceError.value = null
            try {
                _aiBalance.value = aiClient.fetchBalance(cfg)
            } catch (e: Exception) {
                _aiBalanceError.value = e.message ?: "余额查询失败"
            } finally {
                _isFetchingAiBalance.value = false
            }
        }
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

    fun toggleAiWebSearch() {
        _aiWebSearch.value = !_aiWebSearch.value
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

    fun attachAiDocument(uri: Uri) {
        val cfg = _aiConfig.value
        if (!cfg.isConfigured) {
            _banner.value = UiBanner("请先配置 DeepSeek API Key", isError = true)
            return
        }
        if (_isOcringDoc.value) return
        viewModelScope.launch {
            _isOcringDoc.value = true
            try {
                val (fileName, mime, bytes) = withContext(Dispatchers.IO) {
                    val app = getApplication<Application>()
                    val resolver = app.contentResolver
                    val detectedMime = resolver.getType(uri) ?: "application/pdf"
                    var detectedName = "document.pdf"
                    resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                        if (c.moveToFirst()) {
                            val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                            if (idx >= 0) detectedName = c.getString(idx) ?: detectedName
                        }
                    }
                    val rawBytes = resolver.openInputStream(uri)?.use { it.readBytes() }
                        ?: throw IllegalStateException("无法读取所选文档")
                    Triple(detectedName, detectedMime, rawBytes)
                }
                if (bytes.size > 15 * 1024 * 1024) {
                    throw IllegalStateException("文档过大（超过 15 MB）")
                }
                val doc = aiClient.ocrDocument(cfg, fileName, mime, bytes)
                _aiPendingDocs.value = (_aiPendingDocs.value + doc).takeLast(3)
                _banner.value = UiBanner("已识别 ${doc.fileName}（${doc.pageCount} 页）")
            } catch (e: Exception) {
                _banner.value = UiBanner("文档识别失败：${e.message}", isError = true)
            } finally {
                _isOcringDoc.value = false
            }
        }
    }

    fun removeAiPendingDoc(id: String) {
        _aiPendingDocs.value = _aiPendingDocs.value.filterNot { it.id == id }
    }

    fun startVoiceRecording() {
        val cfg = _aiConfig.value
        if (!cfg.isConfigured) {
            _banner.value = UiBanner("请先配置 DeepSeek API Key", isError = true)
            return
        }
        if (_isRecordingVoice.value || _isTranscribingVoice.value || _isAiSending.value || _isHubSending.value) return
        audioPlayer.stop()
        _speakingMessageId.value = null
        runCatching {
            voiceRecorder.start()
            _isRecordingVoice.value = true
        }.onFailure { err ->
            _isRecordingVoice.value = false
            _banner.value = UiBanner(err.message ?: "启动录音失败", isError = true)
        }
    }

    fun cancelVoiceRecording() {
        voiceRecorder.cancel()
        _isRecordingVoice.value = false
    }

    fun stopVoiceRecordingAndSend() {
        stopVoiceRecordingInternal(toBigJingjing = false)
    }

    fun stopVoiceRecordingAndSendToBig() {
        stopVoiceRecordingInternal(toBigJingjing = true)
    }

    private fun stopVoiceRecordingInternal(toBigJingjing: Boolean) {
        if (!_isRecordingVoice.value) return
        _isRecordingVoice.value = false
        viewModelScope.launch {
            val wavPair = withContext(Dispatchers.IO) { voiceRecorder.stopAndBuildWav() }
            if (wavPair == null) {
                _banner.value = UiBanner("说话时间太短，请重试")
                return@launch
            }
            val (wavBytes, _) = wavPair
            _isTranscribingVoice.value = true
            try {
                val transcript = aiClient.transcribeWav(_aiConfig.value, wavBytes)
                _isTranscribingVoice.value = false
                if (toBigJingjing) sendBigJingjingMessage(transcript) else sendAiMessage(transcript)
            } catch (e: Exception) {
                _isTranscribingVoice.value = false
                _banner.value = UiBanner("语音识别失败：${e.message}", isError = true)
            }
        }
    }

    fun toggleSpeakMessage(msgId: String, text: String) {
        if (_speakingMessageId.value == msgId) {
            audioPlayer.stop()
            _speakingMessageId.value = null
            return
        }
        val cfg = _aiConfig.value
        if (!cfg.isConfigured) {
            _banner.value = UiBanner("请先配置 DeepSeek API Key", isError = true)
            return
        }
        audioPlayer.stop()
        _speakingMessageId.value = null
        viewModelScope.launch {
            _loadingTtsMessageId.value = msgId
            try {
                val wavBytes = aiClient.synthesizeSpeech(cfg, text)
                _loadingTtsMessageId.value = null
                _speakingMessageId.value = msgId
                audioPlayer.playWav(
                    context = getApplication(),
                    wavBytes = wavBytes,
                    onComplete = {
                        if (_speakingMessageId.value == msgId) _speakingMessageId.value = null
                    },
                    onError = { err ->
                        if (_speakingMessageId.value == msgId) _speakingMessageId.value = null
                        _banner.value = UiBanner(err, isError = true)
                    }
                )
            } catch (e: Exception) {
                _loadingTtsMessageId.value = null
                _banner.value = UiBanner("语音朗读失败：${e.message}", isError = true)
            }
        }
    }

    fun startNewAiChat() {
        if (_isAiSending.value) return
        audioPlayer.stop()
        _speakingMessageId.value = null
        userStartedNewAiChat = true
        hasRestoredInitialAiSession = true

        val prevId = _activeAiSessionId.value
        val prevMsgs = _aiMessages.value.filterNot { it.isStreaming }
        val userTurns = prevMsgs.count { it.role == "user" }

        if (prevMsgs.isNotEmpty()) {
            val existingMeta = aiSessions.value.firstOrNull { it.id == prevId }
            val fallbackTitle = prevMsgs.firstOrNull { it.role == "user" }?.text
                ?.replace(Regex("\\s+"), " ")?.trim()?.take(24)?.ifBlank { "历史对话" } ?: "历史对话"
            val blockSession = existingMeta ?: AiSessionEntity(
                id = prevId,
                title = fallbackTitle,
                summary = "",
                sessionDate = activeAiSessionDate,
                turnCount = userTurns,
                createdAt = activeAiLastMsgAtMs.takeIf { it > 0L } ?: System.currentTimeMillis(),
                updatedAt = System.currentTimeMillis()
            )
            // Keep outgoing session seamlessly visible above in the continuous stream
            val alreadyInPast = _aiPastTimelineBlocks.value.any { it.session.id == prevId }
            if (!alreadyInPast) {
                _aiPastTimelineBlocks.value = _aiPastTimelineBlocks.value + TimelineSessionBlock(blockSession, prevMsgs)
            }
            viewModelScope.launch {
                aiMemory.saveActiveSession(prevId, prevMsgs)
                if (userTurns >= 2 && _aiConfig.value.isConfigured) {
                    val cleanCount = prevMsgs.count { !it.isStreaming && !it.isError }
                    if (cleanCount > creds.getSessionDistilledCount(prevId)) {
                        distillSessionInternal(prevId, manual = false)
                    }
                }
                refreshPastTimeline()
            }
        }

        _activeAiSessionId.value = UUID.randomUUID().toString()
        _aiMessages.value = emptyList()
        cachedSessionPrefixId = ""
        activeAiSessionDate = LocalDate.now().toString()
        activeAiLastMsgAtMs = 0L
        _aiPendingImages.value = emptyList()
        _aiPendingDocs.value = emptyList()
        _banner.value = UiBanner("已开启新话题，历史记录可向上滚动查看")
    }

    fun onLeaveAiChat() {
        if (_isAiSending.value || !_aiConfig.value.isConfigured) return
        val sid = _activeAiSessionId.value
        val cleanMsgs = _aiMessages.value.filter { !it.isStreaming && !it.isError }
        val lastWatermark = creds.getSessionDistilledCount(sid)
        if (cleanMsgs.size <= lastWatermark) return
        val newUserTurns = cleanMsgs.drop(lastWatermark).count { it.role == "user" }
        // Only run incremental background distill on leave when >= 3 NEW user turns accumulated
        if (newUserTurns < 3) return
        viewModelScope.launch {
            distillSessionInternal(sid, manual = false)
        }
    }

    fun jumpToAiTarget(sessionId: String, messageId: String? = null) {
        viewModelScope.launch {
            val inCurrent = sessionId == _activeAiSessionId.value
            val inPast = _aiPastTimelineBlocks.value.any { it.session.id == sessionId }
            if (!inCurrent && !inPast) {
                refreshPastTimeline(includeSessionId = sessionId)
            }
            _aiScrollTarget.value = AiScrollTarget(
                sessionId = sessionId,
                messageId = messageId,
                nonce = System.nanoTime()
            )
        }
    }

    fun clearAiScrollTarget() {
        _aiScrollTarget.value = null
    }

    fun openAiSession(sessionId: String) {
        jumpToAiTarget(sessionId = sessionId, messageId = null)
    }

    fun deleteAiSession(sessionId: String) {
        viewModelScope.launch {
            aiMemory.softDeleteSession(sessionId)
            if (_activeAiSessionId.value == sessionId) {
                userStartedNewAiChat = true
                hasRestoredInitialAiSession = true
                _activeAiSessionId.value = UUID.randomUUID().toString()
                _aiMessages.value = emptyList()
                activeAiLastMsgAtMs = 0L
            }
            refreshPastTimeline()
            _aiSearchHits.value = _aiSearchHits.value.filterNot { it.sessionId == sessionId }
            _banner.value = UiBanner("已删除该条对话记录")
            syncAiMemoryNow(silent = true)
        }
    }

    fun searchAiHistory(query: String) {
        viewModelScope.launch {
            _aiSearchHits.value = aiMemory.searchMessagesForJump(query = query, limit = 40)
        }
    }

    fun distillAiSession(sessionId: String) {
        if (_distillingSessionId.value != null) return
        if (!_aiConfig.value.isConfigured) {
            _banner.value = UiBanner("请先配置 DeepSeek API Key", isError = true)
            return
        }
        viewModelScope.launch {
            distillSessionInternal(sessionId, manual = true)
        }
    }

    private suspend fun distillSessionInternal(sessionId: String, manual: Boolean) {
        if (_distillingSessionId.value != null) return
        val cfg = _aiConfig.value
        if (!cfg.isConfigured) return
        val allMsgs = if (sessionId == _activeAiSessionId.value && _aiMessages.value.isNotEmpty()) {
            _aiMessages.value
        } else {
            aiMemory.loadSessionMessages(sessionId)
        }
        val cleanMsgs = allMsgs.filter { !it.isStreaming && !it.isError }
        if (cleanMsgs.none { it.role == "user" }) {
            if (manual) _banner.value = UiBanner("当前对话暂无可提取内容")
            return
        }

        val lastWatermark = creds.getSessionDistilledCount(sessionId)
        if (!manual && cleanMsgs.size <= lastWatermark) {
            return
        }
        val incrementalMode = !manual && lastWatermark > 0 && lastWatermark < cleanMsgs.size
        val targetSlice = if (incrementalMode) {
            // Include 1 prior message as context anchor + ONLY newly added messages since last watermark
            val startIdx = (lastWatermark - 1).coerceAtLeast(0)
            cleanMsgs.subList(startIdx, cleanMsgs.size)
        } else {
            cleanMsgs
        }
        if (!manual && targetSlice.none { it.role == "user" }) {
            creds.setSessionDistilledCount(sessionId, cleanMsgs.size)
            return
        }

        _distillingSessionId.value = sessionId
        try {
            val existingMeta = aiMemory.getSession(sessionId)
            val curMem = aiMemory.getUserMemoryBundle()
            val wikiCatalog = aiMemory.listWikiPages().take(30).joinToString("\n") {
                "${it.pageKey} | ${it.title} | ${it.summary}"
            }
            val recentFacts = aiMemory.listFacts(25).map { it.text }
            val result = aiClient.distillSessionAndMemory(
                config = cfg,
                sessionMessages = targetSlice,
                currentMemory = curMem.sections,
                existingWikiCatalog = wikiCatalog,
                existingHeadline = existingMeta?.title.orEmpty(),
                existingSummary = existingMeta?.summary.orEmpty(),
                existingRecentFacts = recentFacts,
                incrementalMode = incrementalMode
            )
            val now = System.currentTimeMillis()
            aiMemory.saveActiveSession(
                sessionId = sessionId,
                messages = allMsgs,
                overrideTitle = result.headline.takeIf { it.isNotBlank() },
                overrideSummary = result.summary.takeIf { it.isNotBlank() },
                distilledAt = now
            )

            // Deterministic Linger `quotedIn` guard:
            // - User fact sections strictly verify against human user's own utterances
            // - persona & experiences verify against full bilateral dialogue
            val userSpokenOnly = targetSlice.filter { it.role == "user" }.joinToString("\n\n") { it.text }
            val fullTranscript = targetSlice.joinToString("\n\n") { it.text }
            val applied = if (result.memoryEdits.isNotEmpty()) {
                val res = UserMemoryEngine.applyEdits(
                    current = curMem.sections,
                    edits = result.memoryEdits,
                    userSpokenContent = userSpokenOnly,
                    fullTranscript = fullTranscript,
                    requireQuote = true
                )
                if (res.appliedCount > 0) {
                    aiMemory.commitUserMemory(
                        sections = res.sections,
                        reason = "对话提取：${result.headline.ifBlank { "财务对话" }}"
                    )
                }
                res.appliedCount
            } else 0

            var savedFacts = 0
            for (f in result.facts) {
                val inserted = aiMemory.addFact(
                    factKind = f.kind,
                    text = f.text,
                    entities = f.entities,
                    sourceId = sessionId
                )
                if (inserted != null) savedFacts++
            }

            var savedWikis = 0
            for (w in result.wikiPatches) {
                aiMemory.upsertWikiPage(
                    pageKey = w.key,
                    type = w.type,
                    title = w.title,
                    summary = w.summary,
                    body = w.body,
                    appendMode = w.append
                )
                savedWikis++
            }

            creds.setSessionDistilledCount(sessionId, cleanMsgs.size)
            syncAiMemoryNow(silent = true)
            if (manual) {
                val parts = mutableListOf<String>()
                if (applied > 0) parts.add("核心记忆 +$applied")
                if (savedFacts > 0) parts.add("经历教训 +$savedFacts")
                if (savedWikis > 0) parts.add("Wiki +$savedWikis")
                val msg = if (parts.isNotEmpty()) "已沉淀：${parts.joinToString("，")}" else "已更新标题与摘要（无重复新增）"
                _banner.value = UiBanner(msg)
            }
        } catch (e: Exception) {
            if (manual) {
                _banner.value = UiBanner("提取记忆失败：${e.message}", isError = true)
            }
        } finally {
            _distillingSessionId.value = null
        }
    }

    fun addManualMemory(sectionKey: String, text: String) {
        viewModelScope.launch {
            val cur = aiMemory.getUserMemoryBundle()
            UserMemoryEngine.addManualEntry(cur.sections, sectionKey, text)
                .onSuccess { updated ->
                    aiMemory.commitUserMemory(updated, reason = "手动新增记忆")
                    _banner.value = UiBanner("已保存到财务记忆")
                    syncAiMemoryNow(silent = true)
                }
                .onFailure { err ->
                    _banner.value = UiBanner(err.message ?: "添加记忆失败", isError = true)
                }
        }
    }

    fun removeManualMemory(sectionKey: String, entryText: String) {
        viewModelScope.launch {
            val cur = aiMemory.getUserMemoryBundle()
            val updated = UserMemoryEngine.removeManualEntry(cur.sections, sectionKey, entryText)
            aiMemory.commitUserMemory(updated, reason = "手动删除记忆")
            _banner.value = UiBanner("已移除该条记忆")
            syncAiMemoryNow(silent = true)
        }
    }

    fun rollbackUserMemory(version: Int) {
        viewModelScope.launch {
            val rolled = aiMemory.rollbackUserMemory(version)
            if (rolled != null) {
                _banner.value = UiBanner("已恢复到第 $version 版记忆")
                syncAiMemoryNow(silent = true)
            } else {
                _banner.value = UiBanner("未找到对应的历史版本", isError = true)
            }
        }
    }

    fun addManualFact(kind: String, text: String) {
        viewModelScope.launch {
            val added = aiMemory.addFact(factKind = kind, text = text)
            if (added != null) {
                _banner.value = UiBanner("已记录到鲸鲸经历库")
                syncAiMemoryNow(silent = true)
            } else {
                _banner.value = UiBanner("内容为空或已存在相同记录", isError = true)
            }
        }
    }

    fun deleteFact(id: String) {
        viewModelScope.launch {
            aiMemory.softDeleteFact(id)
            _banner.value = UiBanner("已移除该条经历记录")
            syncAiMemoryNow(silent = true)
        }
    }

    fun saveWikiPage(pageKey: String, type: String, title: String, summary: String, body: String) {
        viewModelScope.launch {
            if (title.isBlank() && body.isBlank()) {
                _banner.value = UiBanner("标题与正文不能同时为空", isError = true)
                return@launch
            }
            val key = pageKey.trim().ifBlank {
                val prefix = when (type) {
                    "project" -> "projects"
                    "lesson" -> "lessons"
                    "persona" -> "persona"
                    else -> "topics"
                }
                "$prefix/note-${System.currentTimeMillis() % 100000}"
            }
            aiMemory.upsertWikiPage(
                pageKey = key,
                type = type,
                title = title,
                summary = summary,
                body = body,
                appendMode = false
            )
            _banner.value = UiBanner("Wiki 已保存")
            syncAiMemoryNow(silent = true)
        }
    }

    fun deleteWikiPage(pageKey: String) {
        viewModelScope.launch {
            aiMemory.softDeleteWikiPage(pageKey)
            _banner.value = UiBanner("已删除该 Wiki 页面")
            syncAiMemoryNow(silent = true)
        }
    }

    suspend fun buildAiMemoryExportText(): String = aiMemory.exportForLingerText()

    fun syncAiMemoryNow(silent: Boolean = true) {
        val cred = _credentials.value ?: return
        if (_isSyncingAiMemory.value) return
        viewModelScope.launch {
            _isSyncingAiMemory.value = true
            try {
                val since = creds.getAiMemorySyncSince()
                val reqJson = aiMemory.buildSyncRequestJson(since)
                val respJson = api.syncAiMemory(cred.serverUrl, cred.deviceToken, reqJson)
                val serverTime = aiMemory.applySyncResponseJson(respJson)
                creds.setAiMemorySyncSince(serverTime)
                // Only auto-restore latest session on cold launch / fresh install, NEVER after user taps New Chat!
                if (_aiMessages.value.isEmpty() && !hasRestoredInitialAiSession && !userStartedNewAiChat) {
                    val latest = aiMemory.getLatestActiveSession()
                    if (latest != null) {
                        val msgs = normalizeRestoredAiMessages(aiMemory.loadSessionMessages(latest.id))
                        if (msgs.isNotEmpty()) {
                            _activeAiSessionId.value = latest.id
                            _aiMessages.value = msgs
                            activeAiSessionDate = latest.sessionDate
                            activeAiLastMsgAtMs = latest.updatedAt
                            hasRestoredInitialAiSession = true
                        }
                    }
                }
                refreshPastTimeline()
                if (!silent) {
                    _banner.value = UiBanner("对话与记忆已同步到服务器")
                }
            } catch (e: Exception) {
                if (!silent) {
                    _banner.value = UiBanner("记忆同步失败：${e.message}", isError = true)
                }
            } finally {
                _isSyncingAiMemory.value = false
            }
        }
    }

    private fun persistActiveSessionAndSync() {
        val sid = _activeAiSessionId.value
        val snapshotMsgs = _aiMessages.value
        viewModelScope.launch {
            aiMemory.saveActiveSession(sid, snapshotMsgs)
            syncAiMemoryNow(silent = true)
        }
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
        val docs = _aiPendingDocs.value
        if (text.isEmpty() && images.isEmpty() && docs.isEmpty()) return

        val nowMs = System.currentTimeMillis()
        val todayStr = LocalDate.now().toString()
        val prevMsgs = _aiMessages.value.filterNot { it.isStreaming }
        val prevUserTurns = prevMsgs.count { it.role == "user" }
        val prevTotalChars = prevMsgs.sumOf { it.text.length }
        // Proactive periodic session rollover: cross-day, >= 3h idle, >= 12 user turns, or >= 14k chars
        val shouldRollover = prevMsgs.isNotEmpty() && (
            todayStr != activeAiSessionDate ||
                (activeAiLastMsgAtMs > 0L && nowMs - activeAiLastMsgAtMs >= 3L * 3600L * 1000L) ||
                prevUserTurns >= 12 ||
                prevTotalChars >= 14_000
            )

        var rolledOverTail: List<AiChatMessage>? = null
        if (shouldRollover) {
            val oldSid = _activeAiSessionId.value
            val oldUserTurns = prevUserTurns
            val existingMeta = aiSessions.value.firstOrNull { it.id == oldSid }
            val fallbackTitle = prevMsgs.firstOrNull { it.role == "user" }?.text
                ?.replace(Regex("\\s+"), " ")?.trim()?.take(24)?.ifBlank { "历史对话" } ?: "历史对话"
            val blockSession = existingMeta ?: AiSessionEntity(
                id = oldSid,
                title = fallbackTitle,
                summary = "",
                sessionDate = activeAiSessionDate,
                turnCount = oldUserTurns,
                createdAt = activeAiLastMsgAtMs.takeIf { it > 0L } ?: nowMs,
                updatedAt = activeAiLastMsgAtMs.takeIf { it > 0L } ?: nowMs
            )
            if (_aiPastTimelineBlocks.value.none { it.session.id == oldSid }) {
                _aiPastTimelineBlocks.value = _aiPastTimelineBlocks.value + TimelineSessionBlock(blockSession, prevMsgs)
            }
            rolledOverTail = prevMsgs.filter { !it.isError && it.text.isNotBlank() }.takeLast(6)
            viewModelScope.launch {
                aiMemory.saveActiveSession(oldSid, prevMsgs)
                val cleanCount = prevMsgs.count { !it.isError }
                if (oldUserTurns >= 1 && cfg.isConfigured && cleanCount > creds.getSessionDistilledCount(oldSid)) {
                    distillSessionInternal(oldSid, manual = false)
                }
            }
            _activeAiSessionId.value = UUID.randomUUID().toString()
            _aiMessages.value = emptyList()
            cachedSessionPrefixId = ""
        }

        val currentSid = _activeAiSessionId.value
        activeAiSessionDate = todayStr
        activeAiLastMsgAtMs = nowMs
        userStartedNewAiChat = false
        hasRestoredInitialAiSession = true
        val historySnapshot = _aiMessages.value
        val displayUserText = text.ifEmpty {
            when {
                images.isNotEmpty() -> "请识别截图中的账单并整理记账草稿"
                else -> "请解析附带文档中的账单或关键数据"
            }
        }
        val userMsgId = UUID.randomUUID().toString()
        val userMsg = AiChatMessage(
            id = userMsgId,
            role = "user",
            text = displayUserText,
            imagePreviews = images,
            imageCount = images.size,
            documentNames = docs.map { it.fileName }
        )
        val assistantMsgId = UUID.randomUUID().toString()
        val placeholderAssistant = AiChatMessage(
            id = assistantMsgId,
            role = "assistant",
            text = "",
            statusNote = "正在思考...",
            isStreaming = true
        )
        _aiMessages.value = historySnapshot + userMsg + placeholderAssistant
        _aiPendingImages.value = emptyList()
        _aiPendingDocs.value = emptyList()

        activeAiJob?.cancel()
        activeAiJob = viewModelScope.launch {
            _isAiSending.value = true
            try {
                // Immediately persist user images locally and save user turn so history never loses images or messages
                val savedLocalPaths = if (images.isNotEmpty()) {
                    ChatImageStore.saveLittleMessageImages(getApplication(), userMsgId, images)
                } else emptyList()
                val persistedUserMsg = if (savedLocalPaths.isNotEmpty()) {
                    userMsg.copy(imagePaths = savedLocalPaths, imageCount = savedLocalPaths.size)
                } else userMsg
                if (savedLocalPaths.isNotEmpty()) {
                    _aiMessages.update { list ->
                        list.map { m -> if (m.id == userMsgId) persistedUserMsg else m }
                    }
                }
                runCatching {
                    aiMemory.saveActiveSession(currentSid, historySnapshot + persistedUserMsg)
                }
                // Freeze session prefix (core memory + previous session carry-over) once per session for append-only KV Cache hits
                if (cachedSessionPrefixId != currentSid) {
                    cachedSessionMemoryPrompt = UserMemoryEngine.renderCompactPromptBlock(aiMemory.getUserMemoryBundle().sections)
                    val dbCarry = aiMemory.loadSessionCarryOver(excludeSessionId = currentSid, maxSummaries = 3, maxTailMessages = 6)
                    cachedSessionCarryOver = if (!rolledOverTail.isNullOrEmpty()) {
                        dbCarry.copy(recentTailMessages = rolledOverTail)
                    } else {
                        dbCarry
                    }
                    cachedSessionPrefixId = currentSid
                }
                val autoRecall = aiMemory.buildAutoRecallBlock(displayUserText, currentSid)
                val res = aiClient.chatStreaming(
                    config = cfg,
                    useThinking = _aiUseReasoner.value,
                    enableWebSearch = _aiWebSearch.value,
                    history = historySnapshot,
                    userText = text,
                    attachedImages = images,
                    attachedDocs = docs,
                    snapshot = snapshot.value,
                    accounts = cachedAccounts.value,
                    syncedTxs = syncedTxs.value,
                    unsynced = unsyncedEntries.value,
                    userMemoryPrompt = cachedSessionMemoryPrompt,
                    carryOverSummaryBlock = cachedSessionCarryOver.summaryBlock,
                    carryOverMessages = cachedSessionCarryOver.recentTailMessages,
                    autoRecallPrompt = autoRecall,
                    memoryStore = aiMemory,
                    currentSessionId = currentSid,
                    onMemoryMutated = { syncAiMemoryNow(silent = true) },
                    onAskBigJingjing = _credentials.value?.let { paired ->
                        { topic, question, ctx ->
                            hubClient.askBigJingjing(
                                serverUrl = paired.serverUrl,
                                deviceToken = paired.deviceToken,
                                topic = topic,
                                question = question,
                                context = ctx
                            )
                        }
                    },
                    onReportToBigJingjing = _credentials.value?.let { paired ->
                        { topic, summary, decisions, openItems ->
                            hubClient.reportContextFromLittle(
                                serverUrl = paired.serverUrl,
                                deviceToken = paired.deviceToken,
                                topic = topic,
                                summary = summary,
                                decisions = decisions,
                                openItems = openItems
                            )
                        }
                    },
                    onReadPersonalMemo = _credentials.value?.let { paired ->
                        { query, scope ->
                            readPersonalMemoForTool(paired, query, scope)
                        }
                    },
                    onSyncLedger = _credentials.value?.let {
                        {
                            val outcome = repo.syncNow(creds.getSelectedPeriodKey())
                            _lastSyncTime.value = creds.getLastSyncTime()
                            org.json.JSONObject().apply {
                                put("ok", true)
                                put("syncedCount", outcome.syncedCount)
                                put("duplicateCount", outcome.duplicateCount)
                                put("rejectedCount", outcome.rejectedCount)
                                put("serverTime", outcome.serverTime)
                                snapshot.value?.kpis?.let { k ->
                                    put("totalAssets", k.totalAssets)
                                    put("totalLiab", k.totalLiab)
                                    put("totalEquity", k.totalEquity)
                                    put("cashTotal", k.cashTotal)
                                    put("cashAndShortTermInv", k.quasiLiquidCash)
                                    put("liquidNetFinancial", k.liquidNetFinancial)
                                    put("liquidDebtRatio", k.liquidDebtRatio)
                                    put("cashRatio", k.quickCashRatio ?: org.json.JSONObject.NULL)
                                }
                            }.toString()
                        }
                    },
                    onReadPeriodSnapshot = _credentials.value?.let { paired ->
                        { periodKey ->
                            val snap = api.fetchSnapshot(paired.serverUrl, paired.deviceToken, period = periodKey)
                            val k = snap.kpis
                            val d = snap.diagram
                            org.json.JSONObject().apply {
                                put("ok", true)
                                put("periodKey", snap.activePeriodKey)
                                put("periodLabel", snap.activePeriodLabel)
                                put("asOfDate", snap.asOfDate)
                                put("totalAssets", k.totalAssets)
                                put("totalLiab", k.totalLiab)
                                put("totalEquity", k.totalEquity)
                                put("cashTotal", k.cashTotal)
                                put("cashAndShortTermInv", k.quasiLiquidCash)
                                put("liquidNetFinancial", k.liquidNetFinancial)
                                put("liquidDebtRatio", k.liquidDebtRatio)
                                put("cashRatio", k.quickCashRatio ?: org.json.JSONObject.NULL)
                                put("periodIncome", k.ytdIncome)
                                put("periodExpense", k.ytdExpense)
                                put("periodNetIncome", k.ytdNetIncome)
                                put("periodOci", k.ytdOci)
                                put("periodFcf", k.ytdFcf)
                                put("cfo", d.cfo)
                                put("cfi", d.cfi)
                                put("cff", d.cff)
                            }.toString()
                        }
                    },
                    onProgress = { reasoning, content, statusNote ->
                        _aiMessages.value = _aiMessages.value.map { m ->
                            if (m.id != assistantMsgId) m
                            else m.copy(
                                text = content,
                                reasoning = reasoning.takeIf { it.isNotBlank() },
                                statusNote = statusNote
                            )
                        }
                    }
                )
                _aiMessages.value = _aiMessages.value.map { m ->
                    if (m.id != assistantMsgId) m
                    else m.copy(
                        text = res.replyText,
                        reasoning = res.reasoningText,
                        statusNote = null,
                        modelUsed = res.modelUsed,
                        drafts = res.drafts,
                        citations = res.citations,
                        isStreaming = false
                    )
                }
                val traceNow = System.currentTimeMillis()
                val initialRenderStatus = if (res.drafts.isEmpty()) "no_drafts" else "pending_render"
                val initialRenderNote = if (res.drafts.isEmpty()) {
                    if (res.trace.proposedCount > 0) "提交了 ${res.trace.proposedCount} 笔草稿但全部被校验过滤，无卡片渲染"
                    else "本轮未提交记账草稿"
                } else {
                    "已生成 ${res.drafts.size} 笔草稿，等待客户端 UI 组合渲染回执"
                }
                aiMemory.saveTurnTrace(
                    AiTurnTraceEntity(
                        id = assistantMsgId,
                        sessionId = currentSid,
                        assistantMsgId = assistantMsgId,
                        userPromptPreview = text.replace(Regex("\\s+"), " ").trim().take(160),
                        modelUsed = res.trace.modelUsed,
                        rounds = res.trace.rounds,
                        toolCallsJson = res.trace.toolCallsToJson(),
                        proposedCount = res.trace.proposedCount,
                        acceptedCount = res.trace.acceptedCount,
                        rejectedDraftsJson = res.trace.rejectedToJson(),
                        renderedDraftCount = if (res.drafts.isEmpty()) 0 else -1,
                        renderStatus = initialRenderStatus,
                        renderNote = initialRenderNote,
                        errorMessage = "",
                        durationMs = res.trace.durationMs,
                        createdAt = traceNow,
                        updatedAt = traceNow,
                        dirty = true
                    )
                )
                if (res.drafts.isEmpty()) {
                    _aiCelebrateNonce.value += 1
                }
            } catch (_: CancellationException) {
                _aiMessages.value = _aiMessages.value.map { m ->
                    if (m.id != assistantMsgId) m
                    else m.copy(
                        text = m.text.ifBlank { "已停止生成" },
                        statusNote = null,
                        isStreaming = false
                    )
                }
            } catch (e: Exception) {
                val errText = e.message ?: "请求 DeepSeek 失败，请检查网络或 API Key"
                failedAiTurns[assistantMsgId] = FailedAiTurn(
                    userMsgId = userMsg.id,
                    text = text,
                    images = images,
                    docs = docs
                )
                _aiMessages.value = _aiMessages.value.map { m ->
                    if (m.id != assistantMsgId) m
                    else {
                        val partial = m.text.trim()
                        val combined = if (partial.isNotBlank()) "$partial\n\n[中断原因] $errText" else errText
                        m.copy(
                            text = combined,
                            statusNote = null,
                            isStreaming = false,
                            isError = true
                        )
                    }
                }
                val errNow = System.currentTimeMillis()
                runCatching {
                    aiMemory.saveTurnTrace(
                        AiTurnTraceEntity(
                            id = assistantMsgId,
                            sessionId = currentSid,
                            assistantMsgId = assistantMsgId,
                            userPromptPreview = text.replace(Regex("\\s+"), " ").trim().take(160),
                            modelUsed = cfg.chatModel,
                            rounds = 1,
                            toolCallsJson = "[]",
                            proposedCount = 0,
                            acceptedCount = 0,
                            rejectedDraftsJson = "[]",
                            renderedDraftCount = 0,
                            renderStatus = "error",
                            renderNote = "本轮请求异常中断",
                            errorMessage = errText.take(400),
                            durationMs = 0L,
                            createdAt = errNow,
                            updatedAt = errNow,
                            dirty = true
                        )
                    )
                }
            } finally {
                _isAiSending.value = false
                activeAiJob = null
                persistActiveSessionAndSync()
            }
        }
    }

    fun retryAiMessage(errorMsgId: String) {
        if (_isAiSending.value) return
        val cur = _aiMessages.value
        val errIdx = cur.indexOfFirst { it.id == errorMsgId }
        if (errIdx < 0) return

        val saved = failedAiTurns.remove(errorMsgId)
        val prevUser = if (saved != null) {
            cur.firstOrNull { it.id == saved.userMsgId }
        } else {
            cur.take(errIdx).lastOrNull { it.role == "user" }
        }
        viewModelScope.launch {
            if (_isAiSending.value) return@launch
            val recoveredImages: List<EncodedImage> = when {
                !saved?.images.isNullOrEmpty() -> saved!!.images
                !prevUser?.imagePreviews.isNullOrEmpty() -> prevUser!!.imagePreviews
                !prevUser?.imagePaths.isNullOrEmpty() -> {
                    prevUser!!.imagePaths.mapNotNull { p -> ImageEncoder.encodeFile(File(p)) }
                }
                else -> emptyList()
            }
            if ((prevUser?.imageCount ?: 0) > 0 && recoveredImages.isEmpty()) {
                _banner.value = UiBanner("原图片本地缓存已清理，请重新选择图片发送", isError = true)
                return@launch
            }
            val retryDocs = saved?.docs.orEmpty()
            val rawPrevText = prevUser?.text.orEmpty()
            val cleanedPrevText = if (recoveredImages.isNotEmpty() && rawPrevText == "请识别截图中的账单并整理记账草稿") "" else rawPrevText
            val retryText = saved?.text?.takeIf { it.isNotBlank() } ?: cleanedPrevText
            if (retryText.isBlank() && recoveredImages.isEmpty() && retryDocs.isEmpty()) return@launch

            val idsToDrop = buildSet {
                add(errorMsgId)
                if (prevUser != null) add(prevUser.id)
            }
            _aiMessages.value = _aiMessages.value.filterNot { it.id in idsToDrop }
            if (recoveredImages.isNotEmpty()) _aiPendingImages.value = recoveredImages
            if (retryDocs.isNotEmpty()) _aiPendingDocs.value = retryDocs
            sendAiMessage(retryText)
        }
    }

    fun recordAiDraftCardRendered(msgId: String, renderedCount: Int, committedCount: Int) {
        if (msgId.isBlank()) return
        viewModelScope.launch {
            runCatching {
                aiMemory.recordDraftRenderReceipt(msgId, renderedCount, committedCount)
            }
        }
    }

    fun stopAiGeneration() {
        activeAiJob?.cancel()
        activeAiJob = null
        _isAiSending.value = false
    }

    private fun mutateAiMessageAcrossTimeline(msgId: String, transform: (AiChatMessage) -> AiChatMessage) {
        if (_aiMessages.value.any { it.id == msgId }) {
            _aiMessages.value = _aiMessages.value.map { if (it.id == msgId) transform(it) else it }
            persistActiveSessionAndSync()
            return
        }
        val hitBlock = _aiPastTimelineBlocks.value.firstOrNull { b -> b.messages.any { it.id == msgId } } ?: return
        val updatedMsgs = hitBlock.messages.map { if (it.id == msgId) transform(it) else it }
        _aiPastTimelineBlocks.value = _aiPastTimelineBlocks.value.map { b ->
            if (b.session.id == hitBlock.session.id) b.copy(messages = updatedMsgs) else b
        }
        viewModelScope.launch {
            aiMemory.saveActiveSession(hitBlock.session.id, updatedMsgs)
            syncAiMemoryNow(silent = true)
        }
    }

    fun dismissAiDraft(msgId: String, draftId: String) {
        mutateAiMessageAcrossTimeline(msgId) { msg ->
            msg.copy(drafts = msg.drafts.filterNot { it.id == draftId })
        }
    }

    override fun onCleared() {
        super.onCleared()
        unregisterNetworkMonitor()
        activeAiJob?.cancel()
        runCatching { hubSseCall?.cancel() }
        runCatching { hubChatCall?.cancel() }
        hubSseJob?.cancel()
        hubChatJob?.cancel()
        voiceRecorder.cancel()
        audioPlayer.stop()
    }

    fun updateAiDraft(msgId: String, updated: AiDraftEntry) {
        mutateAiMessageAcrossTimeline(msgId) { msg ->
            msg.copy(drafts = msg.drafts.map { if (it.id == updated.id) updated else it })
        }
    }

    fun commitAiDraft(msgId: String, draft: AiDraftEntry) {
        if (draft.committed || draft.frozenWarning != null) return
        viewModelScope.launch {
            try {
                when (draft.action) {
                    "update" -> {
                        val tid = draft.targetTxId.orEmpty()
                        if (tid.isBlank() && draft.targetClientId.isNullOrBlank()) {
                            throw IllegalStateException("缺少目标流水标识")
                        }
                        repo.updateSyncedTransaction(
                            id = tid,
                            clientId = draft.targetClientId,
                            periodKey = creds.getSelectedPeriodKey(),
                            date = draft.date,
                            type = draft.type,
                            payee = draft.payee,
                            memo = draft.memo,
                            amount = draft.amount,
                            category = draft.category,
                            payAccount = draft.payAccount
                        )
                        _lastSyncTime.value = creds.getLastSyncTime()
                        updateAiDraft(msgId, draft.copy(committed = true))
                        _aiCelebrateNonce.value += 1
                        _banner.value = UiBanner("已修改流水并同步最新余额")
                    }
                    "delete" -> {
                        val tid = draft.targetTxId.orEmpty()
                        if (tid.isBlank() && draft.targetClientId.isNullOrBlank()) {
                            throw IllegalStateException("缺少目标流水标识")
                        }
                        repo.deleteSyncedTransaction(
                            id = tid,
                            clientId = draft.targetClientId,
                            periodKey = creds.getSelectedPeriodKey()
                        )
                        _lastSyncTime.value = creds.getLastSyncTime()
                        updateAiDraft(msgId, draft.copy(committed = true))
                        _aiCelebrateNonce.value += 1
                        _banner.value = UiBanner("已作废该流水并同步最新余额")
                    }
                    "delete_pending" -> {
                        val cid = draft.targetClientId.orEmpty()
                        if (cid.isNotBlank()) repo.deleteUnsynced(cid)
                        updateAiDraft(msgId, draft.copy(committed = true))
                        _banner.value = UiBanner("已删除本地待同步草稿")
                    }
                    else -> {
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
                        _aiCelebrateNonce.value += 1
                        _banner.value = UiBanner("已确认入账并同步")
                        syncNow(silent = true)
                    }
                }
            } catch (e: Exception) {
                val verb = when (draft.action) {
                    "update" -> "修改"
                    "delete", "delete_pending" -> "作废"
                    else -> "入账"
                }
                _banner.value = UiBanner("${verb}失败：${e.message}", isError = true)
            }
        }
    }

    fun commitAllAiDrafts(msgId: String) {
        val msg = _aiMessages.value.firstOrNull { it.id == msgId }
            ?: _aiPastTimelineBlocks.value.asSequence().flatMap { it.messages.asSequence() }.firstOrNull { it.id == msgId }
            ?: return
        val targets = msg.drafts.filter { !it.committed && it.frozenWarning == null }
        if (targets.isEmpty()) return
        viewModelScope.launch {
            var count = 0
            var createdAny = false
            var firstError: String? = null
            val committedIds = mutableSetOf<String>()
            val periodKey = creds.getSelectedPeriodKey()
            for (d in targets) {
                runCatching {
                    when (d.action) {
                        "update" -> {
                            repo.updateSyncedTransaction(
                                id = d.targetTxId.orEmpty(),
                                clientId = d.targetClientId,
                                periodKey = periodKey,
                                date = d.date,
                                type = d.type,
                                payee = d.payee,
                                memo = d.memo,
                                amount = d.amount,
                                category = d.category,
                                payAccount = d.payAccount
                            )
                        }
                        "delete" -> {
                            repo.deleteSyncedTransaction(
                                id = d.targetTxId.orEmpty(),
                                clientId = d.targetClientId,
                                periodKey = periodKey
                            )
                        }
                        "delete_pending" -> {
                            val cid = d.targetClientId.orEmpty()
                            if (cid.isNotBlank()) repo.deleteUnsynced(cid)
                        }
                        else -> {
                            repo.saveEntryLocally(
                                date = d.date,
                                type = d.type,
                                payee = d.payee,
                                memo = d.memo,
                                amount = d.amount,
                                category = d.category,
                                payAccount = d.payAccount
                            )
                            createdAny = true
                        }
                    }
                    committedIds.add(d.id)
                    count++
                }.onFailure { err ->
                    if (firstError == null) firstError = err.message
                }
            }
            if (committedIds.isNotEmpty()) {
                _lastSyncTime.value = creds.getLastSyncTime()
                mutateAiMessageAcrossTimeline(msgId) { m ->
                    m.copy(drafts = m.drafts.map { if (it.id in committedIds) it.copy(committed = true) else it })
                }
                _aiCelebrateNonce.value += 1
                val suffix = if (firstError != null) "（另有部分失败：$firstError）" else ""
                _banner.value = UiBanner("已批量执行 $count 笔并同步$suffix", isError = firstError != null)
                if (createdAny) syncNow(silent = true)
            } else if (firstError != null) {
                _banner.value = UiBanner("批量执行失败：$firstError", isError = true)
            }
        }
    }

    // ==================== Cloud Chief Steward 「大鲸鲸」 ====================

    private fun isNetworkCurrentlyAvailable(): Boolean {
        return runCatching {
            val cm = getApplication<Application>().getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return true
            val active = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(active) ?: return false
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        }.getOrDefault(true)
    }

    private fun registerNetworkMonitor() {
        val cm = getApplication<Application>().getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return
        if (!isNetworkCurrentlyAvailable()) {
            _hubConnectionState.value = HubConnectionState.OFFLINE
        }
        val cb = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                if (_credentials.value == null) return
                val wasDown = _hubConnectionState.value != HubConnectionState.ONLINE
                if (wasDown) {
                    _hubConnectionState.value = HubConnectionState.RECONNECTING
                    if (_isHubSending.value) {
                        _hubStatusNote.value = "网络已恢复，正在接回云端进度…"
                    }
                    nudgeHubReconnect()
                    refreshBigJingjing(silent = true)
                }
            }

            override fun onLost(network: Network) {
                viewModelScope.launch {
                    delay(450L) // Brief grace period for Wi-Fi <-> 5G handoff
                    if (!isNetworkCurrentlyAvailable()) {
                        _hubConnectionState.value = HubConnectionState.OFFLINE
                        if (_isHubSending.value) {
                            _hubStatusNote.value = "网络已断开，恢复后自动接回云端…"
                        }
                    }
                }
            }
        }
        runCatching {
            cm.registerDefaultNetworkCallback(cb)
            networkCallback = cb
        }
    }

    private fun unregisterNetworkMonitor() {
        val cb = networkCallback ?: return
        networkCallback = null
        runCatching {
            val cm = getApplication<Application>().getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            cm?.unregisterNetworkCallback(cb)
        }
    }

    fun onAppForegrounded() {
        if (_credentials.value == null) return
        if (!isNetworkCurrentlyAvailable()) {
            _hubConnectionState.value = HubConnectionState.OFFLINE
            return
        }
        refreshBigJingjing(silent = true)
        if (_isHubSending.value || _hubConnectionState.value != HubConnectionState.ONLINE || hubSseJob?.isActive != true) {
            _hubConnectionState.value = HubConnectionState.RECONNECTING
            nudgeHubReconnect()
        }
    }

    private fun hydrateBigJingjingCache() {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                runCatching {
                    val cachedRows = hubCacheDao.getRecentMessages(250)
                    if (cachedRows.isNotEmpty()) {
                        val dtos = cachedRows.map { entityToHubMessageDto(it) }
                        // ALWAYS merge cached history with any live/SSE messages instead of discarding when non-empty!
                        mergeHubMessages(dtos, persist = false)
                    }
                }
                runCatching {
                    val memKv = hubCacheDao.getKv("memory_snapshot")
                    if (memKv != null && _hubMemorySnapshot.value == null) {
                        _hubMemorySnapshot.value = hubClient.parseMemorySummaryJson(memKv.valueJson)
                    }
                }
            } finally {
                hubCacheHydrated.complete(Unit)
            }
        }
    }

    private fun hubMessageDtoToEntity(msg: HubMessageDto): HubMessageCacheEntity =
        HubMessageCacheEntity(
            id = msg.id,
            role = msg.role,
            kind = msg.kind,
            sourceLabel = msg.sourceLabel,
            title = msg.title,
            text = msg.text,
            toolsUsedJson = hubClient.encodeToolsList(msg.toolsUsed),
            stepsJson = hubClient.encodeStepsList(msg.steps),
            visualsJson = hubClient.encodeVisualsList(msg.visuals),
            attachmentsJson = hubClient.encodeAttachmentsList(msg.attachments),
            agyConversationId = msg.agyConversationId,
            createdAt = msg.createdAt,
            readAt = msg.readAt
        )

    private fun entityToHubMessageDto(e: HubMessageCacheEntity): HubMessageDto =
        HubMessageDto(
            id = e.id,
            role = e.role,
            kind = e.kind,
            sourceLabel = e.sourceLabel,
            title = e.title,
            text = e.text,
            toolsUsed = hubClient.decodeToolsList(e.toolsUsedJson),
            steps = hubClient.decodeStepsList(e.stepsJson),
            visuals = hubClient.decodeVisualsList(e.visualsJson),
            attachments = hubClient.decodeAttachmentsList(e.attachmentsJson),
            agyConversationId = e.agyConversationId,
            createdAt = e.createdAt,
            readAt = e.readAt
        )

    private fun persistHubMessagesToCache(msgs: List<HubMessageDto>) {
        val realMsgs = msgs.filter { it.id > 0L }
        if (realMsgs.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                hubCacheDao.upsertMessages(realMsgs.map { hubMessageDtoToEntity(it) })
            }
        }
    }

    private fun startBigJingjingSubsystem() {
        HubNotificationHelper.ensureChannels(getApplication())
        HubNotificationHelper.schedulePeriodicSync(getApplication())
        if (_hubRealtimeBgEnabled.value) {
            HubNotificationHelper.startKeepAliveService(getApplication())
        }
        refreshBigJingjing(silent = true)
        refreshPersonalMemo(silent = true)
        startHubSseCollector()
    }

    private fun nudgeHubReconnect() {
        if (_credentials.value == null) return
        startHubSseCollector()
    }

    fun openBigJingjingFromNotification() {
        switchChatPersona("big", showToast = false)
        _openAiRequested.value = true
    }

    fun switchChatPersona(target: String, showToast: Boolean = true) {
        val clean = if (target == "big") "big" else "little"
        _activeChatPersona.value = clean
        creds.setActiveChatPersona(clean)
        if (clean == "big") {
            refreshBigJingjing(silent = true)
            if (hubSseJob?.isActive != true) startHubSseCollector()
            if (showToast) _banner.value = UiBanner("已切换为大鲸鲸（云端总管家）")
        } else {
            if (showToast) _banner.value = UiBanner("已切换回鲸鲸")
        }
    }

    fun toggleChatPersona() {
        val next = if (_activeChatPersona.value == "big") "little" else "big"
        switchChatPersona(next, showToast = true)
    }

    fun setViewingBigJingjing(viewing: Boolean) {
        isViewingBigJingjing = viewing
        if (viewing) {
            val maxId = _hubMessages.value.filter { it.id > 0L }.maxOfOrNull { it.id } ?: 0L
            if (maxId > creds.getHubLastNotifiedId()) {
                creds.setHubLastNotifiedId(maxId)
            }
            refreshBigJingjing(silent = true)
        }
    }

    fun setHubRealtimeBgEnabled(enabled: Boolean) {
        _hubRealtimeBgEnabled.value = enabled
        creds.setHubRealtimeBgEnabled(enabled)
        if (enabled) {
            HubNotificationHelper.ensureChannels(getApplication())
            HubNotificationHelper.startKeepAliveService(getApplication())
            _banner.value = UiBanner("已开启大鲸鲸后台实时推送")
        } else {
            HubNotificationHelper.stopKeepAliveService(getApplication())
            _banner.value = UiBanner("已关闭后台实时推送（仍保留定时检查）")
        }
    }

    fun reconnectBigJingjingNow() {
        if (_credentials.value == null) return
        _hubConnectionError.value = null
        _hubConnectionState.value = if (isNetworkCurrentlyAvailable()) {
            HubConnectionState.RECONNECTING
        } else {
            HubConnectionState.OFFLINE
        }
        nudgeHubReconnect()
        refreshBigJingjing(silent = false)
    }

    fun refreshBigJingjing(silent: Boolean = false) {
        val paired = _credentials.value ?: return
        if (!isNetworkCurrentlyAvailable()) {
            _hubConnectionState.value = HubConnectionState.OFFLINE
            _hubConnectionError.value = "当前处于离线状态"
            if (!silent) _banner.value = UiBanner("当前离线，已展示本地缓存记录")
            return
        }
        viewModelScope.launch {
            hubCacheHydrated.await()
            if (!silent) _isHubLoading.value = true
            try {
                val health = runCatching { hubClient.fetchHealth(paired.serverUrl) }.getOrNull()
                if (health != null) _hubHealth.value = health
                // Always fetch the latest 120-message window (sinceId = 0) so any missed intermediate
                // proactive pushes or startup race gaps self-heal automatically and history is never swallowed!
                val page = hubClient.fetchMessages(
                    serverUrl = paired.serverUrl,
                    deviceToken = paired.deviceToken,
                    sinceId = 0L,
                    limit = 120
                )
                val prevLastNotified = creds.getHubLastNotifiedId()
                if (page.messages.isNotEmpty()) {
                    mergeHubMessages(page.messages, persist = true)
                }
                _hubHasMoreHistory.value = page.hasMore
                _hubUnreadCount.value = page.unreadProactiveCount
                _hubQueuedItems.value = page.queued
                _hubConnectionError.value = null
                _hubConnectionState.value = HubConnectionState.ONLINE
                reconcileActiveRun(page.activeRun ?: HubActiveRunDto(active = false))

                val latestId = page.latestId
                if (prevLastNotified == 0L && latestId > 0L) {
                    creds.setHubLastNotifiedId(latestId)
                } else if (isViewingBigJingjing && latestId > prevLastNotified) {
                    creds.setHubLastNotifiedId(latestId)
                } else if (!isViewingBigJingjing && prevLastNotified > 0L) {
                    // Surface newly arrived proactive pushes discovered during foreground refresh while on other tabs
                    val newlyArrived = page.messages.filter {
                        it.id > prevLastNotified && (it.kind == "proactive" || it.kind == "context_ingest") && it.role != "user"
                    }
                    for (m in newlyArrived) {
                        HubNotificationHelper.notifyMessageIfNew(getApplication(), m, creds)
                    }
                }
            } catch (e: Exception) {
                val errMsg = e.message ?: "连接云端大鲸鲸失败"
                _hubConnectionError.value = errMsg
                _hubConnectionState.value = if (!isNetworkCurrentlyAvailable()) {
                    HubConnectionState.OFFLINE
                } else {
                    HubConnectionState.RECONNECTING
                }
                if (!silent) _banner.value = UiBanner("连接云端大鲸鲸失败：$errMsg", isError = true)
            } finally {
                _isHubLoading.value = false
            }
        }
    }

    fun loadOlderBigJingjingMessages() {
        val paired = _credentials.value ?: return
        if (_isHubLoadingOlder.value || !_hubHasMoreHistory.value) return
        val oldestId = _hubMessages.value.filter { it.id > 0L }.minOfOrNull { it.id } ?: return
        if (oldestId <= 1L) {
            _hubHasMoreHistory.value = false
            return
        }
        viewModelScope.launch {
            _isHubLoadingOlder.value = true
            try {
                val page = hubClient.fetchMessages(
                    serverUrl = paired.serverUrl,
                    deviceToken = paired.deviceToken,
                    beforeId = oldestId,
                    limit = 80
                )
                if (page.messages.isNotEmpty()) {
                    mergeHubMessages(page.messages, persist = true)
                }
                _hubHasMoreHistory.value = page.hasMore
            } catch (e: Exception) {
                _banner.value = UiBanner("加载更早历史失败：${e.message}", isError = true)
            } finally {
                _isHubLoadingOlder.value = false
            }
        }
    }

    fun loadBigJingjingProactive(status: String = "all") {
        val paired = _credentials.value ?: return
        viewModelScope.launch {
            _isHubLoadingProactive.value = true
            try {
                val page = hubClient.fetchProactiveMessages(
                    serverUrl = paired.serverUrl,
                    deviceToken = paired.deviceToken,
                    status = status,
                    limit = 80
                )
                _hubUnreadCount.value = page.unreadCount
                if (status == "all") {
                    _hubProactiveMessages.value = page.items.sortedByDescending { it.id }
                }
                if (page.items.isNotEmpty()) {
                    mergeHubMessages(page.items, persist = true)
                }
            } catch (e: Exception) {
                // Keep cached proactive messages visible if offline
                _hubConnectionError.value = e.message ?: "刷新主动消息失败"
            } finally {
                _isHubLoadingProactive.value = false
            }
        }
    }

    fun markProactiveMessageRead(messageId: Long) {
        if (messageId <= 0L) return
        val now = System.currentTimeMillis()
        applyLocalProactiveRead(ids = listOf(messageId), upToId = 0L, all = false, readAt = now)
        val paired = _credentials.value ?: return
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                val (serverReadAt, unread) = hubClient.markProactiveRead(
                    serverUrl = paired.serverUrl,
                    deviceToken = paired.deviceToken,
                    ids = listOf(messageId)
                )
                applyLocalProactiveRead(ids = listOf(messageId), upToId = 0L, all = false, readAt = serverReadAt)
                _hubUnreadCount.value = unread
            }
        }
    }

    fun markAllProactiveRead() {
        val now = System.currentTimeMillis()
        applyLocalProactiveRead(ids = emptyList(), upToId = 0L, all = true, readAt = now)
        _hubUnreadCount.value = 0
        val paired = _credentials.value ?: return
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                val (serverReadAt, unread) = hubClient.markProactiveRead(
                    serverUrl = paired.serverUrl,
                    deviceToken = paired.deviceToken,
                    all = true
                )
                applyLocalProactiveRead(ids = emptyList(), upToId = 0L, all = true, readAt = serverReadAt)
                _hubUnreadCount.value = unread
            }
        }
    }

    private fun applyLocalProactiveRead(ids: List<Long>, upToId: Long, all: Boolean, readAt: Long) {
        val idSet = ids.toSet()
        fun matches(m: HubMessageDto): Boolean {
            if (m.kind != "proactive" || m.readAt != null) return false
            return all || (idSet.isNotEmpty() && m.id in idSet) || (upToId > 0L && m.id <= upToId)
        }
        val changed = mutableListOf<HubMessageDto>()
        _hubMessages.update { cur ->
            cur.map { m ->
                if (matches(m)) {
                    val u = m.copy(readAt = readAt)
                    changed.add(u)
                    u
                } else m
            }
        }
        _hubProactiveMessages.update { cur ->
            cur.map { m -> if (matches(m)) m.copy(readAt = readAt) else m }
        }
        if (changed.isNotEmpty()) {
            persistHubMessagesToCache(changed)
        }
        _hubUnreadCount.value = _hubProactiveMessages.value.count { it.kind == "proactive" && it.readAt == null }
    }

    fun jumpToHubMessage(messageId: Long) {
        if (messageId <= 0L) return
        markProactiveMessageRead(messageId)
        viewModelScope.launch {
            if (_hubMessages.value.none { it.id == messageId }) {
                // Backfill older pages so the target proactive message is guaranteed to be in the timeline
                val paired = _credentials.value
                if (paired != null) {
                    var pages = 0
                    while (_hubMessages.value.none { it.id == messageId } && pages < 4) {
                        val oldestId = _hubMessages.value.filter { it.id > 0L }.minOfOrNull { it.id } ?: break
                        if (oldestId <= messageId) break
                        val page = runCatching {
                            hubClient.fetchMessages(
                                serverUrl = paired.serverUrl,
                                deviceToken = paired.deviceToken,
                                beforeId = oldestId,
                                limit = 80
                            )
                        }.getOrNull() ?: break
                        if (page.messages.isEmpty()) break
                        mergeHubMessages(page.messages, persist = true)
                        _hubHasMoreHistory.value = page.hasMore
                        pages++
                    }
                }
                if (_hubMessages.value.none { it.id == messageId }) {
                    _hubProactiveMessages.value.firstOrNull { it.id == messageId }?.let {
                        mergeHubMessage(it)
                    }
                }
            }
            _hubScrollTargetId.value = messageId to System.nanoTime()
        }
    }

    fun clearHubScrollTarget() {
        _hubScrollTargetId.value = null
    }

    fun cancelBigJingjingReminder(reminderId: String) {
        val paired = _credentials.value ?: return
        viewModelScope.launch {
            try {
                hubClient.cancelReminder(paired.serverUrl, paired.deviceToken, reminderId)
                _banner.value = UiBanner("已取消该定时提醒")
                loadBigJingjingMemory()
            } catch (e: Exception) {
                _banner.value = UiBanner("取消提醒失败：${e.message}", isError = true)
            }
        }
    }

    fun loadBigJingjingMemory() {
        val paired = _credentials.value ?: return
        viewModelScope.launch {
            runCatching {
                _hubHealth.value = hubClient.fetchHealth(paired.serverUrl)
            }
            runCatching {
                val (rawJson, parsed) = hubClient.fetchMemorySummaryRaw(paired.serverUrl, paired.deviceToken)
                _hubMemorySnapshot.value = parsed
                withContext(Dispatchers.IO) {
                    hubCacheDao.upsertKv(HubKvCacheEntity("memory_snapshot", rawJson, System.currentTimeMillis()))
                }
            }
        }
    }

    private fun startHubSseCollector() {
        hubSseJob?.cancel()
        runCatching { hubSseCall?.cancel() }
        hubSseJob = viewModelScope.launch(Dispatchers.IO) {
            hubCacheHydrated.await()
            var backoffMs = 1_500L
            while (isActive) {
                val paired = _credentials.value
                if (paired == null) {
                    delay(5_000L)
                    continue
                }
                if (!isNetworkCurrentlyAvailable()) {
                    _hubConnectionState.value = HubConnectionState.OFFLINE
                    delay(3_000L)
                    continue
                }
                val wasDisconnected = _hubConnectionState.value != HubConnectionState.ONLINE
                if (wasDisconnected) {
                    _hubConnectionState.value = HubConnectionState.RECONNECTING
                }
                val sinceId = maxOf(
                    _hubMessages.value.filter { it.id > 0L }.maxOfOrNull { it.id } ?: 0L,
                    runCatching { hubCacheDao.getMaxMessageId() ?: 0L }.getOrDefault(0L)
                )
                try {
                    hubClient.listenEvents(
                        serverUrl = paired.serverUrl,
                        deviceToken = paired.deviceToken,
                        sinceId = sinceId,
                        peerTag = "little_jingjing",
                        onConnected = {
                            backoffMs = 1_500L
                            _hubConnectionState.value = HubConnectionState.ONLINE
                            _hubConnectionError.value = null
                            if (wasDisconnected) {
                                refreshBigJingjing(silent = true)
                            }
                        },
                        onMessage = { msg ->
                            mergeHubMessage(msg)
                            val shouldAlert = (msg.kind == "proactive" || msg.kind == "context_ingest") && msg.role != "user"
                            if (msg.kind == "proactive" && msg.readAt == null) {
                                _hubUnreadCount.value = _hubProactiveMessages.value.count { it.kind == "proactive" && it.readAt == null }
                            }
                            if (isViewingBigJingjing) {
                                if (msg.id > creds.getHubLastNotifiedId()) creds.setHubLastNotifiedId(msg.id)
                            } else if (shouldAlert) {
                                HubNotificationHelper.notifyMessageIfNew(getApplication(), msg, creds)
                            }
                        },
                        onPeerQuery = { ev ->
                            viewModelScope.launch(Dispatchers.IO) {
                                handleInboundPeerQueryForLittle(paired, ev)
                            }
                        },
                        onRunState = { run ->
                            reconcileActiveRun(run)
                        },
                        onRunDelta = { runId, acc ->
                            applyCloudRunDelta(runId, acc)
                        },
                        onRunStep = { runId, step, statusNote ->
                            applyCloudRunStep(runId, step, statusNote)
                        },
                        onRunDone = { runId, status, msg, err ->
                            applyCloudRunDone(runId, status, msg, err)
                        },
                        onQueueUpdated = { queued ->
                            _hubQueuedItems.value = queued
                        },
                        onProactiveRead = { ids, upToId, all, readAt, unreadCount ->
                            applyLocalProactiveRead(ids, upToId, all, readAt)
                            _hubUnreadCount.value = unreadCount
                        },
                        onCallCreated = { hubSseCall = it }
                    )
                } catch (e: Exception) {
                    if (isActive) {
                        _hubConnectionError.value = e.message ?: "与云端连接中断"
                    }
                }
                if (!isActive) break
                _hubConnectionState.value = if (isNetworkCurrentlyAvailable()) {
                    HubConnectionState.RECONNECTING
                } else {
                    HubConnectionState.OFFLINE
                }
                if (_isHubSending.value && hubChatStreamDetached) {
                    _hubStatusNote.value = if (_hubConnectionState.value == HubConnectionState.OFFLINE) {
                        "网络已断开，恢复后自动接回云端…"
                    } else {
                        "网络波动，正在接回云端进度…"
                    }
                }
                delay(backoffMs)
                backoffMs = (backoffMs * 2).coerceAtMost(20_000L)
            }
        }
    }

    private fun reconcileActiveRun(run: HubActiveRunDto) {
        if (run.active) {
            if (run.runId.isNotBlank() && completedCloudRunIds.contains(run.runId)) {
                return
            }
            val isNewRun = run.runId.isNotBlank() && activeCloudRunId != run.runId
            if (isNewRun && activeCloudRunId.isNotBlank()) {
                // Switched to a newer run (e.g. drained from queue) -> reset previous streaming text cleanly
                _hubStreamingText.value = ""
            }
            activeCloudRunId = run.runId
            if (run.userMsgId > 0L) {
                hubTurnConfirmedUserMsgId = maxOf(hubTurnConfirmedUserMsgId, run.userMsgId)
            }
            _isHubSending.value = true
            if (run.startedAt > 0L) _hubTurnStartMs.value = run.startedAt
            else if (_hubTurnStartMs.value == 0L) _hubTurnStartMs.value = System.currentTimeMillis()
            if (run.text.length >= _hubStreamingText.value.length || _hubStreamingText.value.isBlank()) {
                _hubStreamingText.value = run.text
            }
            if (isNewRun || run.steps.isNotEmpty()) {
                _hubLiveSteps.value = run.steps
            }
            _hubStatusNote.value = run.statusNote.ifBlank {
                if (run.text.isNotBlank()) "正在回复…" else "大鲸鲸正在想…"
            }
            clearResolvedOptimisticBubbles(run.userMsgId)
        } else {
            val nowMs = System.currentTimeMillis()
            // Only preserve local streaming UI when a brand-new upload is STILL in flight before server saw it.
            // Once server confirmed user_saved (or >12s passed), server activeRun=null is authoritative:
            // any still-open hubChatCall is a half-open zombie socket from screen-off/Doze and MUST be aborted!
            val isUploadingInitialRequest =
                hubChatJob?.isActive == true &&
                    !hubChatStreamDetached &&
                    !hubDirectStreamConfirmedSaved &&
                    hubDirectStreamStartedAtMs > 0L &&
                    (nowMs - hubDirectStreamStartedAtMs) < 12_000L

            val unconfirmed = pendingHubSends.values.filter { !it.userSavedOnServer }
            for (p in unconfirmed) {
                val ageMs = nowMs - (-p.localId)
                val alreadyOnServer = _hubMessages.value.any { m ->
                    m.id > 0L && m.role == "user" &&
                        (p.text.isBlank() || m.text.contains(p.text.take(36))) &&
                        kotlin.math.abs(m.createdAt - (-p.localId)) < 120_000L
                }
                if (alreadyOnServer) {
                    pendingHubSends.remove(p.localId)
                    _hubMessages.update { cur -> cur.filterNot { it.id == p.localId } }
                } else if (!isUploadingInitialRequest && ageMs > 5_000L) {
                    _hubMessages.update { cur ->
                        cur.map { m ->
                            if (m.id == p.localId) m.copy(kind = "failed_local", sourceLabel = "发送失败 · 点重试") else m
                        }
                    }
                }
            }
            if (!isUploadingInitialRequest) {
                if (activeCloudRunId.isNotBlank()) markCloudRunCompleted(activeCloudRunId)
                if (hubChatJob?.isActive == true) {
                    runCatching { hubChatCall?.cancel() }
                    hubChatJob?.cancel()
                }
                clearHubStreamingUiState()
            }
        }
    }

    private fun applyCloudRunDelta(runId: String, acc: String) {
        if (runId.isNotBlank() && completedCloudRunIds.contains(runId)) return
        if (runId.isNotBlank()) {
            if (activeCloudRunId.isNotBlank() && activeCloudRunId != runId) {
                if (!_isHubSending.value) {
                    _hubStreamingText.value = ""
                    _hubLiveSteps.value = emptyList()
                } else {
                    return
                }
            }
            activeCloudRunId = runId
        }
        _isHubSending.value = true
        if (_hubTurnStartMs.value == 0L) _hubTurnStartMs.value = System.currentTimeMillis()
        if (acc.length >= _hubStreamingText.value.length || _hubStreamingText.value.isBlank()) {
            _hubStreamingText.value = acc
        }
        _hubStatusNote.value = "正在回复…"
    }

    private fun applyCloudRunStep(runId: String, step: HubStepDto, statusNote: String) {
        if (runId.isNotBlank() && completedCloudRunIds.contains(runId)) return
        if (runId.isNotBlank()) {
            if (activeCloudRunId.isNotBlank() && activeCloudRunId != runId) {
                if (!_isHubSending.value) {
                    _hubStreamingText.value = ""
                    _hubLiveSteps.value = emptyList()
                } else {
                    return
                }
            }
            activeCloudRunId = runId
        }
        _isHubSending.value = true
        if (_hubTurnStartMs.value == 0L) _hubTurnStartMs.value = System.currentTimeMillis()
        val cur = _hubLiveSteps.value.toMutableList()
        val idx = cur.indexOfFirst { it.id == step.id && step.id.isNotBlank() }
        if (idx >= 0) cur[idx] = step else cur.add(step)
        _hubLiveSteps.value = cur
        if (statusNote.isNotBlank()) {
            _hubStatusNote.value = statusNote
        } else if (step.status == "running") {
            _hubStatusNote.value = if (step.detail.isNotBlank()) "${step.label} · ${step.detail}" else "${step.label}…"
        }
    }

    private fun applyCloudRunDone(runId: String, status: String, msg: HubMessageDto?, err: String?) {
        val effectiveRunId = runId.ifBlank { activeCloudRunId }
        val alreadyHandled = effectiveRunId.isNotBlank() && completedCloudRunIds.contains(effectiveRunId)
        if (effectiveRunId.isNotBlank()) {
            markCloudRunCompleted(effectiveRunId)
        }
        if (msg != null) {
            clearLocalHubErrorCards()
            mergeHubMessage(msg)
            if (msg.id > creds.getHubLastNotifiedId()) {
                creds.setHubLastNotifiedId(msg.id)
            }
        }
        if (activeCloudRunId.isBlank() || runId.isBlank() || activeCloudRunId == runId || !_isHubSending.value) {
            clearHubStreamingUiState()
        }
        if (!alreadyHandled && status == "error" && !err.isNullOrBlank()) {
            appendLocalHubErrorCard(err, explicitPayload = lastDispatchedHubPayload)
            _banner.value = UiBanner("大鲸鲸回复失败：$err", isError = true)
        }
    }

    private fun clearLocalHubErrorCards() {
        if (_hubMessages.value.none { it.kind == "error_local" }) return
        failedHubCloudTurns.clear()
        _hubMessages.update { cur -> cur.filterNot { it.kind == "error_local" } }
    }

    private fun appendLocalHubErrorCard(
        errMsg: String,
        explicitPayload: FailedHubTurnPayload? = null
    ) {
        val lastUser = _hubMessages.value.lastOrNull { it.role == "user" && it.kind != "failed_local" }
        val payloadToSave = explicitPayload ?: FailedHubTurnPayload(
            text = lastUser?.text.orEmpty(),
            fallbackAttachments = lastUser?.attachments.orEmpty()
        )
        val errId = -System.currentTimeMillis()
        if (payloadToSave.text.isNotBlank() ||
            payloadToSave.images.isNotEmpty() ||
            payloadToSave.docs.isNotEmpty() ||
            payloadToSave.fallbackAttachments.isNotEmpty()
        ) {
            failedHubCloudTurns[errId] = payloadToSave
        }
        val errCard = HubMessageDto(
            id = errId,
            role = "assistant",
            kind = "error_local",
            sourceLabel = "大鲸鲸 · 连接或回复异常",
            title = "回复失败",
            text = errMsg,
            createdAt = -errId
        )
        _hubMessages.update { cur -> cur.filterNot { it.kind == "error_local" } + errCard }
    }

    fun retryBigJingjingError(errorLocalId: Long) {
        if (_isHubSending.value) return
        val payload = failedHubCloudTurns.remove(errorLocalId)
        val lastUser = _hubMessages.value.lastOrNull { it.role == "user" && it.kind != "failed_local" }
        _hubMessages.update { cur -> cur.filterNot { it.id == errorLocalId || it.kind == "error_local" } }
        _hubConnectionError.value = null
        viewModelScope.launch {
            if (_isHubSending.value) return@launch
            val imagesToSend: List<EncodedImage> = when {
                !payload?.images.isNullOrEmpty() -> payload!!.images
                else -> {
                    val atts = payload?.fallbackAttachments?.ifEmpty { null } ?: lastUser?.attachments.orEmpty()
                    atts.filter { it.kind == "image" || it.mimeType.startsWith("image/") }.mapNotNull { att ->
                        val path = resolveHubAttachmentPath(att) ?: return@mapNotNull null
                        ImageEncoder.encodeFile(File(path))
                    }
                }
            }
            val docsToSend = payload?.docs.orEmpty()
            val rawText = payload?.text ?: lastUser?.text.orEmpty()
            val cleanedText = if (imagesToSend.isNotEmpty() && rawText.trim() == "请查看我发来的图片") "" else rawText
            if (cleanedText.isNotBlank() || imagesToSend.isNotEmpty() || docsToSend.isNotEmpty()) {
                if (imagesToSend.isNotEmpty()) _hubPendingImages.value = imagesToSend
                if (docsToSend.isNotEmpty()) _hubPendingDocs.value = docsToSend
                sendBigJingjingMessage(cleanedText)
            } else {
                reconnectBigJingjingNow()
            }
        }
    }

    fun dismissBigJingjingError(errorLocalId: Long) {
        failedHubCloudTurns.remove(errorLocalId)
        _hubMessages.update { cur -> cur.filterNot { it.id == errorLocalId } }
    }

    private fun clearHubStreamingUiState() {
        activeCloudRunId = ""
        hubChatStreamDetached = false
        hubDirectStreamConfirmedSaved = false
        hubDirectStreamStartedAtMs = 0L
        hubTurnConfirmedUserMsgId = 0L
        _hubStreamingText.value = ""
        _hubStatusNote.value = null
        _hubLiveSteps.value = emptyList()
        _hubTurnStartMs.value = 0L
        _isHubSending.value = false
    }

    private fun clearResolvedOptimisticBubbles(serverUserMsgId: Long) {
        if (pendingHubSends.isEmpty()) return
        val toRemove = pendingHubSends.values.filter { it.userSavedOnServer || serverUserMsgId > 0L }.map { it.localId }
        if (toRemove.isNotEmpty()) {
            for (id in toRemove) pendingHubSends.remove(id)
            _hubMessages.update { cur -> cur.filterNot { it.id in toRemove } }
        }
    }

    private fun mergeHubMessages(msgs: List<HubMessageDto>, persist: Boolean = true) {
        if (msgs.isEmpty()) return
        _hubMessages.update { cur ->
            val map = LinkedHashMap<Long, HubMessageDto>(cur.size + msgs.size)
            for (m in cur) map[m.id] = m
            for (m in msgs) {
                if (m.id > 0L) map[m.id] = m
            }
            val sortedReal = map.values.filter { it.id > 0L }.sortedBy { it.id }
            val localPending = map.values.filter { it.id < 0L }.sortedBy { it.createdAt }
            sortedReal + localPending
        }
        val incomingProactive = msgs.filter { it.id > 0L && it.kind == "proactive" }
        if (incomingProactive.isNotEmpty()) {
            _hubProactiveMessages.update { cur ->
                val map = LinkedHashMap<Long, HubMessageDto>(cur.size + incomingProactive.size)
                for (m in cur) map[m.id] = m
                for (m in incomingProactive) map[m.id] = m
                map.values.sortedByDescending { it.id }
            }
        }
        // Self-healing guard: uses monotonic server userMsgId primary key (immune to phone/server clock skew)
        // with wall-clock and streamed-prefix fallbacks to dismiss any half-open zombie streaming card immediately.
        if (_isHubSending.value) {
            val confirmedUserId = hubTurnConfirmedUserMsgId
            val turnStart = _hubTurnStartMs.value
            val streamSnippet = _hubStreamingText.value.trim().take(28)
            val turnReplyArrived = msgs.any { m ->
                m.id > 0L && m.role == "assistant" && m.kind == "chat" && (
                    (confirmedUserId > 0L && m.id > confirmedUserId) ||
                        (confirmedUserId == 0L && turnStart > 0L && m.createdAt >= turnStart - 3_000L) ||
                        (streamSnippet.length >= 12 && m.text.trim().startsWith(streamSnippet))
                    )
            }
            if (turnReplyArrived) {
                if (activeCloudRunId.isNotBlank()) markCloudRunCompleted(activeCloudRunId)
                if (hubChatJob?.isActive == true) {
                    runCatching { hubChatCall?.cancel() }
                    hubChatJob?.cancel()
                }
                clearHubStreamingUiState()
            }
        }
        if (persist) {
            persistHubMessagesToCache(msgs)
        }
    }

    private fun mergeHubMessage(msg: HubMessageDto) {
        if (msg.id <= 0L) return
        mergeHubMessages(listOf(msg), persist = true)
    }

    fun attachHubImages(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            val current = _hubPendingImages.value.toMutableList()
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
            _hubPendingImages.value = current
        }
    }

    fun removeHubPendingImage(id: String) {
        _hubPendingImages.value = _hubPendingImages.value.filterNot { it.id == id }
    }

    fun attachHubDocument(uri: Uri) {
        val cfg = _aiConfig.value
        if (!cfg.isConfigured) {
            _banner.value = UiBanner("文档解析需先配置 DeepSeek API Key", isError = true)
            return
        }
        if (_isHubOcringDoc.value) return
        viewModelScope.launch {
            _isHubOcringDoc.value = true
            try {
                val (fileName, mime, bytes) = withContext(Dispatchers.IO) {
                    val app = getApplication<Application>()
                    val resolver = app.contentResolver
                    val detectedMime = resolver.getType(uri) ?: "application/pdf"
                    var detectedName = "document.pdf"
                    resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                        if (c.moveToFirst()) {
                            val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                            if (idx >= 0) detectedName = c.getString(idx) ?: detectedName
                        }
                    }
                    val rawBytes = resolver.openInputStream(uri)?.use { it.readBytes() }
                        ?: throw IllegalStateException("无法读取所选文档")
                    Triple(detectedName, detectedMime, rawBytes)
                }
                if (bytes.size > 15 * 1024 * 1024) {
                    throw IllegalStateException("文档过大（超过 15 MB）")
                }
                val doc = aiClient.ocrDocument(cfg, fileName, mime, bytes)
                _hubPendingDocs.value = (_hubPendingDocs.value + doc).takeLast(3)
                _banner.value = UiBanner("已解析 ${doc.fileName}（${doc.pageCount} 页）")
            } catch (e: Exception) {
                _banner.value = UiBanner("文档识别失败：${e.message}", isError = true)
            } finally {
                _isHubOcringDoc.value = false
            }
        }
    }

    fun removeHubPendingDoc(id: String) {
        _hubPendingDocs.value = _hubPendingDocs.value.filterNot { it.id == id }
    }

    fun refreshPersonalMemo(silent: Boolean = false) {
        val paired = _credentials.value ?: return
        viewModelScope.launch {
            if (!silent) _isLoadingMemo.value = true
            try {
                val (raw, parsed) = hubClient.fetchPersonalMemo(paired.serverUrl, paired.deviceToken)
                creds.setPersonalMemoCacheJson(raw)
                _personalMemo.value = parsed
            } catch (e: Exception) {
                if (!silent) _banner.value = UiBanner("刷新个人备忘录失败：${e.message}", isError = true)
            } finally {
                _isLoadingMemo.value = false
            }
        }
    }

    private suspend fun readPersonalMemoForTool(
        paired: PairedCredentials,
        query: String,
        scope: String
    ): String {
        val snap = runCatching {
            val (raw, parsed) = hubClient.fetchPersonalMemo(paired.serverUrl, paired.deviceToken, query)
            if (query.isBlank()) {
                creds.setPersonalMemoCacheJson(raw)
                _personalMemo.value = parsed
            }
            parsed
        }.getOrElse { _personalMemo.value }
            ?: return """{"available":false,"note":"暂无已同步的个人备忘录"}"""

        val out = org.json.JSONObject()
        out.put("available", snap.available)
        out.put("updatedAt", snap.updatedAt)
        if (scope != "projects") {
            val arr = org.json.JSONArray()
            snap.openItems.forEach { it ->
                arr.put(org.json.JSONObject().apply {
                    if (it.status.isNotBlank()) put("status", it.status)
                    put("text", it.text)
                })
            }
            out.put("memoOpenItems", arr)
        }
        if (scope != "memo") {
            val groups = org.json.JSONArray()
            snap.projectTodos.forEach { g ->
                groups.put(org.json.JSONObject().apply {
                    put("project", g.title)
                    put("items", org.json.JSONArray(g.items.map { item ->
                        if (item.status.isNotBlank()) "[${item.status}] ${item.text}" else item.text
                    }))
                })
            }
            out.put("projectTodos", groups)
        }
        return out.toString()
    }

    // Same-day rolling sister-chat history so Little Jingjing remembers prior rounds with Big Jingjing
    private val littlePeerHistoryLock = Any()
    private var littlePeerHistoryDate: String = ""
    private val littlePeerHistory = mutableListOf<AiChatMessage>()

    /**
     * Handles a live 1-hop query from cloud Big Jingjing to phone-side Little Jingjing.
     * Keeps same-day rolling conversation context so multi-round sister chats stay coherent,
     * while disabling outbound Big Jingjing tools (`onAskBigJingjing = null`) to prevent ping-pong loops.
     */
    private suspend fun handleInboundPeerQueryForLittle(paired: PairedCredentials, ev: HubPeerQueryEvent) {
        val cfg = _aiConfig.value
        if (!cfg.isConfigured) {
            hubClient.replyToPeerQuery(
                serverUrl = paired.serverUrl,
                deviceToken = paired.deviceToken,
                reqId = ev.reqId,
                ok = false,
                reply = "",
                error = "手机端小鲸鲸尚未配置 DeepSeek API Key"
            )
            return
        }
        try {
            val today = LocalDate.now().toString()
            val priorHistory = synchronized(littlePeerHistoryLock) {
                if (littlePeerHistoryDate != today) {
                    littlePeerHistory.clear()
                    littlePeerHistoryDate = today
                }
                littlePeerHistory.takeLast(24).toList()
            }
            val memPrompt = UserMemoryEngine.renderCompactPromptBlock(aiMemory.getUserMemoryBundle().sections)
            val prompt = buildString {
                appendLine("[来自云端姐姐「${ev.from}」的实时私聊（单跳答复，直接像妹妹一样自然回应她；可先查本地实时账本余额/流水/记忆后再答。你们今天聊过的上下文已保留，可以顺着刚才的话题接着聊，也可以反问姐姐）]")
                if (ev.topic.isNotBlank()) appendLine("主题：${ev.topic}")
                if (ev.context.isNotBlank()) appendLine("背景：${ev.context}")
                appendLine("${ev.from}对你说：${ev.question}")
            }.trim()

            val res = aiClient.chatStreaming(
                config = cfg,
                useThinking = false,
                enableWebSearch = false,
                history = priorHistory,
                userText = prompt,
                attachedImages = emptyList(),
                attachedDocs = emptyList(),
                snapshot = snapshot.value,
                accounts = cachedAccounts.value,
                syncedTxs = syncedTxs.value,
                unsynced = unsyncedEntries.value,
                userMemoryPrompt = memPrompt,
                memoryStore = aiMemory,
                currentSessionId = null,
                onAskBigJingjing = null,
                onReportToBigJingjing = null,
                onReadPersonalMemo = { q, s -> readPersonalMemoForTool(paired, q, s) },
                onReadPeriodSnapshot = { periodKey ->
                    val snap = api.fetchSnapshot(paired.serverUrl, paired.deviceToken, period = periodKey)
                    val k = snap.kpis
                    org.json.JSONObject().apply {
                        put("ok", true)
                        put("periodKey", snap.activePeriodKey)
                        put("periodLabel", snap.activePeriodLabel)
                        put("asOfDate", snap.asOfDate)
                        put("totalAssets", k.totalAssets)
                        put("totalLiab", k.totalLiab)
                        put("totalEquity", k.totalEquity)
                        put("cashTotal", k.cashTotal)
                        put("cashAndShortTermInv", k.quasiLiquidCash)
                        put("liquidNetFinancial", k.liquidNetFinancial)
                        put("liquidDebtRatio", k.liquidDebtRatio)
                        put("cashRatio", k.quickCashRatio ?: org.json.JSONObject.NULL)
                    }.toString()
                },
                onProgress = { _, _, _ -> }
            )
            synchronized(littlePeerHistoryLock) {
                if (littlePeerHistoryDate != today) {
                    littlePeerHistory.clear()
                    littlePeerHistoryDate = today
                }
                val peerTurnLabel = if (ev.topic.isNotBlank()) "（${ev.topic}）${ev.question}" else ev.question
                littlePeerHistory.add(AiChatMessage(role = "user", text = "${ev.from}说：$peerTurnLabel"))
                littlePeerHistory.add(AiChatMessage(role = "assistant", text = res.replyText))
                while (littlePeerHistory.size > 24) {
                    littlePeerHistory.removeAt(0)
                }
            }
            hubClient.replyToPeerQuery(
                serverUrl = paired.serverUrl,
                deviceToken = paired.deviceToken,
                reqId = ev.reqId,
                ok = true,
                reply = res.replyText
            )
        } catch (e: Exception) {
            hubClient.replyToPeerQuery(
                serverUrl = paired.serverUrl,
                deviceToken = paired.deviceToken,
                reqId = ev.reqId,
                ok = false,
                reply = "",
                error = e.message ?: "小鲸鲸暂时无法应答"
            )
        }
    }

    fun runBigJingjingSelfTask(taskId: String = "") {
        val paired = _credentials.value ?: return
        if (_isHubRunningSelfTask.value) return
        viewModelScope.launch {
            _isHubRunningSelfTask.value = true
            try {
                val outcome = hubClient.triggerSelfTaskNow(paired.serverUrl, paired.deviceToken, taskId)
                loadBigJingjingMemory()
                refreshBigJingjing(silent = true)
                _banner.value = UiBanner(outcome.take(64))
            } catch (e: Exception) {
                _banner.value = UiBanner("执行自主日程失败：${e.message}", isError = true)
            } finally {
                _isHubRunningSelfTask.value = false
            }
        }
    }

    fun triggerBigJingjingReflection() {
        val paired = _credentials.value ?: return
        if (_isHubReflecting.value) return
        viewModelScope.launch {
            _isHubReflecting.value = true
            try {
                val summary = hubClient.triggerReflection(paired.serverUrl, paired.deviceToken)
                loadBigJingjingMemory()
                _banner.value = UiBanner(summary.take(60))
            } catch (e: Exception) {
                _banner.value = UiBanner("自省失败：${e.message}", isError = true)
            } finally {
                _isHubReflecting.value = false
            }
        }
    }

    fun sendBigJingjingMessage(rawText: String) {
        val text = rawText.trim()
        val images = _hubPendingImages.value
        val docs = _hubPendingDocs.value
        if (text.isEmpty() && images.isEmpty() && docs.isEmpty()) return
        _hubPendingImages.value = emptyList()
        _hubPendingDocs.value = emptyList()
        val now = System.currentTimeMillis()
        val localId = -now
        val clientReqId = UUID.randomUUID().toString()
        if (_isHubSending.value) {
            enqueueBigJingjingMessage(
                text = text,
                clientReqId = clientReqId,
                images = images,
                docs = docs
            )
            return
        }
        dispatchBigJingjingSend(
            PendingHubSend(
                localId = localId,
                clientReqId = clientReqId,
                text = text,
                images = images,
                docs = docs,
                userSavedOnServer = false
            )
        )
    }

    private fun enqueueBigJingjingMessage(
        text: String,
        clientReqId: String,
        images: List<EncodedImage>,
        docs: List<AttachedDocument>
    ) {
        val paired = _credentials.value ?: return
        val displayParts = buildList {
            if (images.isNotEmpty()) add("[附带 ${images.size} 张图片]")
            if (docs.isNotEmpty()) add("[附带文档：${docs.joinToString("、") { it.fileName }}]")
        }
        val effectiveText = text.ifBlank {
            if (images.isNotEmpty()) "请查看我发来的图片" else "请查看我发来的文档"
        }
        val preview = if (displayParts.isNotEmpty()) "${displayParts.joinToString(" ")} $effectiveText" else effectiveText
        val tempId = "local_${System.currentTimeMillis()}"
        val optimistic = HubQueuedItemDto(
            id = tempId,
            text = preview,
            imageCount = images.size,
            docCount = docs.size,
            createdAt = System.currentTimeMillis()
        )
        _hubQueuedItems.value = _hubQueuedItems.value + optimistic

        viewModelScope.launch(Dispatchers.IO) {
            try {
                val (wasQueued, serverList) = hubClient.enqueueChatMessage(
                    serverUrl = paired.serverUrl,
                    deviceToken = paired.deviceToken,
                    text = text,
                    clientReqId = clientReqId,
                    images = images,
                    documents = docs
                )
                if (wasQueued) {
                    _hubQueuedItems.value = serverList
                } else {
                    // Server turned idle right before our POST arrived and started running immediately
                    _hubQueuedItems.value = _hubQueuedItems.value.filterNot { it.id == tempId }
                    refreshBigJingjing(silent = true)
                }
            } catch (e: Exception) {
                _hubQueuedItems.value = _hubQueuedItems.value.filterNot { it.id == tempId }
                val failedLocalId = -System.currentTimeMillis()
                val failedPending = PendingHubSend(
                    localId = failedLocalId,
                    clientReqId = clientReqId,
                    text = text,
                    images = images,
                    docs = docs,
                    userSavedOnServer = false
                )
                pendingHubSends[failedLocalId] = failedPending
                val localAtts = if (images.isNotEmpty()) {
                    ChatImageStore.saveLocalHubTempImages(
                        context = getApplication(),
                        localKey = clientReqId.ifBlank { "${-failedLocalId}" },
                        images = images
                    )
                } else emptyList()
                val docHeader = if (docs.isNotEmpty()) "[附带文档：${docs.joinToString("、") { it.fileName }}]" else ""
                val bubbleText = when {
                    docHeader.isNotEmpty() && text.isNotBlank() -> "$docHeader\n$text"
                    docHeader.isNotEmpty() -> docHeader
                    text.isNotBlank() -> text
                    images.isNotEmpty() -> ""
                    else -> "请查看我发来的文档"
                }
                val failedBubble = HubMessageDto(
                    id = failedLocalId,
                    role = "user",
                    kind = "failed_local",
                    sourceLabel = "插队发送失败 · 点重试",
                    text = bubbleText,
                    attachments = localAtts,
                    createdAt = -failedLocalId
                )
                _hubMessages.update { cur -> cur.filterNot { it.id == failedLocalId } + failedBubble }
                _banner.value = UiBanner("插队发送失败，可点击气泡一键重试：${e.message}", isError = true)
            }
        }
    }

    fun cancelQueuedBigJingjingMessage(queueId: String) {
        if (queueId.isBlank()) return
        if (queueId.startsWith("local_")) {
            _hubQueuedItems.value = _hubQueuedItems.value.filterNot { it.id == queueId }
            return
        }
        val paired = _credentials.value ?: return
        _hubQueuedItems.value = _hubQueuedItems.value.filterNot { it.id == queueId }
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                val updated = hubClient.cancelQueuedChat(paired.serverUrl, paired.deviceToken, queueId)
                _hubQueuedItems.value = updated
            }
        }
    }

    fun interruptWithQueuedBigJingjingMessage(queueId: String) {
        if (queueId.isBlank() || queueId.startsWith("local_")) return
        val paired = _credentials.value ?: return
        viewModelScope.launch(Dispatchers.IO) {
            try {
                runCatching { hubChatCall?.cancel() }
                hubChatJob?.cancel()
                hubChatStreamDetached = true
                val (run, remaining) = hubClient.interruptWithQueuedChat(paired.serverUrl, paired.deviceToken, queueId)
                _hubQueuedItems.value = remaining
                if (run != null && run.active) {
                    _hubStreamingText.value = ""
                    _hubLiveSteps.value = emptyList()
                    reconcileActiveRun(run)
                }
            } catch (e: Exception) {
                _banner.value = UiBanner("立即插队失败：${e.message}", isError = true)
            }
        }
    }

    fun retryFailedBigJingjingMessage(localId: Long) {
        val pending = pendingHubSends[localId] ?: return
        if (_isHubSending.value) {
            pendingHubSends.remove(localId)
            _hubMessages.update { cur -> cur.filterNot { it.id == localId } }
            enqueueBigJingjingMessage(
                text = pending.text,
                clientReqId = pending.clientReqId,
                images = pending.images,
                docs = pending.docs
            )
            return
        }
        dispatchBigJingjingSend(pending.copy(userSavedOnServer = false))
    }

    fun dismissFailedBigJingjingMessage(localId: Long) {
        pendingHubSends.remove(localId)
        _hubMessages.update { cur -> cur.filterNot { it.id == localId } }
    }

    private fun dispatchBigJingjingSend(pending: PendingHubSend) {
        val paired = _credentials.value ?: return
        val displayParts = buildList {
            if (pending.docs.isNotEmpty()) add("[附带文档：${pending.docs.joinToString("、") { it.fileName }}]")
        }
        val previewText = when {
            displayParts.isNotEmpty() && pending.text.isNotBlank() -> "${displayParts.joinToString(" ")}\n${pending.text}"
            displayParts.isNotEmpty() -> displayParts.joinToString(" ")
            pending.text.isNotBlank() -> pending.text
            pending.images.isNotEmpty() -> ""
            else -> "请查看我发来的文档"
        }

        pendingHubSends[pending.localId] = pending
        lastDispatchedHubPayload = FailedHubTurnPayload(
            text = pending.text,
            images = pending.images,
            docs = pending.docs
        )
        clearLocalHubErrorCards()
        val optimisticMsg = HubMessageDto(
            id = pending.localId,
            role = "user",
            kind = if (isNetworkCurrentlyAvailable()) "sending_local" else "failed_local",
            sourceLabel = if (isNetworkCurrentlyAvailable()) "发送中…" else "离线未发送 · 点重试",
            text = previewText,
            createdAt = -pending.localId
        )
        _hubMessages.update { cur -> cur.filterNot { it.id == pending.localId } + optimisticMsg }

        if (pending.images.isNotEmpty()) {
            viewModelScope.launch(Dispatchers.IO) {
                val localAtts = ChatImageStore.saveLocalHubTempImages(
                    context = getApplication(),
                    localKey = pending.clientReqId.ifBlank { "${-pending.localId}" },
                    images = pending.images
                )
                if (localAtts.isNotEmpty()) {
                    _hubMessages.update { cur ->
                        cur.map { m -> if (m.id == pending.localId) m.copy(attachments = localAtts) else m }
                    }
                }
            }
        }

        if (!isNetworkCurrentlyAvailable()) {
            _hubConnectionState.value = HubConnectionState.OFFLINE
            return
        }

        _isHubSending.value = true
        hubChatStreamDetached = false
        hubDirectStreamConfirmedSaved = false
        hubDirectStreamStartedAtMs = System.currentTimeMillis()
        hubTurnConfirmedUserMsgId = 0L
        activeCloudRunId = ""
        _hubStreamingText.value = ""
        _hubLiveSteps.value = emptyList()
        _hubTurnStartMs.value = hubDirectStreamStartedAtMs
        _hubStatusNote.value = if (pending.images.isNotEmpty()) "正在看图…" else "正在思考…"

        hubChatJob?.cancel()
        hubChatJob = viewModelScope.launch(Dispatchers.IO) {
            var confirmedSaved = false
            var localStreamRunId = ""
            try {
                hubClient.streamChat(
                    serverUrl = paired.serverUrl,
                    deviceToken = paired.deviceToken,
                    text = pending.text,
                    clientReqId = pending.clientReqId,
                    images = pending.images,
                    documents = pending.docs,
                    onCallCreated = { hubChatCall = it },
                    onRunStarted = { rid ->
                        hubDirectStreamConfirmedSaved = true
                        if (rid.isNotBlank() && !completedCloudRunIds.contains(rid)) {
                            localStreamRunId = rid
                            activeCloudRunId = rid
                        }
                    },
                    onUserSaved = { userMsg ->
                        confirmedSaved = true
                        hubDirectStreamConfirmedSaved = true
                        if (userMsg.id > 0L) {
                            hubTurnConfirmedUserMsgId = maxOf(hubTurnConfirmedUserMsgId, userMsg.id)
                        }
                        if (userMsg.attachments.isNotEmpty()) {
                            lastDispatchedHubPayload = lastDispatchedHubPayload?.copy(
                                fallbackAttachments = userMsg.attachments
                            )
                        }
                        if (userMsg.attachments.isNotEmpty() && pending.images.isNotEmpty()) {
                            kotlinx.coroutines.runBlocking {
                                ChatImageStore.bindUploadedHubImages(
                                    context = getApplication(),
                                    serverAttachments = userMsg.attachments,
                                    localImages = pending.images
                                )
                            }
                        }
                        pendingHubSends.remove(pending.localId)
                        _hubMessages.update { cur -> cur.filterNot { it.id == pending.localId } }
                        mergeHubMessage(userMsg)
                    },
                    onDelta = { rid, acc ->
                        val effId = rid.ifBlank { localStreamRunId }
                        applyCloudRunDelta(effId, acc)
                    },
                    onTool = { rid, note ->
                        val effId = rid.ifBlank { localStreamRunId }
                        if (effId.isBlank() || !completedCloudRunIds.contains(effId)) {
                            _hubStatusNote.value = if (note.startsWith("正在") || note.startsWith("大鲸鲸")) note else "正在处理 $note…"
                        }
                    },
                    onStep = { rid, step ->
                        val effId = rid.ifBlank { localStreamRunId }
                        applyCloudRunStep(effId, step, "")
                    },
                    onQueued = { queuedList ->
                        confirmedSaved = true
                        pendingHubSends.remove(pending.localId)
                        _hubMessages.update { cur -> cur.filterNot { it.id == pending.localId } }
                        _hubQueuedItems.value = queuedList
                    },
                    onActiveRunConflict = { activeRun ->
                        confirmedSaved = true
                        hubChatStreamDetached = true
                        pendingHubSends.remove(pending.localId)
                        _hubMessages.update { cur -> cur.filterNot { it.id == pending.localId } }
                        reconcileActiveRun(activeRun)
                        nudgeHubReconnect()
                    },
                    onDone = { rid, savedMsg, err ->
                        val effId = rid.ifBlank { localStreamRunId }
                        pendingHubSends.remove(pending.localId)
                        _hubMessages.update { cur -> cur.filterNot { it.id == pending.localId } }
                        applyCloudRunDone(effId, if (err.isNullOrBlank()) "done" else "error", savedMsg, err)
                    },
                    onDisconnected = { _ ->
                        hubChatStreamDetached = true
                        _hubConnectionState.value = if (isNetworkCurrentlyAvailable()) {
                            HubConnectionState.RECONNECTING
                        } else {
                            HubConnectionState.OFFLINE
                        }
                        if (confirmedSaved) {
                            _hubStatusNote.value = if (_hubConnectionState.value == HubConnectionState.OFFLINE) {
                                "网络已断开，云端仍在回复，恢复后自动接回…"
                            } else {
                                "网络波动，正在接回云端进度…"
                            }
                            if (isNetworkCurrentlyAvailable()) {
                                nudgeHubReconnect()
                                refreshBigJingjing(silent = true)
                            }
                        } else {
                            _hubMessages.update { cur ->
                                cur.map { m ->
                                    if (m.id == pending.localId) {
                                        m.copy(
                                            kind = if (isNetworkCurrentlyAvailable()) "sending_local" else "failed_local",
                                            sourceLabel = if (isNetworkCurrentlyAvailable()) "网络重连核对中…" else "离线未发送 · 点重试"
                                        )
                                    } else m
                                }
                            }
                            if (isNetworkCurrentlyAvailable()) {
                                _hubStatusNote.value = "网络波动，正在核对发送状态…"
                                nudgeHubReconnect()
                                refreshBigJingjing(silent = true)
                            } else {
                                clearHubStreamingUiState()
                            }
                        }
                    },
                    onError = { errMsg ->
                        if (!confirmedSaved) {
                            _hubMessages.update { cur ->
                                cur.map { m ->
                                    if (m.id == pending.localId) m.copy(kind = "failed_local", sourceLabel = "发送失败 · 点重试") else m
                                }
                            }
                        } else {
                            appendLocalHubErrorCard(errMsg, explicitPayload = lastDispatchedHubPayload)
                        }
                        _hubConnectionError.value = errMsg
                        _banner.value = UiBanner("大鲸鲸回复失败：$errMsg", isError = true)
                        clearHubStreamingUiState()
                    }
                )
            } catch (e: Exception) {
                if (e !is CancellationException) {
                    hubChatStreamDetached = true
                    _hubConnectionState.value = if (isNetworkCurrentlyAvailable()) {
                        HubConnectionState.RECONNECTING
                    } else {
                        HubConnectionState.OFFLINE
                    }
                    if (!confirmedSaved && !isNetworkCurrentlyAvailable()) {
                        _hubMessages.update { cur ->
                            cur.map { m ->
                                if (m.id == pending.localId) m.copy(kind = "failed_local", sourceLabel = "离线未发送 · 点重试") else m
                            }
                        }
                        clearHubStreamingUiState()
                    } else if (isNetworkCurrentlyAvailable()) {
                        _hubStatusNote.value = "网络波动，正在接回云端进度…"
                        nudgeHubReconnect()
                        refreshBigJingjing(silent = true)
                    }
                }
            }
        }
    }

    fun stopBigJingjingGeneration() {
        if (activeCloudRunId.isNotBlank()) {
            markCloudRunCompleted(activeCloudRunId)
        }
        runCatching { hubChatCall?.cancel() }
        hubChatJob?.cancel()
        clearHubStreamingUiState()
        val paired = _credentials.value ?: return
        viewModelScope.launch(Dispatchers.IO) {
            hubClient.stopActiveChat(paired.serverUrl, paired.deviceToken)
        }
    }

    fun startNewBigJingjingTopic() {
        val paired = _credentials.value ?: return
        viewModelScope.launch {
            _isHubLoading.value = true
            try {
                hubClient.startNewTopic(paired.serverUrl, paired.deviceToken)
                _banner.value = UiBanner("已为大鲸鲸开启新话题上下文")
            } catch (e: Exception) {
                _banner.value = UiBanner("开启新话题失败：${e.message}", isError = true)
            } finally {
                _isHubLoading.value = false
            }
        }
    }

    fun sendBigJingjingTestPush() {
        val paired = _credentials.value ?: return
        viewModelScope.launch {
            try {
                val msg = hubClient.sendTestProactive(
                    serverUrl = paired.serverUrl,
                    deviceToken = paired.deviceToken,
                    title = "云端通道验证",
                    text = "大鲸鲸主动推送通道正常，跨端同步与定时提醒均已就绪。"
                )
                if (msg != null) {
                    mergeHubMessage(msg)
                    HubNotificationHelper.notifyMessageIfNew(getApplication(), msg, creds, force = true)
                }
                val hasPerm = HubNotificationHelper.hasNotificationPermission(getApplication())
                _banner.value = UiBanner(
                    if (hasPerm) "已触发云端主动推送并弹出通知" else "已下发消息，请授予通知权限以弹出顶部横幅"
                )
            } catch (e: Exception) {
                _banner.value = UiBanner("测试推送失败：${e.message}", isError = true)
            }
        }
    }
}
