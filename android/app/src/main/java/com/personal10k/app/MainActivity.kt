package com.personal10k.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.rounded.AccountTree
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Settings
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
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

    // Default to Tab 0 (财报 · String Diagram) so the 5-node String Diagram is immediately front and center
    var currentTab by remember { mutableIntStateOf(0) }
    val tabs = listOf(
        NavTab(if (plainTerm) "家底" else "财报", Icons.Rounded.AccountTree),
        NavTab("记一笔", Icons.Rounded.EditNote),
        NavTab("流水", Icons.Rounded.ReceiptLong),
        NavTab("设置", Icons.Rounded.Settings)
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
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(palette.canvas)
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
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.brand_avatar),
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                        )
                        Text(
                            text = topTitle,
                            style = MaterialTheme.typography.titleLarge,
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
                                .background(palette.surface)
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
                                .clip(RoundedCornerShape(20.dp))
                                .background(if (plainTerm) palette.accentSoft else palette.surface)
                                .clickable { vm.togglePlainTerm() }
                                .padding(horizontal = 10.dp, vertical = 5.dp)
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
                                modifier = Modifier.size(19.dp)
                            )
                        }
                        IconButton(onClick = vm::cycleTheme, modifier = Modifier.size(34.dp)) {
                            Icon(
                                imageVector = if (themeMode == ThemeMode.DARK) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
                                contentDescription = "切换外观",
                                tint = palette.ink2,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }
                }
            }
        },
        bottomBar = {
            Column {
                HorizontalDivider(thickness = 0.5.dp, color = palette.border)
                NavigationBar(
                    containerColor = palette.surface.copy(alpha = 0.96f),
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
                                indicatorColor = Color.Transparent,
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
                0 -> BriefScreen(
                    snapshot = snapshot,
                    accounts = accounts,
                    plainTerm = plainTerm,
                    masked = masked,
                    isSyncing = isSyncing,
                    onSyncNow = { vm.syncNow(silent = false) }
                )
                1 -> RecordScreen(
                    accounts = accounts,
                    plainTerm = plainTerm,
                    onSave = { date, type, payee, memo, amount, cat, pay, onSaved ->
                        vm.recordEntry(date, type, payee, memo, amount, cat, pay, onSaved)
                    }
                )
                2 -> LedgerScreen(
                    unsynced = unsynced,
                    syncedTxs = syncedTxs,
                    masked = masked,
                    isSyncing = isSyncing,
                    onSyncNow = { vm.syncNow(silent = false) },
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
