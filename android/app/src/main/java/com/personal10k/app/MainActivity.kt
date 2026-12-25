package com.personal10k.app

import android.content.Intent
import android.graphics.Color as AndroidColor
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountTree
import androidx.compose.material.icons.rounded.AddCircleOutline
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.personal10k.app.data.ai.HubNotificationHelper
import com.personal10k.app.ui.MainViewModel
import com.personal10k.app.ui.components.BigJingjingPetAvatar
import com.personal10k.app.ui.components.JingjingPetAvatar
import com.personal10k.app.ui.components.JingjingState
import com.personal10k.app.ui.pairing.PairingScreen
import com.personal10k.app.ui.screens.AccountOrderScreen
import com.personal10k.app.ui.screens.AiChatScreen
import com.personal10k.app.ui.screens.AiHistoryMemorySheet
import com.personal10k.app.ui.screens.AiSettingsScreen
import com.personal10k.app.ui.screens.BigJingjingChatScreen
import com.personal10k.app.ui.screens.BigJingjingHubScreen
import com.personal10k.app.ui.screens.BriefScreen
import com.personal10k.app.ui.screens.LedgerScreen
import com.personal10k.app.ui.screens.PersonalMemoScreen
import com.personal10k.app.ui.screens.RecordScreen
import com.personal10k.app.ui.screens.SettingsScreen
import androidx.annotation.DrawableRes
import com.personal10k.app.ui.theme.LocalP10kPalette
import com.personal10k.app.ui.theme.Personal10KTheme
import com.personal10k.app.ui.theme.SolarIcon
import com.personal10k.app.ui.theme.resolveIsDark
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val vm: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleIncomingShareIntent(intent)
        setContent {
            val themeMode by vm.themeMode.collectAsState()
            val isDark = resolveIsDark(themeMode)

            // Keep system status bar & navigation bar icon contrast crisp across light/dark transitions
            DisposableEffect(isDark) {
                enableEdgeToEdge(
                    statusBarStyle = if (isDark) {
                        SystemBarStyle.dark(AndroidColor.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
                    },
                    navigationBarStyle = if (isDark) {
                        SystemBarStyle.dark(AndroidColor.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
                    }
                )
                onDispose {}
            }

            Personal10KTheme(themeMode = themeMode) {
                Personal10KAppRoot(vm = vm)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        vm.onAppForegrounded()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingShareIntent(intent)
    }

    private fun handleIncomingShareIntent(incoming: Intent?) {
        if (incoming == null) return
        if (incoming.getBooleanExtra(HubNotificationHelper.EXTRA_OPEN_BIG_JINGJING, false)) {
            incoming.removeExtra(HubNotificationHelper.EXTRA_OPEN_BIG_JINGJING)
            vm.openBigJingjingFromNotification()
            return
        }
        val uris = mutableListOf<Uri>()
        when (incoming.action) {
            Intent.ACTION_SEND -> {
                if (incoming.type?.startsWith("image/") == true) {
                    val u = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        incoming.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
                    } else {
                        @Suppress("DEPRECATION")
                        incoming.getParcelableExtra(Intent.EXTRA_STREAM)
                    }
                    if (u != null) uris.add(u)
                }
            }
            Intent.ACTION_SEND_MULTIPLE -> {
                if (incoming.type?.startsWith("image/") == true) {
                    val list = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        incoming.getParcelableArrayListExtra(Intent.EXTRA_STREAM, Uri::class.java)
                    } else {
                        @Suppress("DEPRECATION")
                        incoming.getParcelableArrayListExtra(Intent.EXTRA_STREAM)
                    }
                    if (list != null) uris.addAll(list)
                }
            }
        }
        if (uris.isNotEmpty()) {
            vm.receiveSharedImages(uris)
        }
    }
}

private data class NavTab(val label: String, @DrawableRes val iconRes: Int, val showDot: Boolean = false)

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Personal10KAppRoot(vm: MainViewModel) {
    val credentials by vm.credentials.collectAsState()
    val isPairing by vm.isPairing.collectAsState()
    val pairingError by vm.pairingError.collectAsState()
    val banner by vm.banner.collectAsState()

    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    LaunchedEffect(banner?.id) {
        val b = banner ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(b.message)
        vm.clearBanner()
    }

    if (credentials == null) {
        Scaffold(
            snackbarHost = { SnackbarHost(snackbarHostState) }
        ) { innerPadding ->
            Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
                PairingScreen(
                    isPairing = isPairing,
                    errorText = pairingError,
                    onPairByPassword = vm::pairByPassword,
                    onPairByQr = vm::pairByQr,
                    onClearError = vm::clearPairingError
                )
            }
        }
        return
    }

    val palette = LocalP10kPalette.current
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val unsynced by vm.unsyncedEntries.collectAsState()
    val accounts by vm.cachedAccounts.collectAsState()
    val syncedTxs by vm.syncedTxs.collectAsState()
    val snapshot by vm.snapshot.collectAsState()
    val isSyncing by vm.isSyncing.collectAsState()
    val lastSyncTime by vm.lastSyncTime.collectAsState()
    val authExpired by vm.authExpired.collectAsState()
    val themeMode by vm.themeMode.collectAsState()
    val plainTerm by vm.plainTerm.collectAsState()
    val masked by vm.masked.collectAsState()
    val accountOrder by vm.accountOrder.collectAsState()
    val isMutating by vm.isMutating.collectAsState()
    val aiConfig by vm.aiConfig.collectAsState()
    val activeAiSessionId by vm.activeAiSessionId.collectAsState()
    val aiSessions by vm.aiSessions.collectAsState()
    val aiPastTimelineBlocks by vm.aiPastTimelineBlocks.collectAsState()
    val aiScrollTarget by vm.aiScrollTarget.collectAsState()
    val aiSearchHits by vm.aiSearchHits.collectAsState()
    val userMemory by vm.userMemory.collectAsState()
    val userMemorySnapshots by vm.userMemorySnapshots.collectAsState()
    val aiFacts by vm.aiFacts.collectAsState()
    val aiWikiPages by vm.aiWikiPages.collectAsState()
    val distillingSessionId by vm.distillingSessionId.collectAsState()
    val isSyncingAiMemory by vm.isSyncingAiMemory.collectAsState()
    val aiMessages by vm.aiMessages.collectAsState()
    val aiPendingImages by vm.aiPendingImages.collectAsState()
    val aiPendingDocs by vm.aiPendingDocs.collectAsState()
    val isOcringDoc by vm.isOcringDoc.collectAsState()
    val isAiSending by vm.isAiSending.collectAsState()
    val isTestingAiConfig by vm.isTestingAiConfig.collectAsState()
    val aiConfigTestResult by vm.aiConfigTestResult.collectAsState()
    val isTestingAmapConfig by vm.isTestingAmapConfig.collectAsState()
    val amapConfigTestResult by vm.amapConfigTestResult.collectAsState()
    val aiBalance by vm.aiBalance.collectAsState()
    val isFetchingAiBalance by vm.isFetchingAiBalance.collectAsState()
    val aiBalanceError by vm.aiBalanceError.collectAsState()
    val aiCelebrateNonce by vm.aiCelebrateNonce.collectAsState()
    val aiUseReasoner by vm.aiUseReasoner.collectAsState()
    val aiWebSearch by vm.aiWebSearch.collectAsState()
    val isRecordingVoice by vm.isRecordingVoice.collectAsState()
    val isTranscribingVoice by vm.isTranscribingVoice.collectAsState()
    val speakingMessageId by vm.speakingMessageId.collectAsState()
    val loadingTtsMessageId by vm.loadingTtsMessageId.collectAsState()
    val openAiRequested by vm.openAiRequested.collectAsState()
    val activeChatPersona by vm.activeChatPersona.collectAsState()
    val hubMessages by vm.hubMessages.collectAsState()
    val hubStreamingText by vm.hubStreamingText.collectAsState()
    val hubStatusNote by vm.hubStatusNote.collectAsState()
    val hubLiveSteps by vm.hubLiveSteps.collectAsState()
    val hubTurnStartMs by vm.hubTurnStartMs.collectAsState()
    val isHubSending by vm.isHubSending.collectAsState()
    val hubConnectionState by vm.hubConnectionState.collectAsState()
    val hubConnectionError by vm.hubConnectionError.collectAsState()
    val hubProactiveMessages by vm.hubProactiveMessages.collectAsState()
    val isHubLoadingProactive by vm.isHubLoadingProactive.collectAsState()
    val hubHasMoreHistory by vm.hubHasMoreHistory.collectAsState()
    val isHubLoadingOlder by vm.isHubLoadingOlder.collectAsState()
    val hubScrollTargetId by vm.hubScrollTargetId.collectAsState()
    val hubQueuedItems by vm.hubQueuedItems.collectAsState()
    val isHubLoading by vm.isHubLoading.collectAsState()
    val hubHealth by vm.hubHealth.collectAsState()
    val hubMemorySnapshot by vm.hubMemorySnapshot.collectAsState()
    val hubUnreadCount by vm.hubUnreadCount.collectAsState()
    val hubRealtimeBgEnabled by vm.hubRealtimeBgEnabled.collectAsState()
    val hubPendingImages by vm.hubPendingImages.collectAsState()
    val hubPendingDocs by vm.hubPendingDocs.collectAsState()
    val isHubOcringDoc by vm.isHubOcringDoc.collectAsState()
    val isHubReflecting by vm.isHubReflecting.collectAsState()
    val isHubRunningSelfTask by vm.isHubRunningSelfTask.collectAsState()
    val personalMemo by vm.personalMemo.collectAsState()
    val isLoadingMemo by vm.isLoadingMemo.collectAsState()
    val updateState by vm.updateState.collectAsState()

    var currentTab by remember { mutableIntStateOf(0) }
    var showAccountOrderScreen by remember { mutableStateOf(false) }
    var showAiScreen by remember { mutableStateOf(false) }
    var showAiSettingsScreen by remember { mutableStateOf(false) }
    var showLittleMemoryScreen by remember { mutableStateOf(false) }
    var showBigHubScreen by remember { mutableStateOf(false) }
    var bigHubInitialTab by remember { mutableStateOf("proactive") }
    var showPersonalMemoScreen by remember { mutableStateOf(false) }

    LaunchedEffect(openAiRequested) {
        if (openAiRequested) {
            showAiScreen = true
            vm.consumeOpenAiRequest()
        }
    }

    if (showAiSettingsScreen) {
        BackHandler {
            vm.clearAiConfigTestResult()
            showAiSettingsScreen = false
        }
        Box(modifier = Modifier.fillMaxSize()) {
            AiSettingsScreen(
                initial = aiConfig,
                isTesting = isTestingAiConfig,
                testResult = aiConfigTestResult,
                isTestingAmap = isTestingAmapConfig,
                amapTestResult = amapConfigTestResult,
                balance = aiBalance,
                isFetchingBalance = isFetchingAiBalance,
                balanceError = aiBalanceError,
                onRefreshBalance = vm::fetchAiBalance,
                onTest = vm::testAiConfig,
                onTestAmap = vm::testAmapConfig,
                onSave = {
                    vm.saveAiConfig(it)
                    vm.clearAiConfigTestResult()
                },
                onBack = {
                    vm.clearAiConfigTestResult()
                    showAiSettingsScreen = false
                }
            )
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding()
            )
        }
        return
    }

    if (showAccountOrderScreen) {
        BackHandler { showAccountOrderScreen = false }
        Box(modifier = Modifier.fillMaxSize()) {
            AccountOrderScreen(
                accounts = accounts,
                accountOrder = accountOrder,
                masked = masked,
                onSaveOrder = vm::updateAccountOrder,
                onResetOrder = vm::resetAccountOrder,
                onBack = { showAccountOrderScreen = false }
            )
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding()
            )
        }
        return
    }

    if (showLittleMemoryScreen) {
        BackHandler { showLittleMemoryScreen = false }
        Box(modifier = Modifier.fillMaxSize()) {
            AiHistoryMemorySheet(
                activeSessionId = activeAiSessionId,
                sessions = aiSessions,
                searchHits = aiSearchHits,
                userMemory = userMemory,
                snapshots = userMemorySnapshots,
                facts = aiFacts,
                wikiPages = aiWikiPages,
                distillingSessionId = distillingSessionId,
                isSyncing = isSyncingAiMemory,
                onSearch = vm::searchAiHistory,
                onNewChat = {
                    vm.startNewAiChat()
                    showLittleMemoryScreen = false
                },
                onJumpToMessage = { sid, mid ->
                    vm.jumpToAiTarget(sid, mid)
                    showLittleMemoryScreen = false
                },
                onDistillSession = vm::distillAiSession,
                onDeleteSession = vm::deleteAiSession,
                onAddManualMemory = vm::addManualMemory,
                onRemoveManualMemory = vm::removeManualMemory,
                onRollbackMemory = vm::rollbackUserMemory,
                onAddManualFact = vm::addManualFact,
                onDeleteFact = vm::deleteFact,
                onSaveWikiPage = vm::saveWikiPage,
                onDeleteWikiPage = vm::deleteWikiPage,
                onSyncNow = { vm.syncAiMemoryNow(silent = false) },
                onBuildExportText = vm::buildAiMemoryExportText,
                onDismiss = { showLittleMemoryScreen = false }
            )
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding()
            )
        }
        return
    }

    if (showPersonalMemoScreen) {
        BackHandler { showPersonalMemoScreen = false }
        Box(modifier = Modifier.fillMaxSize()) {
            PersonalMemoScreen(
                snapshot = personalMemo,
                isLoading = isLoadingMemo,
                onRefresh = { vm.refreshPersonalMemo(silent = false) },
                onBack = { showPersonalMemoScreen = false }
            )
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding()
            )
        }
        return
    }

    if (showBigHubScreen) {
        BackHandler { showBigHubScreen = false }
        Box(modifier = Modifier.fillMaxSize()) {
            BigJingjingHubScreen(
                health = hubHealth,
                memorySnapshot = hubMemorySnapshot,
                proactiveMessages = hubProactiveMessages,
                unreadProactiveCount = hubUnreadCount,
                isLoadingProactive = isHubLoadingProactive,
                realtimeBgEnabled = hubRealtimeBgEnabled,
                initialTab = bigHubInitialTab,
                isLoading = isHubLoading,
                isReflecting = isHubReflecting,
                isRunningSelfTask = isHubRunningSelfTask,
                onRefresh = {
                    vm.refreshBigJingjing(silent = false)
                    vm.loadBigJingjingMemory()
                    vm.loadBigJingjingProactive()
                },
                onLoadProactive = { vm.loadBigJingjingProactive() },
                onMarkProactiveRead = vm::markProactiveMessageRead,
                onMarkAllProactiveRead = vm::markAllProactiveRead,
                onJumpToProactiveInChat = { msgId ->
                    showBigHubScreen = false
                    showAiScreen = true
                    vm.switchChatPersona("big", showToast = false)
                    vm.jumpToHubMessage(msgId)
                },
                onToggleRealtimeBg = vm::setHubRealtimeBgEnabled,
                onCancelReminder = vm::cancelBigJingjingReminder,
                onTriggerReflect = vm::triggerBigJingjingReflection,
                onRunSelfTask = vm::runBigJingjingSelfTask,
                onSendTestPush = vm::sendBigJingjingTestPush,
                onSwitchToLittle = {
                    showBigHubScreen = false
                    vm.switchChatPersona("little")
                },
                onBack = { showBigHubScreen = false }
            )
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding()
            )
        }
        return
    }

    if (showAiScreen) {
        DisposableEffect(activeChatPersona) {
            vm.setViewingBigJingjing(activeChatPersona == "big")
            onDispose { vm.setViewingBigJingjing(false) }
        }
        BackHandler {
            vm.onLeaveAiChat()
            vm.setViewingBigJingjing(false)
            showAiScreen = false
        }
        Box(modifier = Modifier.fillMaxSize()) {
            Crossfade(
                targetState = activeChatPersona,
                animationSpec = tween(180),
                label = "personaSwitch"
            ) { persona ->
                if (persona == "big") {
                    BigJingjingChatScreen(
                        messages = hubMessages,
                        streamingText = hubStreamingText,
                        statusNote = hubStatusNote,
                        liveSteps = hubLiveSteps,
                        turnStartMs = hubTurnStartMs,
                        pendingImages = hubPendingImages,
                        pendingDocs = hubPendingDocs,
                        isOcringDoc = isHubOcringDoc,
                        isSending = isHubSending,
                        isLoading = isHubLoading,
                        connectionState = hubConnectionState,
                        connectionError = hubConnectionError,
                        unreadProactiveCount = hubUnreadCount,
                        hasMoreHistory = hubHasMoreHistory,
                        isLoadingOlder = isHubLoadingOlder,
                        scrollTargetId = hubScrollTargetId,
                        queuedItems = hubQueuedItems,
                        isRecordingVoice = isRecordingVoice,
                        isTranscribingVoice = isTranscribingVoice,
                        onAttachUris = vm::attachHubImages,
                        onRemovePendingImage = vm::removeHubPendingImage,
                        onAttachDocument = vm::attachHubDocument,
                        onRemovePendingDoc = vm::removeHubPendingDoc,
                        onStartVoice = vm::startVoiceRecording,
                        onStopVoiceAndSend = vm::stopVoiceRecordingAndSendToBig,
                        onCancelVoice = vm::cancelVoiceRecording,
                        onSend = vm::sendBigJingjingMessage,
                        onStop = vm::stopBigJingjingGeneration,
                        onCancelQueued = vm::cancelQueuedBigJingjingMessage,
                        onInterruptQueued = vm::interruptWithQueuedBigJingjingMessage,
                        onRetryFailed = vm::retryFailedBigJingjingMessage,
                        onDismissFailed = vm::dismissFailedBigJingjingMessage,
                        onRetryError = vm::retryBigJingjingError,
                        onDismissError = vm::dismissBigJingjingError,
                        onReconnectNow = vm::reconnectBigJingjingNow,
                        onLoadOlder = vm::loadOlderBigJingjingMessages,
                        onClearScrollTarget = vm::clearHubScrollTarget,
                        onOpenProactiveInbox = {
                            bigHubInitialTab = "proactive"
                            vm.loadBigJingjingProactive()
                            vm.loadBigJingjingMemory()
                            showBigHubScreen = true
                        },
                        onMarkProactiveRead = vm::markProactiveMessageRead,
                        onResolveAttachment = vm::resolveHubAttachmentPath,
                        onNewTopic = vm::startNewBigJingjingTopic,
                        onSendTestPush = vm::sendBigJingjingTestPush,
                        onOpenUrl = { url ->
                            runCatching {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                            }
                        },
                        onOpenHubPage = {
                            bigHubInitialTab = if (hubUnreadCount > 0) "proactive" else "memory"
                            vm.loadBigJingjingMemory()
                            vm.loadBigJingjingProactive()
                            showBigHubScreen = true
                        },
                        onSwitchToLittle = { vm.switchChatPersona("little") },
                        onBack = {
                            vm.setViewingBigJingjing(false)
                            showAiScreen = false
                        }
                    )
                } else {
                    AiChatScreen(
                        aiConfig = aiConfig,
                        activeSessionId = activeAiSessionId,
                        sessions = aiSessions,
                        pastTimelineBlocks = aiPastTimelineBlocks,
                        scrollTarget = aiScrollTarget,
                        searchHits = aiSearchHits,
                        userMemory = userMemory,
                        memorySnapshots = userMemorySnapshots,
                        facts = aiFacts,
                        wikiPages = aiWikiPages,
                        distillingSessionId = distillingSessionId,
                        isSyncingMemory = isSyncingAiMemory,
                        messages = aiMessages,
                        pendingImages = aiPendingImages,
                        pendingDocs = aiPendingDocs,
                        isOcringDoc = isOcringDoc,
                        isSending = isAiSending,
                        celebrateNonce = aiCelebrateNonce,
                        useReasoner = aiUseReasoner,
                        webSearchEnabled = aiWebSearch,
                        isRecordingVoice = isRecordingVoice,
                        isTranscribingVoice = isTranscribingVoice,
                        speakingMessageId = speakingMessageId,
                        loadingTtsMessageId = loadingTtsMessageId,
                        accounts = accounts,
                        accountOrder = accountOrder,
                        masked = masked,
                        onToggleReasoner = vm::toggleAiReasoner,
                        onToggleWebSearch = vm::toggleAiWebSearch,
                        onOpenAiSettings = { showAiSettingsScreen = true },
                        onAttachUris = vm::attachAiImages,
                        onRemovePendingImage = vm::removeAiPendingImage,
                        onAttachDocument = vm::attachAiDocument,
                        onRemovePendingDoc = vm::removeAiPendingDoc,
                        onStartVoice = vm::startVoiceRecording,
                        onStopVoiceAndSend = vm::stopVoiceRecordingAndSend,
                        onCancelVoice = vm::cancelVoiceRecording,
                        onToggleSpeak = vm::toggleSpeakMessage,
                        onSend = vm::sendAiMessage,
                        onStopGeneration = vm::stopAiGeneration,
                        onRetryError = vm::retryAiMessage,
                        onUpdateDraft = vm::updateAiDraft,
                        onDismissDraft = vm::dismissAiDraft,
                        onCommitDraft = vm::commitAiDraft,
                        onCommitAllDrafts = vm::commitAllAiDrafts,
                        onDraftCardRendered = vm::recordAiDraftCardRendered,
                        onNewChat = vm::startNewAiChat,
                        onJumpToMessage = vm::jumpToAiTarget,
                        onClearScrollTarget = vm::clearAiScrollTarget,
                        onDistillSession = vm::distillAiSession,
                        onDeleteSession = vm::deleteAiSession,
                        onSearchHistory = vm::searchAiHistory,
                        onAddManualMemory = vm::addManualMemory,
                        onRemoveManualMemory = vm::removeManualMemory,
                        onRollbackMemory = vm::rollbackUserMemory,
                        onAddManualFact = vm::addManualFact,
                        onDeleteFact = vm::deleteFact,
                        onSaveWikiPage = vm::saveWikiPage,
                        onDeleteWikiPage = vm::deleteWikiPage,
                        onSyncMemoryNow = { vm.syncAiMemoryNow(silent = false) },
                        onBuildExportText = vm::buildAiMemoryExportText,
                        onOpenMemoryScreen = { showLittleMemoryScreen = true },
                        onSwitchToBig = { vm.switchChatPersona("big") },
                        onBack = {
                            vm.onLeaveAiChat()
                            showAiScreen = false
                        }
                    )
                }
            }
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 64.dp)
            )
        }
        return
    }
    val tabs = listOf(
        NavTab(if (plainTerm) "家底" else "财报", R.drawable.ic_solar_nav_brief),
        NavTab("记一笔", R.drawable.ic_solar_nav_record),
        NavTab("流水", R.drawable.ic_solar_nav_ledger, showDot = unsynced.isNotEmpty()),
        NavTab("设置", R.drawable.ic_solar_nav_settings, showDot = updateState.hasUpdate || authExpired)
    )

    val topTitle = when (currentTab) {
        0 -> if (plainTerm) "我的家底" else "个人财报"
        1 -> "记一笔"
        2 -> "账本流水"
        else -> "设置"
    }

    Scaffold(
        containerColor = palette.canvas,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            // Uncrowded authentic iOS Navigation Header (max 2 subtle trailing controls)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(palette.canvas)
                    .statusBarsPadding()
                    .padding(horizontal = 18.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.brand_avatar),
                        contentDescription = "个人备忘",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                showPersonalMemoScreen = true
                            }
                    )
                    Text(
                        text = topTitle,
                        style = MaterialTheme.typography.headlineSmall,
                        fontSize = 22.sp,
                        color = palette.ink,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (authExpired || unsynced.isNotEmpty() || isSyncing) {
                        val (statusText, statusColor, statusBg) = when {
                            authExpired -> Triple("需重绑", palette.negative, palette.negative.copy(alpha = 0.12f))
                            isSyncing -> Triple("同步中", palette.accent, palette.accentSoft)
                            else -> Triple("待传${unsynced.size}", palette.warn, palette.warn.copy(alpha = 0.14f))
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(statusBg)
                                .clickable { vm.syncNow(silent = false) }
                                .padding(horizontal = 7.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = statusText,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = statusColor,
                                maxLines = 1
                            )
                        }
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .combinedClickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    showAiScreen = true
                                },
                                onLongClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    vm.toggleChatPersona()
                                }
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        if (activeChatPersona == "big") {
                            BigJingjingPetAvatar(
                                state = JingjingState.IDLE,
                                size = 38.dp,
                                interactive = false
                            )
                        } else {
                            JingjingPetAvatar(
                                state = JingjingState.IDLE,
                                size = 36.dp,
                                interactive = false
                            )
                        }
                        if (hubUnreadCount > 0) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(palette.negative)
                                    .align(Alignment.TopEnd)
                            )
                        }
                    }
                    Box(
                        modifier = Modifier
                            .height(32.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(if (plainTerm) palette.accentSoft else palette.surface)
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                vm.togglePlainTerm()
                            }
                            .padding(horizontal = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (plainTerm) "白话" else "专业",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (plainTerm) palette.accent else palette.ink2,
                            maxLines = 1
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(if (masked) palette.accentSoft else palette.surface)
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                vm.toggleMask()
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (masked) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                            contentDescription = if (masked) "显示金额" else "隐藏金额",
                            tint = if (masked) palette.accent else palette.ink2,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                }
            }
        },
        bottomBar = {
            // Sleek Compact Authentic iOS Tab Bar (54dp + system navigation bar inset)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(palette.surface.copy(alpha = 0.94f))
            ) {
                HorizontalDivider(thickness = 0.5.dp, color = palette.border)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .height(54.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    tabs.forEachIndexed { idx, tab ->
                        val active = currentTab == idx
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null
                                ) {
                                    if (!active) {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        currentTab = idx
                                    }
                                }
                                .padding(vertical = 4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Box {
                                SolarIcon(
                                    iconRes = tab.iconRes,
                                    contentDescription = tab.label,
                                    tint = if (active) palette.accent else palette.ink3,
                                    size = 24.dp
                                )
                                if (tab.showDot) {
                                    Box(
                                        modifier = Modifier
                                            .size(7.dp)
                                            .clip(CircleShape)
                                            .background(palette.negative)
                                            .align(Alignment.TopEnd)
                                    )
                                }
                            }
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = tab.label,
                                fontSize = 10.5.sp,
                                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                                color = if (active) palette.accent else palette.ink3
                            )
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        Crossfade(
            targetState = currentTab,
            animationSpec = tween(160),
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            label = "tabSwitch"
        ) { tab ->
            when (tab) {
                0 -> BriefScreen(
                    snapshot = snapshot,
                    accounts = accounts,
                    plainTerm = plainTerm,
                    masked = masked,
                    isSyncing = isSyncing,
                    isMutating = isMutating,
                    onSyncNow = { vm.syncNow(silent = false) },
                    onSelectPeriod = vm::selectPeriod,
                    onClosePeriod = vm::closePeriod,
                    onReopenLastPeriod = vm::reopenLastPeriod
                )
                1 -> RecordScreen(
                    accounts = accounts,
                    accountOrder = accountOrder,
                    plainTerm = plainTerm,
                    masked = masked,
                    onOpenAccountOrder = { showAccountOrderScreen = true },
                    onSave = { date, type, payee, memo, amount, cat, pay, onSaved ->
                        vm.recordEntry(date, type, payee, memo, amount, cat, pay, onSaved)
                    }
                )
                2 -> LedgerScreen(
                    unsynced = unsynced,
                    syncedTxs = syncedTxs,
                    accounts = accounts,
                    accountOrder = accountOrder,
                    plainTerm = plainTerm,
                    masked = masked,
                    isSyncing = isSyncing,
                    isMutating = isMutating,
                    onSyncNow = { vm.syncNow(silent = false) },
                    onUpdateSyncedTx = vm::updateSyncedTx,
                    onDeleteSyncedTx = vm::deleteSyncedTx,
                    onUpdatePending = vm::updatePendingEntry,
                    onDeleteUnsynced = vm::deleteUnsynced,
                    onRetryRejected = vm::retryRejected
                )
                3 -> SettingsScreen(
                    credentials = credentials,
                    lastSyncTime = lastSyncTime,
                    pendingCount = unsynced.size,
                    isSyncing = isSyncing,
                    authExpired = authExpired,
                    themeMode = themeMode,
                    plainTerm = plainTerm,
                    masked = masked,
                    accounts = accounts,
                    accountOrder = accountOrder,
                    aiConfig = aiConfig,
                    hubRealtimeBgEnabled = hubRealtimeBgEnabled,
                    updateState = updateState,
                    onSyncNow = { vm.syncNow(silent = false) },
                    onSetTheme = vm::setThemeMode,
                    onTogglePlainTerm = vm::togglePlainTerm,
                    onToggleMask = vm::toggleMask,
                    onToggleHubRealtimeBg = vm::setHubRealtimeBgEnabled,
                    onOpenAccountOrder = { showAccountOrderScreen = true },
                    onOpenAiSettings = { showAiSettingsScreen = true },
                    onOpenPersonalMemo = { showPersonalMemoScreen = true },
                    onCheckUpdates = vm::openUpdateSheet,
                    onDownloadUpdate = vm::downloadAndInstallUpdate,
                    onDismissUpdateSheet = vm::dismissUpdateSheet,
                    onRePairByQr = vm::pairByQr,
                    onUnbind = vm::unbindDevice,
                    onBuildExportText = vm::buildExportText,
                    onShowMessage = { msg -> scope.launch { snackbarHostState.showSnackbar(msg) } }
                )
            }
        }
    }
}
