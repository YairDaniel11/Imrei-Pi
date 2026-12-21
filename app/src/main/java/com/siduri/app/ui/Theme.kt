package com.siduri.app.ui

/**
 * The look of the app: one of three styles (נקי, לילה, מסורתי), each in a light and a dark
 * variant. Menus use bg/surface/text/sub/line; the prayer page uses the reader* colors.
 * Focus: [focusRing] draws a thick ring in the accent over a light fill (נקי); otherwise the
 * focused row is filled with [focusFill] and its text turns [focusText] (לילה, מסורתי).
 */
data class Theme(
    val style: String,
    val dark: Boolean,
    val bg: Int,
    val surface: Int,
    val text: Int,
    val sub: Int,
    val line: Int,
    val accent: Int,
    val onAccent: Int,
    val focusRing: Boolean,
    val focusFill: Int,
    val focusText: Int,
    val barBg: Int,
    val barText: Int,
    val readerBg: Int,
    val readerText: Int,
    val readerInstr: Int,
    val readerAccent: Int,
    /** Home tiles in two columns (מסורתי) instead of a list. */
    val tiles: Boolean = false,
    /** The menus' typeface: "sans" or "serif" (a bundled Hebrew font). */
    val uiFont: String = "sans",
)

object Themes {
    private fun c(v: Long) = v.toInt()

    val CLEAN_LIGHT = Theme("clean", false,
        bg = c(0xFFFFFFFF), surface = c(0xFFF1F4F8), text = c(0xFF14213D), sub = c(0xFF4A5568), line = c(0xFFD9DEE7),
        accent = c(0xFF1D4ED8), onAccent = c(0xFFFFFFFF), focusRing = true, focusFill = c(0xFFEAF0FF), focusText = c(0xFF14213D),
        barBg = c(0xFF14213D), barText = c(0xFFFFFFFF),
        readerBg = c(0xFFFFFFFF), readerText = c(0xFF111111), readerInstr = c(0xFF8A5A00), readerAccent = c(0xFF1D4ED8))
    val CLEAN_DARK = Theme("clean", true,
        bg = c(0xFF0F1420), surface = c(0xFF1A2233), text = c(0xFFE8ECF4), sub = c(0xFFA7B0C0), line = c(0xFF2A3447),
        accent = c(0xFF7AA7FF), onAccent = c(0xFF0F1420), focusRing = true, focusFill = c(0xFF1F3156), focusText = c(0xFFFFFFFF),
        barBg = c(0xFF000000), barText = c(0xFF7AA7FF),
        readerBg = c(0xFF0F1420), readerText = c(0xFFE8ECF4), readerInstr = c(0xFFE8B86A), readerAccent = c(0xFF7AA7FF))

    val NIGHT_DARK = Theme("night", true,
        bg = c(0xFF121212), surface = c(0xFF1E1E1E), text = c(0xFFF2F2F2), sub = c(0xFFB8B8B8), line = c(0xFF2E2E2E),
        accent = c(0xFFF2B33D), onAccent = c(0xFF121212), focusRing = false, focusFill = c(0xFFF2B33D), focusText = c(0xFF121212),
        barBg = c(0xFF000000), barText = c(0xFFF2B33D),
        readerBg = c(0xFF121212), readerText = c(0xFFEDE6D6), readerInstr = c(0xFFF2B33D), readerAccent = c(0xFFF2B33D))
    val NIGHT_LIGHT = Theme("night", false,
        bg = c(0xFFFFF8EC), surface = c(0xFFF6EAD2), text = c(0xFF1C1C1C), sub = c(0xFF5A4E3C), line = c(0xFFE3D3B2),
        accent = c(0xFF9A5B00), onAccent = c(0xFFFFFFFF), focusRing = false, focusFill = c(0xFFF2B33D), focusText = c(0xFF121212),
        barBg = c(0xFF1C1C1C), barText = c(0xFFF2B33D),
        readerBg = c(0xFFFFF8EC), readerText = c(0xFF1C1C1C), readerInstr = c(0xFF8A5200), readerAccent = c(0xFF9A5B00))

    val CLASSIC_LIGHT = Theme("classic", false,
        bg = c(0xFFF6EFE0), surface = c(0xFFEDE3CC), text = c(0xFF2B1B12), sub = c(0xFF5C4632), line = c(0xFFD8C9A8),
        accent = c(0xFF7A1F2B), onAccent = c(0xFFFFFFFF), focusRing = false, focusFill = c(0xFF7A1F2B), focusText = c(0xFFFFFFFF),
        barBg = c(0xFF7A1F2B), barText = c(0xFFFFFFFF),
        readerBg = c(0xFFFBF6EA), readerText = c(0xFF2B1B12), readerInstr = c(0xFF7A1F2B), readerAccent = c(0xFF7A1F2B),
        tiles = true, uiFont = "serif")
    val CLASSIC_DARK = Theme("classic", true,
        bg = c(0xFF1E1712), surface = c(0xFF2A2019), text = c(0xFFEFE3CC), sub = c(0xFFC2B095), line = c(0xFF43352A),
        accent = c(0xFFE8A3AA), onAccent = c(0xFF1E1712), focusRing = false, focusFill = c(0xFF8E2A37), focusText = c(0xFFFFFFFF),
        barBg = c(0xFF5E1621), barText = c(0xFFFFFFFF),
        readerBg = c(0xFF1E1712), readerText = c(0xFFEFE3CC), readerInstr = c(0xFFE8A3AA), readerAccent = c(0xFFE8A3AA),
        tiles = true, uiFont = "serif")

    val STYLES = listOf("clean" to "נקי", "night" to "לילה", "classic" to "מסורתי")
    val MODES = listOf("system" to "לפי המכשיר", "light" to "בהיר", "dark" to "כהה", "sun" to "בהיר ביום, כהה בלילה")

    /** [night]: it is between sunset and dawn (for mode "sun"); [systemDark]: the device is in dark mode. */
    fun resolve(style: String, mode: String, night: Boolean, systemDark: Boolean): Theme {
        val dark = when (mode) { "dark" -> true; "light" -> false; "sun" -> night; else -> systemDark }
        return when (style) {
            "night" -> if (dark) NIGHT_DARK else NIGHT_LIGHT
            "classic" -> if (dark) CLASSIC_DARK else CLASSIC_LIGHT
            else -> if (dark) CLEAN_DARK else CLEAN_LIGHT
        }
    }
}
