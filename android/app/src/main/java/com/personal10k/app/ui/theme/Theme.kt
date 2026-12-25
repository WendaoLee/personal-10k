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
import androidx.compose.ui.text.font.Font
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
    canvas = Color(0xFFF3F4F6),
    surface = Color(0xFFFFFFFF),
    surfaceAlt = Color(0xFFF8FAFC),
    well = Color(0xFFEBEEF2),
    ink = Color(0xFF0F172A),
    ink2 = Color(0xFF475569),
    ink3 = Color(0xFF94A3B8),
    border = Color(0xFFE6E9EF),
    accent = Color(0xFF2563EB),
    accentSoft = Color(0xFFEFF6FF),
    indigo = Color(0xFF6366F1),
    purple = Color(0xFF7C3AED),
    teal = Color(0xFF0891B2),
    positive = Color(0xFF16A34A),
    negative = Color(0xFFEF4444),
    warn = Color(0xFFEA580C)
)

private val AppleDarkPalette = P10kPalette(
    isDark = true,
    canvas = Color(0xFF0B0B0E),
    surface = Color(0xFF16161A),
    surfaceAlt = Color(0xFF1E1E24),
    well = Color(0xFF232329),
    ink = Color(0xFFF8FAFC),
    ink2 = Color(0xFF94A3B8),
    ink3 = Color(0xFF64748B),
    border = Color(0xFF27272E),
    accent = Color(0xFF3B82F6),
    accentSoft = Color(0xFF172554),
    indigo = Color(0xFF818CF8),
    purple = Color(0xFFA78BFA),
    teal = Color(0xFF22D3EE),
    positive = Color(0xFF22C55E),
    negative = Color(0xFFF87171),
    warn = Color(0xFFFB923C)
)

val LocalP10kPalette = staticCompositionLocalOf { AppleLightPalette }

val PlusJakartaSans = FontFamily(
    Font(R.font.plus_jakarta_sans_regular, FontWeight.Normal),
    Font(R.font.plus_jakarta_sans_medium, FontWeight.Medium),
    Font(R.font.plus_jakarta_sans_semibold, FontWeight.SemiBold),
    Font(R.font.plus_jakarta_sans_bold, FontWeight.Bold)
)

private val AppleTypography = Typography(
    displayLarge = TextStyle(fontFamily = PlusJakartaSans, fontSize = 36.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.8).sp),
    displayMedium = TextStyle(fontFamily = PlusJakartaSans, fontSize = 32.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.7).sp),
    displaySmall = TextStyle(fontFamily = PlusJakartaSans, fontSize = 28.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.6).sp),
    headlineLarge = TextStyle(fontFamily = PlusJakartaSans, fontSize = 28.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.6).sp),
    headlineMedium = TextStyle(fontFamily = PlusJakartaSans, fontSize = 26.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp),
    headlineSmall = TextStyle(fontFamily = PlusJakartaSans, fontSize = 24.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp),
    titleLarge = TextStyle(fontFamily = PlusJakartaSans, fontSize = 21.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.4).sp),
    titleMedium = TextStyle(fontFamily = PlusJakartaSans, fontSize = 15.5.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.2).sp),
    titleSmall = TextStyle(fontFamily = PlusJakartaSans, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.15).sp),
    bodyLarge = TextStyle(fontFamily = PlusJakartaSans, fontSize = 15.sp, fontWeight = FontWeight.Normal, letterSpacing = (-0.1).sp),
    bodyMedium = TextStyle(fontFamily = PlusJakartaSans, fontSize = 14.5.sp, fontWeight = FontWeight.Normal, letterSpacing = (-0.1).sp),
    bodySmall = TextStyle(fontFamily = PlusJakartaSans, fontSize = 12.5.sp, fontWeight = FontWeight.Normal, letterSpacing = (-0.05).sp),
    labelLarge = TextStyle(fontFamily = PlusJakartaSans, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.1).sp),
    labelMedium = TextStyle(fontFamily = PlusJakartaSans, fontSize = 12.sp, fontWeight = FontWeight.Medium, letterSpacing = (-0.05).sp),
    labelSmall = TextStyle(fontFamily = PlusJakartaSans, fontSize = 11.sp, fontWeight = FontWeight.Medium, fontFeatureSettings = "tnum")
)

val TabularNumStyle = TextStyle(fontFamily = PlusJakartaSans, fontFeatureSettings = "tnum")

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
fun SolarIcon(
    @DrawableRes iconRes: Int,
    tint: Color,
    size: Dp = 24.dp,
    contentDescription: String? = null,
    modifier: Modifier = Modifier
) {
    Icon(
        painter = painterResource(id = iconRes),
        contentDescription = contentDescription,
        tint = tint,
        modifier = modifier.size(size)
    )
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
            acc.contains("huabei") || label.contains("花呗") ->
                BrandLogoSpec(R.drawable.ic_logo_huabei, fullBleed = true)
            acc.contains("alipay") || acc.contains("yuebao") || label.contains("支付宝") || label.contains("余额宝") ->
                BrandLogoSpec(R.drawable.ic_logo_alipay, fullBleed = true)
            acc.contains("wechat") || label.contains("微信") ->
                BrandLogoSpec(R.drawable.ic_logo_wechat, fullBleed = true)
            acc.contains("meituan") || label.contains("美团") ->
                BrandLogoSpec(R.drawable.ic_logo_meituan, fullBleed = true)
            acc.contains("jdbaitiao") || acc.contains("baitiao") || label.contains("白条") || label.contains("京东") ->
                BrandLogoSpec(R.drawable.ic_logo_jd, fullBleed = true)
            acc.contains("douyin") || label.contains("抖音") ->
                BrandLogoSpec(R.drawable.ic_logo_douyin, fullBleed = true)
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
                .background(vis.color.copy(alpha = if (palette.isDark) 0.14f else 0.08f)),
            contentAlignment = Alignment.Center
        ) {
            SolarIcon(
                iconRes = vis.iconRes,
                tint = vis.color,
                size = size * 0.66f
            )
        }
    }
}

data class CategoryVisual(@DrawableRes val iconRes: Int, val color: Color)

object CategoryVisuals {
    fun forAccount(account: String, row: String, palette: P10kPalette): CategoryVisual {
        return when {
            row == "X_FOOD" || account.contains("Food") -> CategoryVisual(R.drawable.ic_solar_cat_food, Color(0xFFEA580C))
            row == "X_TRANSPORT" || account.contains("Transport") -> CategoryVisual(R.drawable.ic_solar_cat_transport, Color(0xFF2563EB))
            row == "X_HOUSING" || account.contains("Housing") -> CategoryVisual(R.drawable.ic_solar_cat_housing, Color(0xFF6366F1))
            row == "X_HEALTH" || account.contains("Health") -> CategoryVisual(R.drawable.ic_solar_cat_health, Color(0xFFEF4444))
            row == "X_GROWTH" || account.contains("Growth") -> CategoryVisual(R.drawable.ic_solar_cat_growth, Color(0xFF7C3AED))
            row == "X_TRAVEL" || account.contains("Travel") -> CategoryVisual(R.drawable.ic_solar_cat_travel, Color(0xFF0891B2))
            row == "X_LIFESTYLE" || account.contains("Lifestyle") -> CategoryVisual(R.drawable.ic_solar_cat_lifestyle, Color(0xFFEC4899))
            row == "R_SALARY" || account.contains("Salary") -> CategoryVisual(R.drawable.ic_solar_cat_salary, Color(0xFF16A34A))
            row == "R_BONUS" || account.contains("Bonus") -> CategoryVisual(R.drawable.ic_solar_cat_bonus, Color(0xFF0D9488))
            row == "R_DIVIDEND" || row == "R_REALIZED" || account.contains("Investment") -> CategoryVisual(R.drawable.ic_solar_cat_invest, Color(0xFF6366F1))
            row == "A_MMF" -> CategoryVisual(R.drawable.ic_solar_cat_mmf, Color(0xFF16A34A))
            row == "A_CASH" -> CategoryVisual(R.drawable.ic_solar_cat_cash, Color(0xFF2563EB))
            row == "A_INSURANCE" -> CategoryVisual(R.drawable.ic_solar_cat_insurance, Color(0xFF0891B2))
            row == "A_EQUITY" -> CategoryVisual(R.drawable.ic_solar_cat_invest, Color(0xFF6366F1))
            row == "L_CC" || account.contains("CreditCard") -> CategoryVisual(R.drawable.ic_solar_cat_card, Color(0xFFEF4444))
            account.startsWith("Liabilities") -> CategoryVisual(R.drawable.ic_solar_cat_bank, Color(0xFFEA580C))
            else -> CategoryVisual(R.drawable.ic_solar_cat_receipt, palette.ink2)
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
