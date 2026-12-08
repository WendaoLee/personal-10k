package com.personal10k.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.personal10k.app.data.security.ThemeMode
import com.personal10k.app.ui.MainViewModel
import com.personal10k.app.ui.pairing.PairingScreen
import com.personal10k.app.ui.screens.BriefScreen
import com.personal10k.app.ui.screens.LedgerScreen
import com.personal10k.app.ui.screens.RecordScreen
import com.personal10k.app.ui.screens.SettingsScreen
import com.personal10k.app.ui.theme.LocalP10kPalette
import com.personal10k.app.ui.theme.Personal10KTheme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val vm: MainViewModel = viewModel()
            val themeMode by vm.themeMode.collectAsState()
            Personal10KTheme(themeMode = themeMode) {
                Personal10KAppRoot(vm = vm)
            }
        }
    }
}

private data class NavTab(val label: String, val icon: ImageVector)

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

    var currentTab by remember { mutableIntStateOf(0) }
    val tabs = listOf(
        NavTab("记一笔", Icons.Rounded.EditNote),
        NavTab("流水", Icons.Rounded.ReceiptLong),
        NavTab(if (plainTerm) "家底" else "简报", Icons.Rounded.AccountBalanceWallet),
        NavTab("同步", Icons.Rounded.Sync)
    )

    Scaffold(
        containerColor = palette.canvas,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(palette.surface)
                    .statusBarsPadding()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = if (plainTerm) "我的账本" else "个人财报",
                            style = MaterialTheme.typography.titleMedium,
                            color = palette.ink
                        )
                        val dotColor = when {
                            authExpired -> palette.negative
                            isSyncing -> palette.accent
                            unsynced.isNotEmpty() -> palette.warn
                            else -> palette.positive
                        }
                        val statusText = when {
                            authExpired -> "需重绑"
                            isSyncing -> "同步中"
                            unsynced.isNotEmpty() -> "待传 ${unsynced.size}"
                            else -> "已同步"
                        }
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(20.dp))
                                .background(palette.well)
                                .clickable { vm.syncNow(silent = false) }
                                .padding(horizontal = 9.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(dotColor)
                            )
                            Text(statusText, style = MaterialTheme.typography.labelSmall, color = palette.ink2)
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (plainTerm) palette.accentSoft else palette.well)
                                .border(1.dp, if (plainTerm) palette.accent else palette.border, RoundedCornerShape(8.dp))
                                .clickable { vm.togglePlainTerm() }
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = if (plainTerm) "白话" else "标准",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (plainTerm) palette.accent else palette.ink2,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        IconButton(onClick = vm::toggleMask, modifier = Modifier.size(34.dp)) {
                            Icon(
                                imageVector = if (masked) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                contentDescription = "隐藏或显示金额",
                                tint = if (masked) palette.accent else palette.ink2,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        IconButton(onClick = vm::cycleTheme, modifier = Modifier.size(34.dp)) {
                            Icon(
                                imageVector = if (themeMode == ThemeMode.DARK) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
                                contentDescription = "切换主题",
                                tint = palette.ink2,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
                HorizontalDivider(color = palette.border)
            }
        },
        bottomBar = {
            Column {
                HorizontalDivider(color = palette.border)
                NavigationBar(
                    containerColor = palette.surface,
                    tonalElevation = 0.dp
                ) {
                    tabs.forEachIndexed { idx, item ->
                        NavigationBarItem(
                            selected = currentTab == idx,
                            onClick = { currentTab = idx },
                            icon = { Icon(item.icon, contentDescription = item.label) },
                            label = { Text(item.label, style = MaterialTheme.typography.labelSmall) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = palette.accent,
                                selectedTextColor = palette.accent,
                                indicatorColor = palette.accentSoft,
                                unselectedIconColor = palette.ink3,
                                unselectedTextColor = palette.ink3
                            )
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            when (currentTab) {
                0 -> RecordScreen(
                    accounts = accounts,
                    plainTerm = plainTerm,
                    onSave = { date, type, payee, memo, amount, cat, pay, onSaved ->
                        vm.recordEntry(date, type, payee, memo, amount, cat, pay, onSaved)
                    }
                )
                1 -> LedgerScreen(
                    unsynced = unsynced,
                    syncedTxs = syncedTxs,
                    masked = masked,
                    isSyncing = isSyncing,
                    onSyncNow = { vm.syncNow(silent = false) },
                    onDeleteUnsynced = vm::deleteUnsynced,
                    onRetryRejected = vm::retryRejected
                )
                2 -> BriefScreen(
                    snapshot = snapshot,
                    accounts = accounts,
                    plainTerm = plainTerm,
                    masked = masked,
                    isSyncing = isSyncing,
                    onSyncNow = { vm.syncNow(silent = false) }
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
                    onSyncNow = { vm.syncNow(silent = false) },
                    onSetTheme = vm::setThemeMode,
                    onTogglePlainTerm = vm::togglePlainTerm,
                    onToggleMask = vm::toggleMask,
                    onRePairByQr = vm::pairByQr,
                    onUnbind = vm::unbindDevice,
                    onBuildExportText = vm::buildExportText,
                    onShowMessage = { msg -> scope.launch { snackbarHostState.showSnackbar(msg) } }
                )
            }
        }
    }
}
