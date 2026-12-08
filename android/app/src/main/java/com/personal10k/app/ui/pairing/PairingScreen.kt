package com.personal10k.app.ui.pairing

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.personal10k.app.R
import com.personal10k.app.ui.theme.AppleCard
import com.personal10k.app.ui.theme.AppleSegmentedBar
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
    var tab by remember { mutableStateOf("QR") }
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
            .padding(horizontal = 24.dp, vertical = 36.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Image(
            painter = painterResource(id = R.drawable.brand_avatar),
            contentDescription = "个人财报图标",
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(76.dp)
                .shadow(6.dp, CircleShape, spotColor = Color.Black.copy(alpha = 0.16f))
                .clip(CircleShape)
        )

        Spacer(Modifier.height(18.dp))

        Text(
            text = "个人财报 10-K",
            style = MaterialTheme.typography.headlineSmall,
            color = palette.ink
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = "首次启动需绑定个人服务器。安装包不含任何预置地址或密码，绑定一次后凭证加密存至本机 Keystore，离线亦可完整记账与查看 String Diagram。",
            style = MaterialTheme.typography.bodySmall,
            color = palette.ink2,
            textAlign = TextAlign.Center
        )

        Spacer(Modifier.height(24.dp))

        AppleSegmentedBar(
            items = listOf("QR" to "扫码绑定（推荐）", "PWD" to "服务器 + 密码"),
            selectedKey = tab,
            onSelect = { tab = it; onClearError() }
        )

        Spacer(Modifier.height(16.dp))

        AppleCard(cornerRadius = 22.dp, padding = 20.dp) {
            if (tab == "QR") {
                Text(
                    text = "在电脑浏览器打开个人财务报告，点击右上角菜单「手机配对 (Android)」，扫描一次性二维码即可完成设备认证。",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.ink2
                )
                Spacer(Modifier.height(16.dp))
                Button(
                    onClick = { onClearError(); showScanner = true },
                    enabled = !isPairing,
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    if (isPairing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = Color.White
                        )
                    } else {
                        Icon(Icons.Rounded.QrCodeScanner, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.size(8.dp))
                        Text("打开相机扫描配对码", fontWeight = FontWeight.SemiBold)
                    }
                }
            } else {
                OutlinedTextField(
                    value = serverUrl,
                    onValueChange = { serverUrl = it; onClearError() },
                    label = { Text("服务器地址") },
                    placeholder = { Text("https://your-domain.example") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp)
                )
                Spacer(Modifier.height(12.dp))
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
                                contentDescription = "显示或隐藏密码"
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp)
                )
                Spacer(Modifier.height(16.dp))
                Button(
                    onClick = { onPairByPassword(serverUrl, password) },
                    enabled = !isPairing,
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    if (isPairing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = Color.White
                        )
                    } else {
                        Text("验证并绑定此设备", fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            if (!errorText.isNullOrBlank()) {
                Spacer(Modifier.height(12.dp))
                Text(
                    text = errorText,
                    color = palette.negative,
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
    }
}
