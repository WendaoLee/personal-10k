package com.personal10k.app.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material3.Text
import com.personal10k.app.data.security.ThemeMode
import java.text.DecimalFormat
import java.util.Locale
import kotlin.math.abs

@Immutable
data class P10kPalette(
    val isDark: Boolean,
    val canvas: Color,        // iOS System Grouped Background
    val surface: Color,       // iOS Secondary System Grouped Background (Cards)
    val well: Color,          // iOS Tertiary Fill / Segmented track
    val ink: Color,           // iOS Label
    val ink2: Color,          // iOS Secondary Label
    val ink3: Color,          // iOS Tertiary Label
    val border: Color,        // iOS Hairline Separator
    val accent: Color,        // iOS System Blue
    val accentSoft: Color,    // Soft Blue Tint
    val indigo: Color,        // iOS System Indigo
    val teal: Color,          // iOS System Teal
    val positive: Color,      // iOS System Green
    val negative: Color,      // iOS System Red
    val warn: Color           // iOS System Orange
)

private val AppleLightPalette = P10kPalette(
    isDark = false,
    canvas = Color(0xFFF2F2F7),
    surface = Color(0xFFFFFFFF),
    well = Color(0xFFE5E5EA),
    ink = Color(0xFF000000),
    ink2 = Color(0xFF6E6E73),
    ink3 = Color(0xFF8E8E93),
    border = Color(0xFFDCDCE0),
    accent = Color(0xFF007AFF),
    accentSoft = Color(0xFFEAF3FF),
    indigo = Color(0xFF5856D6),
    teal = Color(0xFF30B0C7),
    positive = Color(0xFF28A745),
    negative = Color(0xFFFF3B30),
    warn = Color(0xFFFF9500)
)

private val AppleDarkPalette = P10kPalette(
    isDark = true,
    canvas = Color(0xFF000000),
    surface = Color(0xFF1C1C1E),
    well = Color(0xFF2C2C2E),
    ink = Color(0xFFFFFFFF),
    ink2 = Color(0xFFAEAEB2),
    ink3 = Color(0xFF8E8E93),
    border = Color(0xFF38383A),
    accent = Color(0xFF0A84FF),
    accentSoft = Color(0xFF142840),
    indigo = Color(0xFF5E5CE6),
    teal = Color(0xFF40C8E0),
    positive = Color(0xFF30D158),
    negative = Color(0xFFFF453A),
    warn = Color(0xFFFF9F0A)
)

val LocalP10kPalette = staticCompositionLocalOf { AppleLightPalette }

private val AppleTypography = Typography(
    headlineSmall = TextStyle(fontSize = 26.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp),
    titleLarge = TextStyle(fontSize = 21.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.4).sp),
    titleMedium = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.25).sp),
    bodyMedium = TextStyle(fontSize = 14.5.sp, fontWeight = FontWeight.Normal, letterSpacing = (-0.1).sp),
    bodySmall = TextStyle(fontSize = 12.5.sp, fontWeight = FontWeight.Normal),
    labelMedium = TextStyle(fontSize = 12.5.sp, fontWeight = FontWeight.Medium, letterSpacing = (-0.1).sp),
    labelSmall = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.Medium, fontFamily = FontFamily.Monospace)
)

@Composable
fun Personal10KTheme(
    themeMode: ThemeMode,
    content: @Composable () -> Unit
) {
    val isDark = when (themeMode) {
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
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
    cornerRadius: Dp = 20.dp,
    padding: Dp = 16.dp,
    content: @Composable ColumnScope.() -> Unit
) {
    val palette = LocalP10kPalette.current
    val shape = RoundedCornerShape(cornerRadius)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (!palette.isDark) {
                    Modifier.shadow(
                        elevation = 2.dp,
                        shape = shape,
                        ambientColor = Color.Black.copy(alpha = 0.05f),
                        spotColor = Color.Black.copy(alpha = 0.06f)
                    )
                } else Modifier
            )
            .clip(shape)
            .background(palette.surface)
            .padding(padding),
        content = content
    )
}

@Composable
fun AppleSectionHeader(text: String, modifier: Modifier = Modifier) {
    val palette = LocalP10kPalette.current
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        fontWeight = FontWeight.Medium,
        color = palette.ink2,
        modifier = modifier.padding(start = 12.dp, bottom = 6.dp, top = 4.dp)
    )
}

@Composable
fun AppleIconBadge(
    icon: ImageVector,
    tintBg: Color,
    size: Dp = 30.dp
) {
    Box(
        modifier = Modifier
            .size(size)
            .clip(RoundedCornerShape(8.dp))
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

@Composable
fun AppleSegmentedBar(
    items: List<Pair<String, String>>,
    selectedKey: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalP10kPalette.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(if (palette.isDark) palette.well else Color(0xFFE5E5EA).copy(alpha = 0.78f))
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        items.forEach { (key, label) ->
            val active = key == selectedKey
            val pillShape = RoundedCornerShape(9.5.dp)
            Box(
                modifier = Modifier
                    .weight(1f)
                    .then(
                        if (active && !palette.isDark) {
                            Modifier.shadow(2.dp, pillShape, spotColor = Color.Black.copy(alpha = 0.12f))
                        } else Modifier
                    )
                    .clip(pillShape)
                    .background(if (active) palette.surface else Color.Transparent)
                    .clickable { onSelect(key) }
                    .padding(vertical = 7.dp, horizontal = 2.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    fontSize = 11.5.sp,
                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                    color = if (active) palette.ink else palette.ink2,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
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
