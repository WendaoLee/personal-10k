package com.personal10k.app.ui.screens

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.personal10k.app.data.ai.DeepSeekBalanceResult
import com.personal10k.app.data.security.AiConfig
import com.personal10k.app.ui.components.JingjingPetAvatar
import com.personal10k.app.ui.components.JingjingState
import com.personal10k.app.ui.theme.AppleCard
import com.personal10k.app.ui.theme.AppleSectionHeader
import com.personal10k.app.ui.theme.AppleSegmentedBar
import com.personal10k.app.ui.theme.LocalP10kPalette

/**
 * Fullscreen iOS-style Settings page for Jingjing AI (DeepSeek API Key, Balance, Voice, Models).
 * All balance checks & model calls execute 100% client-side using Keystore-encrypted credentials.
 */
@Composable
fun AiSettingsScreen(
    initial: AiConfig,
    isTesting: Boolean,
    testResult: String?,
    isTestingAmap: Boolean = false,
    amapTestResult: String? = null,
    balance: DeepSeekBalanceResult?,
    isFetchingBalance: Boolean,
    balanceError: String?,
    onRefreshBalance: (AiConfig) -> Unit,
    onTest: (AiConfig) -> Unit,
    onTestAmap: (String) -> Unit = {},
    onSave: (AiConfig) -> Unit,
    onBack: () -> Unit
) {
    val palette = LocalP10kPalette.current

    var apiKey by remember(initial) { mutableStateOf(initial.apiKey) }
    var amapApiKey by remember(initial) { mutableStateOf(initial.amapApiKey) }
    var baseUrl by remember(initial) { mutableStateOf(initial.baseUrl) }
    var visionModel by remember(initial) { mutableStateOf(initial.visionModel) }
    var chatModel by remember(initial) { mutableStateOf(initial.chatModel) }
    var reasonerModel by remember(initial) { mutableStateOf(initial.reasonerModel) }
    var ttsVoice by remember(initial) { mutableStateOf(initial.ttsVoice) }
    var showKey by remember { mutableStateOf(false) }
    var showAmapKey by remember { mutableStateOf(false) }
    var showAdvanced by remember {
        mutableStateOf(
            initial.baseUrl != AiConfig.DEFAULT_BASE_URL ||
                initial.visionModel != AiConfig.DEFAULT_VISION_MODEL ||
                initial.chatModel != AiConfig.DEFAULT_CHAT_MODEL ||
                initial.reasonerModel != AiConfig.DEFAULT_REASONER_MODEL
        )
    }

    fun currentCfg() = AiConfig(
        apiKey = apiKey.trim(),
        baseUrl = baseUrl.trim().ifBlank { AiConfig.DEFAULT_BASE_URL },
        visionModel = visionModel.trim().ifBlank { AiConfig.DEFAULT_VISION_MODEL },
        chatModel = chatModel.trim().ifBlank { AiConfig.DEFAULT_CHAT_MODEL },
        reasonerModel = reasonerModel.trim().ifBlank { AiConfig.DEFAULT_REASONER_MODEL },
        ttsVoice = ttsVoice.ifBlank { AiConfig.DEFAULT_TTS_VOICE },
        amapApiKey = amapApiKey.trim()
    )

    // Auto-fetch balance when opening the page if a key is already configured
    LaunchedEffect(initial.apiKey) {
        if (initial.apiKey.isNotBlank()) {
            onRefreshBalance(initial)
        }
    }

    val petState = when {
        isFetchingBalance || isTesting -> JingjingState.WORKING
        !balanceError.isNullOrBlank() || (testResult != null && !testResult.startsWith("连接成功")) -> JingjingState.BLOCKED
        apiKey.isBlank() -> JingjingState.BLOCKED
        balance != null && !balance.isAvailable -> JingjingState.BLOCKED
        testResult?.startsWith("连接成功") == true -> JingjingState.READY
        balance != null && balance.isAvailable -> JingjingState.RICH
        else -> JingjingState.IDLE
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.canvas)
    ) {
        // iOS Fullscreen Navigation Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(palette.canvas)
                .statusBarsPadding()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(palette.surface)
                        .clickable(onClick = onBack),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "返回",
                        tint = palette.ink,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Text(
                    text = "鲸鲸",
                    style = MaterialTheme.typography.titleLarge,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = palette.ink
                )
            }

            TextButton(onClick = {
                onSave(currentCfg())
                onBack()
            }) {
                Text("保存", fontWeight = FontWeight.SemiBold, fontSize = 15.sp, color = palette.accent)
            }
        }

        HorizontalDivider(thickness = 0.5.dp, color = palette.border)

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .imePadding()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // 1. Hero Balance Card with live animated Jingjing
            AppleCard(cornerRadius = 20.dp, padding = 16.dp) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    JingjingPetAvatar(
                        state = petState,
                        size = 64.dp,
                        interactive = true
                    )

                    val primaryBal = balance?.balances?.firstOrNull { it.currency.equals("CNY", ignoreCase = true) }
                        ?: balance?.balances?.firstOrNull()
                    val sym = when (primaryBal?.currency?.uppercase()) {
                        "USD" -> "$"
                        "CNY" -> "¥"
                        else -> primaryBal?.currency?.let { "$it " } ?: "¥"
                    }

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "DeepSeek 余额",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                                color = palette.ink2
                            )
                            if (balance != null) {
                                val ok = balance.isAvailable
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(999.dp))
                                        .background((if (ok) palette.positive else palette.negative).copy(alpha = 0.12f))
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                ) {
                                    Text(
                                        text = if (ok) "可用" else "余额不足",
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (ok) palette.positive else palette.negative
                                    )
                                }
                            }
                        }

                        Text(
                            text = when {
                                apiKey.isBlank() -> "未配置"
                                primaryBal != null -> "$sym${primaryBal.totalBalance}"
                                isFetchingBalance -> "查询中..."
                                else -> "—"
                            },
                            style = TextStyle(
                                fontSize = 26.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = (-0.6).sp,
                                fontFeatureSettings = "tnum"
                            ),
                            color = palette.ink,
                            maxLines = 1
                        )
                    }

                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(palette.canvas)
                            .clickable(enabled = !isFetchingBalance && apiKey.isNotBlank()) {
                                onRefreshBalance(currentCfg())
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        if (isFetchingBalance) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = palette.accent
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = "刷新余额",
                                tint = if (apiKey.isNotBlank()) palette.accent else palette.ink3,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }

                if (!balanceError.isNullOrBlank()) {
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = balanceError,
                        fontSize = 12.5.sp,
                        color = palette.negative
                    )
                }

                val infos = balance?.balances.orEmpty()
                if (infos.isNotEmpty()) {
                    Spacer(Modifier.height(14.dp))
                    HorizontalDivider(thickness = 0.5.dp, color = palette.border)
                    Spacer(Modifier.height(12.dp))
                    infos.forEachIndexed { idx, info ->
                        val s = when (info.currency.uppercase()) {
                            "USD" -> "$"
                            "CNY" -> "¥"
                            else -> "${info.currency} "
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = if (infos.size > 1) "充值 (${info.currency})" else "充值余额",
                                    fontSize = 11.5.sp,
                                    color = palette.ink3
                                )
                                Text(
                                    text = "$s${info.toppedUpBalance}",
                                    style = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.SemiBold, fontFeatureSettings = "tnum"),
                                    color = palette.ink
                                )
                            }
                            Box(modifier = Modifier.width(0.5.dp).height(26.dp).background(palette.border))
                            Column(
                                modifier = Modifier.weight(1f).padding(start = 14.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = if (infos.size > 1) "赠送 (${info.currency})" else "赠送余额",
                                    fontSize = 11.5.sp,
                                    color = palette.ink3
                                )
                                Text(
                                    text = "$s${info.grantedBalance}",
                                    style = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.SemiBold, fontFeatureSettings = "tnum"),
                                    color = palette.ink
                                )
                            }
                        }
                        if (idx != infos.lastIndex) {
                            Spacer(Modifier.height(10.dp))
                        }
                    }
                }
            }

            // 2. API Key Section
            Column {
                AppleSectionHeader("API 密钥")
                AppleCard(cornerRadius = 18.dp, padding = 14.dp) {
                    OutlinedTextField(
                        value = apiKey,
                        onValueChange = { apiKey = it },
                        label = { Text("DeepSeek API Key") },
                        placeholder = { Text("sk-...") },
                        singleLine = true,
                        visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            IconButton(onClick = { showKey = !showKey }) {
                                Icon(
                                    imageVector = if (showKey) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                    contentDescription = if (showKey) "隐藏密钥" else "显示密钥"
                                )
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp)
                    )

                    if (!testResult.isNullOrBlank()) {
                        Spacer(Modifier.height(8.dp))
                        val ok = testResult.startsWith("连接成功")
                        Text(
                            text = testResult,
                            fontSize = 12.5.sp,
                            color = if (ok) palette.positive else palette.negative
                        )
                    }

                    Spacer(Modifier.height(12.dp))
                    OutlinedButton(
                        onClick = {
                            val cfg = currentCfg()
                            onTest(cfg)
                            onRefreshBalance(cfg)
                        },
                        enabled = !isTesting && apiKey.isNotBlank(),
                        modifier = Modifier.fillMaxWidth().height(44.dp),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text(if (isTesting) "测试中..." else "测试连接并查余额", fontWeight = FontWeight.Medium)
                    }
                }
            }

            // 2.5 Amap MCP Map Key Section (optional, direct client-side Streamable HTTP)
            Column {
                AppleSectionHeader("高德地图（可选）")
                AppleCard(cornerRadius = 18.dp, padding = 14.dp) {
                    OutlinedTextField(
                        value = amapApiKey,
                        onValueChange = { amapApiKey = it },
                        label = { Text("高德地图 Web 服务 Key（可选）") },
                        placeholder = { Text("填写「Web 服务」类型 Key") },
                        supportingText = { Text("在 lbs.amap.com 申请「Web 服务」类型 Key") },
                        singleLine = true,
                        visualTransformation = if (showAmapKey) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            IconButton(onClick = { showAmapKey = !showAmapKey }) {
                                Icon(
                                    imageVector = if (showAmapKey) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                    contentDescription = if (showAmapKey) "隐藏密钥" else "显示密钥"
                                )
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp)
                    )

                    if (!amapTestResult.isNullOrBlank()) {
                        Spacer(Modifier.height(8.dp))
                        val ok = amapTestResult.startsWith("连接成功")
                        Text(
                            text = amapTestResult,
                            fontSize = 12.5.sp,
                            color = if (ok) palette.positive else palette.negative
                        )
                    }

                    Spacer(Modifier.height(12.dp))
                    OutlinedButton(
                        onClick = { onTestAmap(amapApiKey.trim()) },
                        enabled = !isTestingAmap && amapApiKey.isNotBlank(),
                        modifier = Modifier.fillMaxWidth().height(44.dp),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text(if (isTestingAmap) "测试中..." else "测试高德连接", fontWeight = FontWeight.Medium)
                    }
                }
            }

            // 3. Voice Section
            Column {
                AppleSectionHeader("朗读声音")
                AppleCard(cornerRadius = 18.dp, padding = 14.dp) {
                    AppleSegmentedBar(
                        items = listOf(
                            "stella" to "女声 · Stella",
                            "tide" to "男声 · Tide"
                        ),
                        selectedKey = ttsVoice,
                        onSelect = { ttsVoice = it }
                    )
                }
            }

            // 4. Advanced Model Settings (collapsed by default)
            AppleCard(cornerRadius = 18.dp, padding = 0.dp) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showAdvanced = !showAdvanced }
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "高级设置",
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.ink
                    )
                    Icon(
                        imageVector = if (showAdvanced) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
                        contentDescription = null,
                        tint = palette.ink3,
                        modifier = Modifier.size(20.dp)
                    )
                }

                AnimatedVisibility(visible = showAdvanced) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 14.dp, end = 14.dp, bottom = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        HorizontalDivider(thickness = 0.5.dp, color = palette.border)
                        OutlinedTextField(
                            value = baseUrl,
                            onValueChange = { baseUrl = it },
                            label = { Text("接口地址") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp)
                        )
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedTextField(
                                value = visionModel,
                                onValueChange = { visionModel = it },
                                label = { Text("识图模型") },
                                singleLine = true,
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(14.dp)
                            )
                            OutlinedTextField(
                                value = chatModel,
                                onValueChange = { chatModel = it },
                                label = { Text("对话模型") },
                                singleLine = true,
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(14.dp)
                            )
                        }
                        OutlinedTextField(
                            value = reasonerModel,
                            onValueChange = { reasonerModel = it },
                            label = { Text("深度思考模型") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp)
                        )
                    }
                }
            }

            Spacer(Modifier.height(16.dp))
        }
    }
}
