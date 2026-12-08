package com.personal10k.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.personal10k.app.data.security.ThemeMode
import java.text.DecimalFormat
import java.util.Locale
import kotlin.math.abs

@Immutable
data class P10kPalette(
    val canvas: Color,
    val surface: Color,
    val well: Color,
    val ink: Color,
    val ink2: Color,
    val ink3: Color,
    val border: Color,
    val accent: Color,
    val accentSoft: Color,
    val positive: Color,
    val negative: Color,
    val warn: Color
)

private val LightPalette = P10kPalette(
    canvas = Color(0xFFF7F7F8),
    surface = Color(0xFFFFFFFF),
    well = Color(0xFFF1F2F6),
    ink = Color(0xFF111113),
    ink2 = Color(0xFF52525B),
    ink3 = Color(0xFF8A8A96),
    border = Color(0xFFE5E5EA),
    accent = Color(0xFF4F46E5),
    accentSoft = Color(0xFFEEF2FF),
    positive = Color(0xFF059669),
    negative = Color(0xFFDC2626),
    warn = Color(0xFFD97706)
)

private val DarkPalette = P10kPalette(
    canvas = Color(0xFF0D0E12),
    surface = Color(0xFF16181F),
    well = Color(0xFF1F222C),
    ink = Color(0xFFF4F4F6),
    ink2 = Color(0xFFA1A1B0),
    ink3 = Color(0xFF6F7285),
    border = Color(0xFF272A36),
    accent = Color(0xFF818CF8),
    accentSoft = Color(0xFF232645),
    positive = Color(0xFF34D399),
    negative = Color(0xFFF87171),
    warn = Color(0xFFFBBF24)
)

val LocalP10kPalette = staticCompositionLocalOf { LightPalette }

private val AppTypography = Typography(
    titleLarge = TextStyle(fontSize = 20.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.3).sp),
    titleMedium = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.2).sp),
    bodyMedium = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Normal),
    bodySmall = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Normal),
    labelMedium = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Medium),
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
    val palette = if (isDark) DarkPalette else LightPalette
    val colorScheme = if (isDark) {
        darkColorScheme(
            primary = palette.accent,
            onPrimary = Color(0xFF0D0E12),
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
            typography = AppTypography,
            content = content
        )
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
        return String.format(Locale.US, "%.2f万", value / 10000.0)
    }

    fun pct(ratio: Double): String = String.format(Locale.US, "%.1f%%", ratio * 100.0)
}
