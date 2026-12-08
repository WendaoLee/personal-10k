package com.personal10k.app.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.Contrast
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.unit.dp
import com.personal10k.app.BuildConfig
import com.personal10k.app.R
import com.personal10k.app.data.security.PairedCredentials
import com.personal10k.app.data.security.ThemeMode
import com.personal10k.app.ui.pairing.QrScannerDialog
import com.personal10k.app.ui.theme.AppleCard
import com.personal10k.app.ui.theme.AppleIconBadge
import com.personal10k.app.ui.theme.AppleSectionHeader
import com.personal10k.app.ui.theme.AppleSegmentedBar
import com.personal10k.app.ui.theme.LocalP10kPalette
import kotlinx.coroutines.launch
import java.time.LocalDate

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
    onSyncNow: () -> Unit,
    onSetTheme: (ThemeMode) -> Unit,
    onTogglePlainTerm: () -> Unit,
    onToggleMask: () -> Unit,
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
                    onShowMessage("已导出本地 .beancount 备份文件")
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

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.canvas)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Apple ID-style Top Profile / Server Card with Blog Avatar
        AppleCard(cornerRadius = 22.dp, padding = 16.dp) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Image(
                    painter = painterResource(id = R.drawable.brand_avatar),
                    contentDescription = "个人头像",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(56.dp)
                        .clip(CircleShape)
                )
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = credentials?.deviceName ?: "个人财报 10-K",
                        style = MaterialTheme.typography.titleMedium,
                        color = palette.ink
                    )
                    Text(
                        text = credentials?.serverUrl ?: "未绑定服务器",
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.ink2
                    )
                    Text(
                        text = "最近同步：${lastSyncTime?.take(16)?.replace("T", " ") ?: "尚未同步"} · 待传 $pendingCount 笔",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (authExpired) palette.negative else palette.ink3
                    )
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

        // Display & Privacy (iOS Settings Inset Group)
        Column {
            AppleSectionHeader("显示与隐私")
            AppleCard(cornerRadius = 20.dp, padding = 0.dp) {
                SettingsSwitchRow(
                    icon = Icons.Rounded.Translate,
                    badgeColor = palette.indigo,
                    title = "生活白话术语",
                    subtitle = "在标准 10-K 术语与通俗表述间切换",
                    checked = plainTerm,
                    onCheckedChange = { onTogglePlainTerm() }
                )
                HorizontalDivider(modifier = Modifier.padding(start = 58.dp), thickness = 0.5.dp, color = palette.border)
                SettingsSwitchRow(
                    icon = Icons.Rounded.VisibilityOff,
                    badgeColor = palette.accent,
                    title = "隐私金额遮罩",
                    subtitle = "隐藏所有金额，仅保留比率与结构",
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

        // Data Ownership & Security (iOS Settings Inset Group)
        Column {
            AppleSectionHeader("设备与数据自主")
            AppleCard(cornerRadius = 20.dp, padding = 0.dp) {
                SettingsActionRow(
                    icon = Icons.Rounded.Download,
                    badgeColor = palette.positive,
                    title = "导出本地 .beancount 备份",
                    subtitle = "Room SQLite 离线账本明文导出",
                    onClick = { exportLauncher.launch("personal-10k-mobile-${LocalDate.now()}.beancount") }
                )
                HorizontalDivider(modifier = Modifier.padding(start = 58.dp), thickness = 0.5.dp, color = palette.border)
                SettingsActionRow(
                    icon = Icons.Rounded.QrCodeScanner,
                    badgeColor = palette.teal,
                    title = "重新扫码配对",
                    subtitle = "更换服务器或续期设备令牌",
                    onClick = { showScanner = true }
                )
                HorizontalDivider(modifier = Modifier.padding(start = 58.dp), thickness = 0.5.dp, color = palette.border)
                SettingsActionRow(
                    icon = Icons.Rounded.CloudDone,
                    badgeColor = palette.accent,
                    title = "设备 ID",
                    subtitle = credentials?.deviceId ?: "—",
                    onClick = {}
                )
                HorizontalDivider(modifier = Modifier.padding(start = 58.dp), thickness = 0.5.dp, color = palette.border)
                SettingsActionRow(
                    icon = Icons.Rounded.LinkOff,
                    badgeColor = palette.negative,
                    title = "解除绑定并清除本机凭证",
                    titleColor = palette.negative,
                    subtitle = "保留未同步记录，仅清空 Keystore 令牌",
                    onClick = { showUnbindDialog = true }
                )
            }
        }

        Text(
            text = "Personal 10-K v${BuildConfig.VERSION_NAME} · Zero Embedded Secrets",
            style = MaterialTheme.typography.labelSmall,
            fontFamily = FontFamily.Monospace,
            color = palette.ink3,
            modifier = Modifier.align(Alignment.CenterHorizontally)
        )
        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun SettingsSwitchRow(
    icon: ImageVector,
    badgeColor: Color,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    val palette = LocalP10kPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        AppleIconBadge(icon, badgeColor)
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, color = palette.ink)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = palette.ink3)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun SettingsActionRow(
    icon: ImageVector,
    badgeColor: Color,
    title: String,
    subtitle: String,
    titleColor: Color? = null,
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
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, color = titleColor ?: palette.ink)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = palette.ink3)
        }
    }
}
