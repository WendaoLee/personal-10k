package com.personal10k.app.ui.pairing

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.personal10k.app.ui.theme.LocalP10kPalette

@Composable
fun PairingScreen(
    isPairing: Boolean,
    errorText: String?,
    onPairByPassword: (serverUrl: String, password: String) -> Unit,
    onPairByQr: (rawQr: String) -> Unit,
    onClearError: () -> Unit
) {
    val palette = LocalP10kPalette.current
    var tab by remember { mutableIntStateOf(0) } // 0 = QR, 1 = Password
    var showScanner by remember { mutableStateOf(false) }
    var serverUrl by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var showPwd by remember { mutableStateOf(false) }

    if (showScanner) {
        QrScannerDialog(
            onResult = { raw ->
                showScanner = false
                onPairByQr(raw)
            },
            onDismiss = { showScanner = false }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.canvas)
            .statusBarsPadding()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 32.dp),
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(palette.accentSoft),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.Lock,
                contentDescription = null,
                tint = palette.accent,
                modifier = Modifier.size(24.dp)
            )
        }

        Spacer(Modifier.height(18.dp))

        Text(
            text = "个人财报 10-K",
            style = MaterialTheme.typography.titleLarge,
            color = palette.ink
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = "首次启动需绑定你的个人记账服务器。客户端本身不含任何预置地址或密码，绑定一次后凭证加密存至本机 Keystore，离线亦可记账。",
            style = MaterialTheme.typography.bodySmall,
            color = palette.ink2
        )

        Spacer(Modifier.height(24.dp))

        // Segmented switcher
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedButton(
                onClick = { tab = 0; onClearError() },
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = if (tab == 0) palette.accentSoft else palette.surface,
                    contentColor = if (tab == 0) palette.accent else palette.ink2
                ),
                shape = RoundedCornerShape(10.dp)
            ) {
                Text("扫码绑定（推荐）", fontWeight = if (tab == 0) FontWeight.SemiBold else FontWeight.Normal)
            }
            OutlinedButton(
                onClick = { tab = 1; onClearError() },
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = if (tab == 1) palette.accentSoft else palette.surface,
                    contentColor = if (tab == 1) palette.accent else palette.ink2
                ),
                shape = RoundedCornerShape(10.dp)
            ) {
                Text("服务器 + 密码", fontWeight = if (tab == 1) FontWeight.SemiBold else FontWeight.Normal)
            }
        }

        Spacer(Modifier.height(18.dp))

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(palette.surface)
                .border(1.dp, palette.border, RoundedCornerShape(16.dp))
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (tab == 0) {
                Text(
                    text = "在电脑浏览器打开个人财务报告，点击右上角菜单「手机配对 (Android)」，扫描一次性二维码即可完成设备认证。",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.ink2
                )
                Button(
                    onClick = { onClearError(); showScanner = true },
                    enabled = !isPairing,
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    if (isPairing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                    } else {
                        Icon(Icons.Rounded.QrCodeScanner, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.size(8.dp))
                        Text("打开相机扫描配对码")
                    }
                }
            } else {
                OutlinedTextField(
                    value = serverUrl,
                    onValueChange = { serverUrl = it; onClearError() },
                    label = { Text("服务器地址") },
                    placeholder = { Text("https://ledger.example.com") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                )
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it; onClearError() },
                    label = { Text("主访问密码") },
                    placeholder = { Text("服务器环境变量 P10K_PASSWORD") },
                    singleLine = true,
                    visualTransformation = if (showPwd) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    trailingIcon = {
                        IconButton(onClick = { showPwd = !showPwd }) {
                            Icon(
                                imageVector = if (showPwd) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                contentDescription = "显示/隐藏密码"
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                )
                Button(
                    onClick = { onPairByPassword(serverUrl, password) },
                    enabled = !isPairing,
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    if (isPairing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                    } else {
                        Text("验证并绑定此设备")
                    }
                }
            }

            if (!errorText.isNullOrBlank()) {
                Text(
                    text = errorText,
                    color = palette.negative,
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
    }
}
