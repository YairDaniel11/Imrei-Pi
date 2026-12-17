package com.siduri.app.ui

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.sp

/**
 * An interface color preset: accent colors for light and dark, and a faint
 * tint of the same hue for surfaces.
 */
data class UiPalette(
    val id: String,
    val label: String,
    val primary: Long, val onContainer: Long, val container: Long, val surfaceTint: Long,
    val primaryDark: Long, val containerDark: Long, val onContainerDark: Long, val surfaceTintDark: Long,
)

val UI_PALETTES = listOf(
    UiPalette("gold", "זהב", 0xFF7A4F00, 0xFF281800, 0xFFFFDDB0, 0xFFF6EDE0, 0xFFF2BD62, 0xFF5F4100, 0xFFFFDDB0, 0xFF1A1713),
    UiPalette("blue", "כחול", 0xFF1F5FA8, 0xFF001B3D, 0xFFD4E3FF, 0xFFECEFF6, 0xFFA5C8FF, 0xFF00468B, 0xFFD4E3FF, 0xFF13161C),
    UiPalette("teal", "טורקיז", 0xFF006A64, 0xFF00201E, 0xFF9DF2EA, 0xFFE7F1EF, 0xFF80D5CD, 0xFF00504B, 0xFF9DF2EA, 0xFF111917),
    UiPalette("green", "ירוק", 0xFF2E6B2F, 0xFF002203, 0xFFB0F2A8, 0xFFEAF1E6, 0xFF95D68E, 0xFF14521A, 0xFFB0F2A8, 0xFF131913),
    UiPalette("purple", "סגול", 0xFF6A4FA3, 0xFF22005D, 0xFFE9DDFF, 0xFFF1EDF6, 0xFFD0BCFF, 0xFF513688, 0xFFE9DDFF, 0xFF17151C),
    UiPalette("burgundy", "בורדו", 0xFF9A2B3F, 0xFF3F0012, 0xFFFFD9DD, 0xFFF7ECEC, 0xFFFFB2BC, 0xFF7C1229, 0xFFFFD9DD, 0xFF1C1415),
    UiPalette("navy", "כחול כהה", 0xFF2D3A6B, 0xFF0A1440, 0xFFDCE1FF, 0xFFEEEFF4, 0xFFB8C4FF, 0xFF243266, 0xFFDCE1FF, 0xFF141518),
    UiPalette("gray", "אפור", 0xFF4A5560, 0xFF111D27, 0xFFD5E4F0, 0xFFEFF0F1, 0xFFB9C8D4, 0xFF3A4752, 0xFFD5E4F0, 0xFF161718),
)

private fun Color.shift(f: Float) = Color(
    (red + f).coerceIn(0f, 1f), (green + f).coerceIn(0f, 1f), (blue + f).coerceIn(0f, 1f),
)

private fun lightFor(p: UiPalette): ColorScheme {
    val tint = Color(p.surfaceTint)
    return lightColorScheme(
        primary = Color(p.primary),
        onPrimary = Color.White,
        primaryContainer = Color(p.container),
        onPrimaryContainer = Color(p.onContainer),
        secondary = Color(p.primary),
        background = Color(0xFFFFFCF8),
        surface = Color(0xFFFFFCF8),
        surfaceVariant = tint,
        surfaceContainerLowest = Color.White,
        surfaceContainerLow = tint.shift(0.02f),
        surfaceContainer = tint,
        surfaceContainerHigh = tint.shift(-0.03f),
        outlineVariant = tint.shift(-0.12f),
    )
}

private fun darkFor(p: UiPalette): ColorScheme {
    val tint = Color(p.surfaceTintDark)
    return darkColorScheme(
        primary = Color(p.primaryDark),
        onPrimary = Color.Black,
        primaryContainer = Color(p.containerDark),
        onPrimaryContainer = Color(p.onContainerDark),
        secondary = Color(p.primaryDark),
        background = Color.Black,
        surface = Color.Black,
        surfaceVariant = tint.shift(0.04f),
        surfaceContainerLowest = Color.Black,
        surfaceContainerLow = tint.shift(-0.02f),
        surfaceContainer = tint,
        surfaceContainerHigh = tint.shift(0.05f),
        outlineVariant = tint.shift(0.15f),
    )
}

/** Slightly tighter type than the Material defaults, for 2.8" screens. */
private val Compact = Typography().let { t ->
    t.copy(
        titleLarge = t.titleLarge.copy(fontSize = 20.sp),
        titleMedium = t.titleMedium.copy(fontSize = 17.sp, fontWeight = FontWeight.SemiBold),
        bodyLarge = t.bodyLarge.copy(fontSize = 16.sp),
        bodyMedium = t.bodyMedium.copy(fontSize = 14.sp),
        labelSmall = TextStyle(fontSize = 11.sp),
    )
}

@Composable
fun isDark(theme: String): Boolean = when (theme) {
    "dark" -> true
    "light" -> false
    else -> isSystemInDarkTheme()
}

@Composable
fun SiduriTheme(theme: String, uiColor: String = "gold", content: @Composable () -> Unit) {
    val dark = isDark(theme)
    val ctx = LocalContext.current
    val scheme = if (uiColor == "system" && Build.VERSION.SDK_INT >= 31) {
        if (dark) dynamicDarkColorScheme(ctx).copy(background = Color.Black, surface = Color.Black)
        else dynamicLightColorScheme(ctx)
    } else {
        val p = UI_PALETTES.firstOrNull { it.id == uiColor } ?: UI_PALETTES.first()
        if (dark) darkFor(p) else lightFor(p)
    }
    MaterialTheme(colorScheme = scheme, typography = Compact) {
        // without a root Surface the default content color is black, which hides icons in dark mode
        CompositionLocalProvider(
            LocalLayoutDirection provides LayoutDirection.Rtl,
            androidx.compose.material3.LocalContentColor provides scheme.onSurface,
            content = content,
        )
    }
}
