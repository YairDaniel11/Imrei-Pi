package com.siduri.app.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.sp

private val Light = lightColorScheme(
    primary = Color(0xFF7A4F00),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFFDDB0),
    onPrimaryContainer = Color(0xFF281800),
    secondary = Color(0xFF6B5B3E),
    background = Color(0xFFFFFBF5),
    surface = Color(0xFFFFFBF5),
    surfaceVariant = Color(0xFFF1E6D6),
    onSurfaceVariant = Color(0xFF4F4539),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFFBF3E8),
    surfaceContainer = Color(0xFFF6EDE0),
    surfaceContainerHigh = Color(0xFFF0E6D8),
    outlineVariant = Color(0xFFD9CBB8),
)

private val Dark = darkColorScheme(
    primary = Color(0xFFF2BD62),
    onPrimary = Color(0xFF432C00),
    primaryContainer = Color(0xFF5F4100),
    onPrimaryContainer = Color(0xFFFFDDB0),
    secondary = Color(0xFFD8C4A0),
    background = Color(0xFF000000),
    surface = Color(0xFF000000),
    surfaceVariant = Color(0xFF221E18),
    onSurfaceVariant = Color(0xFFD3C4B4),
    surfaceContainerLowest = Color(0xFF000000),
    surfaceContainerLow = Color(0xFF12100D),
    surfaceContainer = Color(0xFF1A1713),
    surfaceContainerHigh = Color(0xFF24201A),
    outlineVariant = Color(0xFF3D362C),
)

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
fun SiduriTheme(theme: String, dynamic: Boolean = false, content: @Composable () -> Unit) {
    val dark = isDark(theme)
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val scheme = when {
        dynamic && android.os.Build.VERSION.SDK_INT >= 31 ->
            if (dark) androidx.compose.material3.dynamicDarkColorScheme(ctx).copy(background = Color.Black, surface = Color.Black)
            else androidx.compose.material3.dynamicLightColorScheme(ctx)
        dark -> Dark
        else -> Light
    }
    MaterialTheme(colorScheme = scheme, typography = Compact) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl, content = content)
    }
}
