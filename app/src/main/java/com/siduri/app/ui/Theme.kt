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
    /** The time that comes next, in the list of the day's times. */
    val soon: Int,
    /** Corners of rows, buttons and cards, in dp. */
    val radius: Int = 12,
    /** Rows without focus: "card" (filled), "outline", or "line" (a line under each). */
    val rows: String = "card",
    /** The card of the present prayer filled with the accent, not only tinted by it. */
    val heroSolid: Boolean = false,
)

object Themes {
    private fun c(v: Long) = v.toInt()

    val CLEAN_LIGHT = Theme("clean", false,
        bg = c(0xFFFFFFFF), surface = c(0xFFF1F4F8), text = c(0xFF14213D), sub = c(0xFF4A5568), line = c(0xFFC3CBD8),
        accent = c(0xFF1D4ED8), onAccent = c(0xFFFFFFFF), focusRing = true, focusFill = c(0xFFEAF0FF), focusText = c(0xFF14213D),
        barBg = c(0xFF14213D), barText = c(0xFFFFFFFF), soon = c(0xFFB3121D),
        readerBg = c(0xFFFFFFFF), readerText = c(0xFF111111), readerInstr = c(0xFF8A5A00), readerAccent = c(0xFF1D4ED8))
    val CLEAN_DARK = Theme("clean", true,
        bg = c(0xFF0B101B), surface = c(0xFF222D45), text = c(0xFFF4F7FD), sub = c(0xFFC6CFDF), line = c(0xFF4D5C7A),
        accent = c(0xFF8FB6FF), onAccent = c(0xFF0B101B), focusRing = true, focusFill = c(0xFF2C4680), focusText = c(0xFFFFFFFF),
        barBg = c(0xFF000000), barText = c(0xFF8FB6FF), soon = c(0xFFFF9A90),
        readerBg = c(0xFF0B101B), readerText = c(0xFFF4F7FD), readerInstr = c(0xFFF2C67E), readerAccent = c(0xFF8FB6FF))

    val NIGHT_LIGHT = Theme("night", false,
        bg = c(0xFFFFF8EC), surface = c(0xFFF6EAD2), text = c(0xFF1C1C1C), sub = c(0xFF5A4E3C), line = c(0xFFCDB98F),
        accent = c(0xFF8A5200), onAccent = c(0xFFFFFFFF), focusRing = false, focusFill = c(0xFFF2B33D), focusText = c(0xFF121212),
        barBg = c(0xFF1C1C1C), barText = c(0xFFF2B33D), soon = c(0xFFB3121D),
        readerBg = c(0xFFFFF8EC), readerText = c(0xFF1C1C1C), readerInstr = c(0xFF8A5200), readerAccent = c(0xFF8A5200))
    val NIGHT_DARK = Theme("night", true,
        bg = c(0xFF0E0E0E), surface = c(0xFF2B2B2B), text = c(0xFFFFFFFF), sub = c(0xFFD2D2D2), line = c(0xFF5E5E5E),
        accent = c(0xFFF7BE50), onAccent = c(0xFF121212), focusRing = false, focusFill = c(0xFFF7BE50), focusText = c(0xFF121212),
        barBg = c(0xFF000000), barText = c(0xFFF7BE50), soon = c(0xFFFF9A90),
        readerBg = c(0xFF0E0E0E), readerText = c(0xFFF7F1E4), readerInstr = c(0xFFF7BE50), readerAccent = c(0xFFF7BE50))

    val CLASSIC_LIGHT = Theme("classic", false,
        bg = c(0xFFF6EFE0), surface = c(0xFFEDE3CC), text = c(0xFF2B1B12), sub = c(0xFF5C4632), line = c(0xFFC3B189),
        accent = c(0xFF7A1F2B), onAccent = c(0xFFFFFFFF), focusRing = false, focusFill = c(0xFF7A1F2B), focusText = c(0xFFFFFFFF),
        barBg = c(0xFF7A1F2B), barText = c(0xFFFFFFFF), soon = c(0xFFB3001B),
        readerBg = c(0xFFFBF6EA), readerText = c(0xFF2B1B12), readerInstr = c(0xFF7A1F2B), readerAccent = c(0xFF7A1F2B),
        tiles = true, uiFont = "serif")
    val CLASSIC_DARK = Theme("classic", true,
        bg = c(0xFF17100B), surface = c(0xFF38291F), text = c(0xFFF8EDD9), sub = c(0xFFD9C8AE), line = c(0xFF6E5847),
        accent = c(0xFFF3B3B9), onAccent = c(0xFF17100B), focusRing = false, focusFill = c(0xFFF3B3B9), focusText = c(0xFF17100B),
        barBg = c(0xFF4A0F18), barText = c(0xFFFFFFFF), soon = c(0xFFFF8A80),
        readerBg = c(0xFF17100B), readerText = c(0xFFF8EDD9), readerInstr = c(0xFFF3B3B9), readerAccent = c(0xFFF3B3B9),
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
