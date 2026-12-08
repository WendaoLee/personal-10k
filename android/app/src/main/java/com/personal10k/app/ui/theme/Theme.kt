package com.personal10k.app.ui.theme

import androidx.annotation.DrawableRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CreditCard
import androidx.compose.material.icons.rounded.DirectionsBus
import androidx.compose.material.icons.rounded.Flight
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LocalHospital
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.ShoppingBag
import androidx.compose.material.icons.rounded.ShowChart
import androidx.compose.material.icons.rounded.Work
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.personal10k.app.R
import com.personal10k.app.data.security.ThemeMode
import java.text.DecimalFormat
import java.util.Locale
import kotlin.math.abs

@Immutable
data class P10kPalette(
    val isDark: Boolean,
    val canvas: Color,        // iOS System Grouped Background
    val surface: Color,       // iOS Secondary System Grouped Background (Cards)
    val surfaceAlt: Color,    // Subtle zebra / secondary elevated surface
    val well: Color,          // iOS Tertiary Fill / Segmented track
    val ink: Color,           // iOS Primary Label
    val ink2: Color,          // iOS Secondary Label
    val ink3: Color,          // iOS Tertiary Label
    val border: Color,        // iOS Hairline Separator
    val accent: Color,        // iOS System Blue
    val accentSoft: Color,    // Soft Blue Tint
    val indigo: Color,        // iOS System Indigo
    val purple: Color,        // iOS System Purple
    val teal: Color,          // iOS System Teal
    val positive: Color,      // iOS System Green
    val negative: Color,      // iOS System Red
    val warn: Color           // iOS System Orange
)

private val AppleLightPalette = P10kPalette(
    isDark = false,
    canvas = Color(0xFFF2F2F7),
    surface = Color(0xFFFFFFFF),
    surfaceAlt = Color(0xFFF9F9FB),
    well = Color(0xFFE5E5EA),
    ink = Color(0xFF000000),
    ink2 = Color(0xFF636366),
    ink3 = Color(0xFF8E8E93),
    border = Color(0xFFC6C6C8).copy(alpha = 0.55f),
    accent = Color(0xFF007AFF),
    accentSoft = Color(0xFFE8F2FF),
    indigo = Color(0xFF5856D6),
    purple = Color(0xFFAF52DE),
    teal = Color(0xFF30B0C7),
    positive = Color(0xFF34C759),
    negative = Color(0xFFFF3B30),
    warn = Color(0xFFFF9500)
)

private val AppleDarkPalette = P10kPalette(
    isDark = true,
    canvas = Color(0xFF000000),
    surface = Color(0xFF1C1C1E),
    surfaceAlt = Color(0xFF242426),
    well = Color(0xFF2C2C2E),
    ink = Color(0xFFFFFFFF),
    ink2 = Color(0xFFAEAEB2),
    ink3 = Color(0xFF8E8E93),
    border = Color(0xFF38383A),
    accent = Color(0xFF0A84FF),
    accentSoft = Color(0xFF122742),
    indigo = Color(0xFF5E5CE6),
    purple = Color(0xFFBF5AF2),
    teal = Color(0xFF40C8E0),
    positive = Color(0xFF30D158),
    negative = Color(0xFFFF453A),
    warn = Color(0xFFFF9F0A)
)

val LocalP10kPalette = staticCompositionLocalOf { AppleLightPalette }

private val AppleTypography = Typography(
    headlineSmall = TextStyle(fontSize = 28.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.6).sp),
    titleLarge = TextStyle(fontSize = 22.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.45).sp),
    titleMedium = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.25).sp),
    bodyMedium = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.Normal, letterSpacing = (-0.15).sp),
    bodySmall = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Normal, letterSpacing = (-0.05).sp),
    labelMedium = TextStyle(fontSize = 12.5.sp, fontWeight = FontWeight.Medium, letterSpacing = (-0.1).sp),
    labelSmall = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.Medium, fontFeatureSettings = "tnum")
)

val TabularNumStyle = TextStyle(fontFeatureSettings = "tnum")

@Composable
fun resolveIsDark(themeMode: ThemeMode): Boolean = when (themeMode) {
    ThemeMode.LIGHT -> false
    ThemeMode.DARK -> true
    ThemeMode.SYSTEM -> isSystemInDarkTheme()
}

@Composable
fun Personal10KTheme(
    themeMode: ThemeMode,
    content: @Composable () -> Unit
) {
    val isDark = resolveIsDark(themeMode)
    val palette = if (isDark) AppleDarkPalette else AppleLightPalette
    val colorScheme = if (isDark) {
        darkColorScheme(
            primary = palette.accent,
            onPrimary = Color.White,
            background = palette.canvas,
            onBackground = palette.ink,
            surface = palette.surface,
            onSurface = palette.ink,
            surfaceVariant = palette.well,
            onSurfaceVariant = palette.ink2,
            outline = palette.border,
            error = palette.negative
        )
    } else {
        lightColorScheme(
            primary = palette.accent,
            onPrimary = Color.White,
            background = palette.canvas,
            onBackground = palette.ink,
            surface = palette.surface,
            onSurface = palette.ink,
            surfaceVariant = palette.well,
            onSurfaceVariant = palette.ink2,
            outline = palette.border,
            error = palette.negative
        )
    }

    CompositionLocalProvider(LocalP10kPalette provides palette) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = AppleTypography,
            content = content
        )
    }
}

@Composable
fun AppleCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 18.dp,
    padding: Dp = 16.dp,
    content: @Composable ColumnScope.() -> Unit
) {
    val palette = LocalP10kPalette.current
    val shape = RoundedCornerShape(cornerRadius)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(palette.surface)
            .padding(padding),
        content = content
    )
}

@Composable
fun AppleSectionHeader(
    text: String,
    trailing: String? = null,
    modifier: Modifier = Modifier
) {
    val palette = LocalP10kPalette.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            fontSize = 12.5.sp,
            fontWeight = FontWeight.Medium,
            color = palette.ink2
        )
        if (!trailing.isNullOrBlank()) {
            Text(
                text = trailing,
                style = MaterialTheme.typography.labelSmall,
                color = palette.ink3
            )
        }
    }
}

@Composable
fun AppleIconBadge(
    icon: ImageVector,
    tintBg: Color,
    size: Dp = 30.dp,
    cornerRadius: Dp = 8.dp
) {
    Box(
        modifier = Modifier
            .size(size)
            .clip(RoundedCornerShape(cornerRadius))
            .background(tintBg),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.size(size * 0.58f)
        )
    }
}

/**
 * Authentic Cupertino UISwitch (51x31dp capsule, Apple System Green active fill, spring-animated white thumb).
 */
@Composable
fun AppleToggle(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalP10kPalette.current
    val haptic = LocalHapticFeedback.current
    val trackColor by animateColorAsState(
        targetValue = if (checked) palette.positive else if (palette.isDark) Color(0xFF39393D) else Color(0xFFE9E9EA),
        animationSpec = tween(180),
        label = "toggleTrack"
    )
    val thumbOffset by animateDpAsState(
        targetValue = if (checked) 22.dp else 2.dp,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow),
        label = "toggleThumb"
    )

    Box(
        modifier = modifier
            .width(51.dp)
            .height(31.dp)
            .clip(CircleShape)
            .background(trackColor)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onCheckedChange(!checked)
            },
        contentAlignment = Alignment.CenterStart
    ) {
        Box(
            modifier = Modifier
                .offset(x = thumbOffset)
                .size(27.dp)
                .shadow(2.dp, CircleShape, spotColor = Color.Black.copy(alpha = 0.22f))
                .clip(CircleShape)
                .background(Color.White)
        )
    }
}

@Composable
fun AppleSegmentedBar(
    items: List<Pair<String, String>>,
    selectedKey: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalP10kPalette.current
    val haptic = LocalHapticFeedback.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(if (palette.isDark) Color(0xFF2C2C2E) else Color(0xFF767680).copy(alpha = 0.12f))
            .padding(2.5.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        items.forEach { (key, label) ->
            val active = key == selectedKey
            val pillShape = RoundedCornerShape(8.dp)
            Box(
                modifier = Modifier
                    .weight(1f)
                    .then(
                        if (active && !palette.isDark) {
                            Modifier.shadow(1.5.dp, pillShape, spotColor = Color.Black.copy(alpha = 0.14f))
                        } else Modifier
                    )
                    .clip(pillShape)
                    .background(
                        when {
                            active && palette.isDark -> Color(0xFF636366).copy(alpha = 0.55f)
                            active -> palette.surface
                            else -> Color.Transparent
                        }
                    )
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) {
                        if (!active) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSelect(key)
                        }
                    }
                    .padding(vertical = 7.dp, horizontal = 2.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    fontSize = 12.sp,
                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                    color = if (active) palette.ink else palette.ink2,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

data class BrandLogoSpec(
    @DrawableRes val resId: Int,
    val fullBleed: Boolean
)

object BrandLogos {
    fun forAccount(account: String, name: String = ""): BrandLogoSpec? {
        val isBalanceSheet = account.isBlank() || account.startsWith("Assets:") || account.startsWith("Liabilities:")
        if (!isBalanceSheet) return null
        val acc = account.lowercase()
        val label = name.lowercase()
        return when {
            acc.contains("alipay") || acc.contains("yuebao") || label.contains("支付宝") || label.contains("余额宝") ->
                BrandLogoSpec(R.drawable.ic_logo_alipay, fullBleed = true)
            acc.contains("wechat") || label.contains("微信") ->
                BrandLogoSpec(R.drawable.ic_logo_wechat, fullBleed = true)
            acc.contains("meituan") || label.contains("美团") ->
                BrandLogoSpec(R.drawable.ic_logo_meituan, fullBleed = true)
            acc.contains("cmb") || acc.contains("zhaozhaobao") || acc.contains("ezhaodai") ||
                label.contains("招行") || label.contains("招商") || label.contains("朝朝宝") || label.contains("e招贷") ->
                BrandLogoSpec(R.drawable.ic_logo_cmb, fullBleed = false)
            acc.contains("ccb") || label.contains("建行") || label.contains("建设银行") ->
                BrandLogoSpec(R.drawable.ic_logo_ccb, fullBleed = false)
            acc.contains("abc") || label.contains("农行") || label.contains("农业银行") ->
                BrandLogoSpec(R.drawable.ic_logo_abc, fullBleed = false)
            acc.contains("icbc") || label.contains("工行") || label.contains("工商银行") ->
                BrandLogoSpec(R.drawable.ic_logo_icbc, fullBleed = false)
            acc.contains("bocom") || acc.contains("comm") || label.contains("交行") || label.contains("交通银行") ->
                BrandLogoSpec(R.drawable.ic_logo_bocom, fullBleed = false)
            acc.contains("boc") || label.contains("中行") || label.contains("中国银行") ->
                BrandLogoSpec(R.drawable.ic_logo_boc, fullBleed = false)
            acc.contains("psbc") || label.contains("邮储") || label.contains("邮政") ->
                BrandLogoSpec(R.drawable.ic_logo_psbc, fullBleed = false)
            else -> null
        }
    }
}

@Composable
fun AccountBadge(
    account: String,
    name: String = "",
    row: String = "",
    size: Dp = 36.dp,
    cornerRadius: Dp = 10.dp
) {
    val palette = LocalP10kPalette.current
    val brand = BrandLogos.forAccount(account, name)
    val shape = RoundedCornerShape(cornerRadius)
    if (brand != null) {
        if (brand.fullBleed) {
            Box(
                modifier = Modifier
                    .size(size)
                    .clip(shape),
                contentAlignment = Alignment.Center
            ) {
                Image(
                    painter = painterResource(id = brand.resId),
                    contentDescription = name.ifBlank { account },
                    modifier = Modifier.fillMaxSize()
                )
            }
        } else {
            Box(
                modifier = Modifier
                    .size(size)
                    .clip(shape)
                    .background(Color.White)
                    .border(
                        width = 0.5.dp,
                        color = if (palette.isDark) Color.White.copy(alpha = 0.14f) else palette.border,
                        shape = shape
                    )
                    .padding(size * 0.15f),
                contentAlignment = Alignment.Center
            ) {
                Image(
                    painter = painterResource(id = brand.resId),
                    contentDescription = name.ifBlank { account },
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
    } else {
        val vis = CategoryVisuals.forAccount(account, row, palette)
        Box(
            modifier = Modifier
                .size(size)
                .clip(shape)
                .background(vis.color.copy(alpha = if (palette.isDark) 0.22f else 0.13f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = vis.icon,
                contentDescription = null,
                tint = vis.color,
                modifier = Modifier.size(size * 0.54f)
            )
        }
    }
}

data class CategoryVisual(val icon: ImageVector, val color: Color)

object CategoryVisuals {
    fun forAccount(account: String, row: String, palette: P10kPalette): CategoryVisual {
        return when {
            row == "X_FOOD" || account.contains("Food") -> CategoryVisual(Icons.Rounded.Restaurant, Color(0xFFFF9500))
            row == "X_TRANSPORT" || account.contains("Transport") -> CategoryVisual(Icons.Rounded.DirectionsBus, Color(0xFF007AFF))
            row == "X_HOUSING" || account.contains("Housing") -> CategoryVisual(Icons.Rounded.Home, Color(0xFF5856D6))
            row == "X_HEALTH" || account.contains("Health") -> CategoryVisual(Icons.Rounded.LocalHospital, Color(0xFFFF3B30))
            row == "X_GROWTH" || account.contains("Growth") -> CategoryVisual(Icons.Rounded.AutoAwesome, Color(0xFFAF52DE))
            row == "X_TRAVEL" || account.contains("Travel") -> CategoryVisual(Icons.Rounded.Flight, Color(0xFF30B0C7))
            row == "X_LIFESTYLE" || account.contains("Lifestyle") -> CategoryVisual(Icons.Rounded.ShoppingBag, Color(0xFFFF2D55))
            row == "R_SALARY" || account.contains("Salary") -> CategoryVisual(Icons.Rounded.Work, Color(0xFF34C759))
            row == "R_BONUS" || account.contains("Bonus") -> CategoryVisual(Icons.Rounded.Payments, Color(0xFF30B0C7))
            row == "R_DIVIDEND" || row == "R_REALIZED" || account.contains("Investment") -> CategoryVisual(Icons.Rounded.ShowChart, Color(0xFF5856D6))
            row == "A_MMF" -> CategoryVisual(Icons.Rounded.Savings, Color(0xFF34C759))
            row == "A_CASH" -> CategoryVisual(Icons.Rounded.AccountBalanceWallet, Color(0xFF007AFF))
            row == "A_INSURANCE" -> CategoryVisual(Icons.Rounded.Shield, Color(0xFF30B0C7))
            row == "A_EQUITY" -> CategoryVisual(Icons.Rounded.ShowChart, Color(0xFF5856D6))
            row == "L_CC" || account.contains("CreditCard") -> CategoryVisual(Icons.Rounded.CreditCard, Color(0xFFFF3B30))
            account.startsWith("Liabilities") -> CategoryVisual(Icons.Rounded.AccountBalance, Color(0xFFFF9500))
            else -> CategoryVisual(Icons.Rounded.ReceiptLong, palette.ink2)
        }
    }
}

object MoneyFmt {
    const val MASK = "••••"
    private val commaFmt = DecimalFormat("#,##0.00")

    fun amount(value: Double, masked: Boolean, withSymbol: Boolean = true, signed: Boolean = false): String {
        if (masked) return if (withSymbol) "¥ $MASK" else MASK
        val absStr = commaFmt.format(abs(value))
        val sign = when {
            value < -0.005 -> "-"
            signed && value > 0.005 -> "+"
            else -> ""
        }
        return if (withSymbol) "${sign}¥$absStr" else "${sign}$absStr"
    }

    /** Form 10-K style: negative numbers shown in accounting parentheses (1,234.56) */
    fun accounting(value: Double, masked: Boolean, withSymbol: Boolean = false): String {
        if (masked) return MASK
        if (abs(value) < 0.005) return "—"
        val absStr = commaFmt.format(abs(value))
        val prefix = if (withSymbol) "¥" else ""
        return if (value < 0) "($prefix$absStr)" else "$prefix$absStr"
    }

    fun wan(value: Double, masked: Boolean): String {
        if (masked) return MASK
        return String.format(Locale.US, "%.1f万", value / 10000.0)
    }

    fun wanShort(value: Double, masked: Boolean): String {
        if (masked) return MASK
        return if (abs(value) < 1000.0 && abs(value) > 0.005) {
            String.format(Locale.US, "%.0f", value)
        } else {
            String.format(Locale.US, "%.1f万", value / 10000.0)
        }
    }

    fun pct(ratio: Double): String = String.format(Locale.US, "%.1f%%", ratio * 100.0)
}
