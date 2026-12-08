package com.personal10k.app.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.Contrast
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Reorder
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.VerticalAlignTop
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.personal10k.app.BuildConfig
import com.personal10k.app.R
import com.personal10k.app.data.local.AccountCacheEntity
import com.personal10k.app.data.security.PairedCredentials
import com.personal10k.app.data.security.ThemeMode
import com.personal10k.app.ui.UpdateUiState
import com.personal10k.app.ui.pairing.QrScannerDialog
import com.personal10k.app.ui.theme.AccountBadge
import com.personal10k.app.ui.theme.AppleCard
import com.personal10k.app.ui.theme.AppleIconBadge
import com.personal10k.app.ui.theme.AppleSectionHeader
import com.personal10k.app.ui.theme.AppleSegmentedBar
import com.personal10k.app.ui.theme.AppleToggle
import com.personal10k.app.ui.theme.LocalP10kPalette
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    credentials: PairedCredentials?,
    lastSyncTime: String?,
    pendingCount: Int,
    isSyncing: Boolean,
    authExpired: Boolean,
    themeMode: ThemeMode,
    plainTerm: Boolean,
    masked: Boolean,
    accounts: List<AccountCacheEntity>,
    accountOrder: List<String>,
    updateState: UpdateUiState,
    onSyncNow: () -> Unit,
    onSetTheme: (ThemeMode) -> Unit,
    onTogglePlainTerm: () -> Unit,
    onToggleMask: () -> Unit,
    onUpdateAccountOrder: (List<String>) -> Unit,
    onResetAccountOrder: () -> Unit,
    onCheckUpdates: () -> Unit,
    onDownloadUpdate: () -> Unit,
    onDismissUpdateSheet: () -> Unit,
    onRePairByQr: (String) -> Unit,
    onUnbind: () -> Unit,
    onBuildExportText: suspend () -> String,
    onShowMessage: (String) -> Unit
) {
    val palette = LocalP10kPalette.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var showScanner by remember { mutableStateOf(false) }
    var showUnbindDialog by remember { mutableStateOf(false) }
    var showOrderSheet by remember { mutableStateOf(false) }

    val orderableAccounts = remember(accounts, accountOrder) {
        val base = accounts.filter { it.row in setOf("A_CASH", "A_MMF", "L_CC", "L_PAYABLE", "A_SHORT_INV", "A_EQUITY") }
        if (accountOrder.isEmpty()) base
        else {
            val rank = accountOrder.withIndex().associate { it.value to it.index }
            base.sortedWith(compareBy<AccountCacheEntity> { rank[it.account] ?: Int.MAX_VALUE })
        }
    }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/plain")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                runCatching {
                    val content = onBuildExportText()
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(content.toByteArray(Charsets.UTF_8))
                    }
                    onShowMessage("已导出本地 .beancount 备份")
                }.onFailure { err ->
                    onShowMessage("导出失败：${err.message}")
                }
            }
        }
    }

    if (showScanner) {
        QrScannerDialog(
            onResult = { raw ->
                showScanner = false
                onRePairByQr(raw)
            },
            onDismiss = { showScanner = false }
        )
    }

    if (showOrderSheet) {
        ModalBottomSheet(
            onDismissRequest = { showOrderSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = palette.canvas
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("账户默认顺序", style = MaterialTheme.typography.titleMedium, color = palette.ink)
                    if (accountOrder.isNotEmpty()) {
                        TextButton(onClick = onResetAccountOrder) { Text("恢复默认") }
                    }
                }
                AppleCard(cornerRadius = 18.dp, padding = 0.dp) {
                    LazyColumn(modifier = Modifier.fillMaxWidth().heightIn(max = 460.dp)) {
                        itemsIndexed(orderableAccounts, key = { _, it -> it.account }) { idx, acc ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                AccountBadge(account = acc.account, name = acc.name, row = acc.row, size = 34.dp, cornerRadius = 9.dp)
                                Text(
                                    text = acc.name.substringBefore("（").substringBefore("(").trim().ifEmpty { acc.name },
                                    fontSize = 15.sp,
                                    fontWeight = if (idx == 0) FontWeight.SemiBold else FontWeight.Medium,
                                    color = if (idx == 0) palette.accent else palette.ink,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                                    if (idx > 0) {
                                        Box(
                                            modifier = Modifier
                                                .size(30.dp)
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(palette.canvas)
                                                .clickable {
                                                    val cur = orderableAccounts.map { it.account }.toMutableList()
                                                    val moved = cur.removeAt(idx)
                                                    cur.add(0, moved)
                                                    onUpdateAccountOrder(cur)
                                                },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(Icons.Rounded.VerticalAlignTop, contentDescription = "设为默认", tint = palette.accent, modifier = Modifier.size(16.dp))
                                        }
                                        Box(
                                            modifier = Modifier
                                                .size(30.dp)
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(palette.canvas)
                                                .clickable {
                                                    val cur = orderableAccounts.map { it.account }.toMutableList()
                                                    val moved = cur.removeAt(idx)
                                                    cur.add(idx - 1, moved)
                                                    onUpdateAccountOrder(cur)
                                                },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(Icons.Rounded.KeyboardArrowUp, contentDescription = "上移", tint = palette.ink2, modifier = Modifier.size(18.dp))
                                        }
                                    }
                                    if (idx < orderableAccounts.lastIndex) {
                                        Box(
                                            modifier = Modifier
                                                .size(30.dp)
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(palette.canvas)
                                                .clickable {
                                                    val cur = orderableAccounts.map { it.account }.toMutableList()
                                                    val moved = cur.removeAt(idx)
                                                    cur.add(idx + 1, moved)
                                                    onUpdateAccountOrder(cur)
                                                },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "下移", tint = palette.ink2, modifier = Modifier.size(18.dp))
                                        }
                                    }
                                }
                            }
                            if (idx != orderableAccounts.lastIndex) {
                                HorizontalDivider(modifier = Modifier.padding(start = 62.dp), thickness = 0.5.dp, color = palette.border)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showUnbindDialog) {
        AlertDialog(
            onDismissRequest = { showUnbindDialog = false },
            title = { Text("解除此设备绑定？") },
            text = { Text("将清除本机 Keystore 中的服务器地址与设备令牌；尚未同步的本地离线记账仍会完整保存在 SQLite 中。") },
            confirmButton = {
                TextButton(onClick = { showUnbindDialog = false; onUnbind() }) {
                    Text("确认解绑", color = palette.negative)
                }
            },
            dismissButton = {
                TextButton(onClick = { showUnbindDialog = false }) { Text("取消") }
            }
        )
    }

    // Native Apple Software Update Bottom Sheet (direct GitHub Releases + SHA-256 verification)
    if (updateState.showSheet && updateState.release != null) {
        val rel = updateState.release
        ModalBottomSheet(
            onDismissRequest = onDismissUpdateSheet,
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = palette.canvas
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.brand_avatar),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.size(52.dp).clip(RoundedCornerShape(13.dp))
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text("发现新版本 v${rel.versionName}", style = MaterialTheme.typography.titleMedium, color = palette.ink)
                        val mb = String.format(Locale.US, "%.2f MB", rel.apkSizeBytes / (1024.0 * 1024.0))
                        Text(
                            "v${BuildConfig.VERSION_NAME} → v${rel.versionName} · $mb",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.ink2
                        )
                    }
                }

                if (rel.notes.isNotBlank()) {
                    AppleCard(cornerRadius = 16.dp, padding = 14.dp) {
                        Text(rel.notes, style = MaterialTheme.typography.bodySmall, color = palette.ink2)
                    }
                }

                if (updateState.downloading) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        LinearProgressIndicator(
                            progress = { updateState.progress },
                            modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(4.dp)),
                            color = palette.accent,
                            trackColor = palette.well
                        )
                        val doneMb = String.format(Locale.US, "%.2f", updateState.downloadedBytes / (1024.0 * 1024.0))
                        val totalMb = String.format(Locale.US, "%.2f", updateState.totalBytes / (1024.0 * 1024.0))
                        Text(
                            text = "正在下载并实时校验... $doneMb / $totalMb MB (${(updateState.progress * 100).toInt()}%)",
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.ink2
                        )
                    }
                }

                if (!updateState.statusNote.isNullOrBlank() && !updateState.downloading) {
                    Text(updateState.statusNote, style = MaterialTheme.typography.bodySmall, color = palette.accent)
                }
                if (!updateState.error.isNullOrBlank()) {
                    Text(updateState.error, style = MaterialTheme.typography.bodySmall, color = palette.negative)
                }

                Button(
                    onClick = onDownloadUpdate,
                    enabled = !updateState.downloading,
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    val label = when {
                        updateState.downloading -> "下载中..."
                        updateState.verifiedFile != null -> "立即安装 v${rel.versionName}"
                        else -> "下载并安装 v${rel.versionName}"
                    }
                    Text(label, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.canvas)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Apple ID-style Profile / Server Card
        AppleCard(cornerRadius = 20.dp, padding = 16.dp) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Image(
                    painter = painterResource(id = R.drawable.brand_avatar),
                    contentDescription = "个人头像",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(56.dp).clip(CircleShape)
                )
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = credentials?.deviceName ?: "个人财报 10-K",
                        style = MaterialTheme.typography.titleMedium,
                        color = palette.ink
                    )
                    Text(
                        text = credentials?.serverUrl ?: "未绑定服务器",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.ink2
                    )
                    if (authExpired || pendingCount > 0) {
                        Text(
                            text = if (authExpired) "授权已过期，请重新扫码配对" else "有 $pendingCount 笔记录待上传",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (authExpired) palette.negative else palette.warn
                        )
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
            Button(
                onClick = onSyncNow,
                enabled = !isSyncing,
                modifier = Modifier.fillMaxWidth().height(44.dp),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text(if (isSyncing) "正在同步..." else "立即与服务器同步", fontWeight = FontWeight.SemiBold)
            }
        }

        // General / Software Update Section
        Column {
            AppleSectionHeader("通用")
            AppleCard(cornerRadius = 18.dp, padding = 0.dp) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(enabled = !updateState.checking, onClick = onCheckUpdates)
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    AppleIconBadge(Icons.Rounded.SystemUpdate, Color(0xFF007AFF))
                    Text(
                        text = "软件更新",
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.ink,
                        modifier = Modifier.weight(1f)
                    )
                    when {
                        updateState.checking -> CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        updateState.hasUpdate -> {
                            Text(
                                text = "v${updateState.release?.versionName}",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Medium,
                                color = palette.accent
                            )
                            Box(
                                modifier = Modifier
                                    .size(20.dp)
                                    .clip(CircleShape)
                                    .background(palette.negative),
                                contentAlignment = Alignment.Center
                            ) {
                                Text("1", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.White)
                            }
                            Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = palette.ink3, modifier = Modifier.size(20.dp))
                        }
                        else -> {
                            Text(
                                text = "v${BuildConfig.VERSION_NAME}",
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.ink2
                            )
                            Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = palette.ink3, modifier = Modifier.size(20.dp))
                        }
                    }
                }
                HorizontalDivider(modifier = Modifier.padding(start = 58.dp), thickness = 0.5.dp, color = palette.border)
                SettingsActionRow(
                    icon = Icons.Rounded.Reorder,
                    badgeColor = palette.teal,
                    title = "账户默认顺序",
                    trailingText = orderableAccounts.firstOrNull()?.name?.substringBefore("（")?.substringBefore("(")?.trim(),
                    showChevron = true,
                    onClick = { showOrderSheet = true }
                )
            }
        }

        // Display & Privacy
        Column {
            AppleSectionHeader("显示与隐私")
            AppleCard(cornerRadius = 18.dp, padding = 0.dp) {
                SettingsSwitchRow(
                    icon = Icons.Rounded.Translate,
                    badgeColor = palette.indigo,
                    title = "生活白话术语",
                    checked = plainTerm,
                    onCheckedChange = { onTogglePlainTerm() }
                )
                HorizontalDivider(modifier = Modifier.padding(start = 58.dp), thickness = 0.5.dp, color = palette.border)
                SettingsSwitchRow(
                    icon = Icons.Rounded.VisibilityOff,
                    badgeColor = palette.accent,
                    title = "隐私金额遮罩",
                    checked = masked,
                    onCheckedChange = { onToggleMask() }
                )
                HorizontalDivider(modifier = Modifier.padding(start = 58.dp), thickness = 0.5.dp, color = palette.border)
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        AppleIconBadge(Icons.Rounded.Contrast, Color(0xFF636366))
                        Text("外观模式", style = MaterialTheme.typography.bodyMedium, color = palette.ink)
                    }
                    Spacer(Modifier.height(10.dp))
                    AppleSegmentedBar(
                        items = listOf(
                            ThemeMode.SYSTEM.name to "跟随系统",
                            ThemeMode.LIGHT.name to "浅色",
                            ThemeMode.DARK.name to "深色"
                        ),
                        selectedKey = themeMode.name,
                        onSelect = { key -> onSetTheme(ThemeMode.valueOf(key)) }
                    )
                }
            }
        }

        // Data Ownership & Security
        Column {
            AppleSectionHeader("设备与数据自主")
            AppleCard(cornerRadius = 18.dp, padding = 0.dp) {
                SettingsActionRow(
                    icon = Icons.Rounded.Download,
                    badgeColor = palette.positive,
                    title = "导出本地备份",
                    showChevron = true,
                    onClick = { exportLauncher.launch("personal-10k-mobile-${LocalDate.now()}.beancount") }
                )
                HorizontalDivider(modifier = Modifier.padding(start = 58.dp), thickness = 0.5.dp, color = palette.border)
                SettingsActionRow(
                    icon = Icons.Rounded.QrCodeScanner,
                    badgeColor = palette.teal,
                    title = "重新扫码配对",
                    showChevron = true,
                    onClick = { showScanner = true }
                )
                HorizontalDivider(modifier = Modifier.padding(start = 58.dp), thickness = 0.5.dp, color = palette.border)
                SettingsActionRow(
                    icon = Icons.Rounded.CloudDone,
                    badgeColor = palette.accent,
                    title = "设备 ID",
                    trailingText = credentials?.deviceId ?: "—",
                    showChevron = false,
                    onClick = {}
                )
                HorizontalDivider(modifier = Modifier.padding(start = 58.dp), thickness = 0.5.dp, color = palette.border)
                SettingsActionRow(
                    icon = Icons.Rounded.LinkOff,
                    badgeColor = palette.negative,
                    title = "解除设备绑定",
                    titleColor = palette.negative,
                    showChevron = false,
                    onClick = { showUnbindDialog = true }
                )
            }
        }

        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun SettingsSwitchRow(
    icon: ImageVector,
    badgeColor: Color,
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    val palette = LocalP10kPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        AppleIconBadge(icon, badgeColor)
        Text(
            text = title,
            style = MaterialTheme.typography.bodyMedium,
            color = palette.ink,
            modifier = Modifier.weight(1f)
        )
        AppleToggle(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun SettingsActionRow(
    icon: ImageVector,
    badgeColor: Color,
    title: String,
    trailingText: String? = null,
    titleColor: Color? = null,
    showChevron: Boolean = true,
    onClick: () -> Unit
) {
    val palette = LocalP10kPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        AppleIconBadge(icon, badgeColor)
        Text(
            text = title,
            style = MaterialTheme.typography.bodyMedium,
            color = titleColor ?: palette.ink,
            modifier = Modifier.weight(1f)
        )
        if (!trailingText.isNullOrBlank()) {
            Text(
                text = trailingText,
                style = MaterialTheme.typography.bodySmall,
                color = palette.ink2
            )
        }
        if (showChevron) {
            Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = palette.ink3, modifier = Modifier.size(20.dp))
        }
    }
}
