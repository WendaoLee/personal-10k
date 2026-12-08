package com.personal10k.app.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.personal10k.app.BuildConfig
import com.personal10k.app.data.security.PairedCredentials
import com.personal10k.app.data.security.ThemeMode
import com.personal10k.app.ui.pairing.QrScannerDialog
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
            text = { Text("将清除本机 Keystore 中的服务器地址与设备令牌；尚未同步的本地离线记账会继续保留在 SQLite 中，不会丢失。") },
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
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Server Sync Card
        SectionCard(title = "服务器同步") {
            KeyVal("服务器地址", credentials?.serverUrl ?: "未绑定")
            KeyVal("设备标识", "${credentials?.deviceName ?: "—"} (${credentials?.deviceId ?: "—"})")
            KeyVal("最近同步", lastSyncTime?.take(19)?.replace("T", " ") ?: "尚未同步")
            KeyVal("本机待上传", "$pendingCount 笔")

            if (authExpired) {
                Text(
                    text = "当前设备令牌已失效或已在网页端吊销，请重新扫码绑定（本地未同步数据均已安全保留）。",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.negative
                )
            }

            Spacer(Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = onSyncNow,
                    enabled = !isSyncing,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text(if (isSyncing) "同步中..." else "立即同步")
                }
                OutlinedButton(
                    onClick = { showScanner = true },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text("重新扫码绑定")
                }
            }
        }

        // Display & Privacy Preferences
        SectionCard(title = "显示与隐私") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("生活白话术语", style = MaterialTheme.typography.bodyMedium, color = palette.ink)
                    Text("在标准 10-K 财报术语与通俗表述间切换", style = MaterialTheme.typography.bodySmall, color = palette.ink3)
                }
                Switch(checked = plainTerm, onCheckedChange = { onTogglePlainTerm() })
            }

            HorizontalDivider(color = palette.border)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("隐私金额遮罩", style = MaterialTheme.typography.bodyMedium, color = palette.ink)
                    Text("隐藏所有具体金额，保留比率与结构", style = MaterialTheme.typography.bodySmall, color = palette.ink3)
                }
                Switch(checked = masked, onCheckedChange = { onToggleMask() })
            }

            HorizontalDivider(color = palette.border)

            Text("外观主题", style = MaterialTheme.typography.bodySmall, color = palette.ink3)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(
                    ThemeMode.SYSTEM to "跟随系统",
                    ThemeMode.LIGHT to "浅色",
                    ThemeMode.DARK to "深色"
                ).forEach { (mode, label) ->
                    val active = themeMode == mode
                    OutlinedButton(
                        onClick = { onSetTheme(mode) },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = if (active) palette.accentSoft else palette.surface,
                            contentColor = if (active) palette.accent else palette.ink2
                        )
                    ) {
                        Text(label)
                    }
                }
            }
        }

        // Data Ownership & Security
        SectionCard(title = "数据自主与安全") {
            Text(
                text = "本应用所有记账均优先落盘至手机本地 Room SQLite 数据库，断网也能完整记录；服务端采用 client_id 幂等写入 YYYY-MM-mobile.beancount，不会与 PC 账单冲突。",
                style = MaterialTheme.typography.bodySmall,
                color = palette.ink2
            )
            OutlinedButton(
                onClick = { exportLauncher.launch("personal-10k-mobile-${LocalDate.now()}.beancount") },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(10.dp)
            ) {
                Text("导出本地记录为 .beancount 文件")
            }
            OutlinedButton(
                onClick = { showUnbindDialog = true },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = palette.negative)
            ) {
                Text("解除绑定并清除本机凭证")
            }
        }

        Text(
            text = "Personal 10-K Android v${BuildConfig.VERSION_NAME} · Zero Embedded Secrets",
            style = MaterialTheme.typography.labelSmall,
            color = palette.ink3,
            modifier = Modifier.align(Alignment.CenterHorizontally)
        )
        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun SectionCard(title: String, content: @Composable () -> Unit) {
    val palette = LocalP10kPalette.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(palette.surface)
            .border(1.dp, palette.border, RoundedCornerShape(14.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium, color = palette.ink)
        content()
    }
}

@Composable
private fun KeyVal(k: String, v: String) {
    val palette = LocalP10kPalette.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(k, style = MaterialTheme.typography.bodySmall, color = palette.ink3)
        Text(
            text = v,
            style = MaterialTheme.typography.labelSmall,
            fontFamily = FontFamily.Monospace,
            color = palette.ink
        )
    }
}
