package com.siduri.app.ui

/**
 * Interface accent colors (buttons, focus ring, highlights): a preset for light and
 * one for dark themes.
 */
data class UiPalette(val id: String, val label: String, val primary: Int, val primaryDark: Int)

val UI_PALETTES = listOf(
    UiPalette("gold", "זהב", 0xFF7A4F00.toInt(), 0xFFF2BD62.toInt()),
    UiPalette("blue", "כחול", 0xFF1F5FA8.toInt(), 0xFFA5C8FF.toInt()),
    UiPalette("teal", "טורקיז", 0xFF006A64.toInt(), 0xFF80D5CD.toInt()),
    UiPalette("green", "ירוק", 0xFF2E6B2F.toInt(), 0xFF95D68E.toInt()),
    UiPalette("purple", "סגול", 0xFF6A4FA3.toInt(), 0xFFD0BCFF.toInt()),
    UiPalette("burgundy", "בורדו", 0xFF9A2B3F.toInt(), 0xFFFFB2BC.toInt()),
    UiPalette("navy", "כחול כהה", 0xFF2D3A6B.toInt(), 0xFFB8C4FF.toInt()),
    UiPalette("gray", "אפור", 0xFF4A5560.toInt(), 0xFFB9C8D4.toInt()),
)

fun palette(id: String): UiPalette = UI_PALETTES.firstOrNull { it.id == id } ?: UI_PALETTES.first()

/**
 * A theme (ערכת נושא): the colors of the prayer page and of the menus together.
 * reader*: the prayer text page. bg/surface/text/sub/line: menus and dialogs.
 */
data class Theme(
    val id: String,
    val label: String,
    val dark: Boolean,
    val readerBg: Int,
    val readerText: Int,
    val readerInstr: Int,
    val readerAccent: Int,
    val bg: Int,
    val surface: Int,
    val text: Int,
    val sub: Int,
    val line: Int,
)

object Themes {
    private fun c(v: Long) = v.toInt()

    val LIGHT = Theme("light", "בהיר", false,
        c(0xFFFFFDF8), c(0xFF1B1B1B), c(0xFF6B5B3E), c(0xFF8A5A00),
        c(0xFFFFFCF8), c(0xFFF6EDE0), c(0xFF1B1B1B), c(0xFF5F5A52), c(0xFFDDD3C4))
    val WHITE = Theme("white", "לבן נקי", false,
        c(0xFFFFFFFF), c(0xFF000000), c(0xFF555555), c(0xFF1F4E8C),
        c(0xFFFFFFFF), c(0xFFF0F0F0), c(0xFF000000), c(0xFF555555), c(0xFFD6D6D6))
    val SEPIA = Theme("sepia", "קלף", false,
        c(0xFFF4ECD8), c(0xFF3B2A14), c(0xFF7A5C3A), c(0xFF8B4513),
        c(0xFFF1E7CF), c(0xFFE6D9B8), c(0xFF3B2A14), c(0xFF6B5536), c(0xFFCDBA92))
    val GREEN = Theme("green", "ירוק רך", false,
        c(0xFFEEF4EA), c(0xFF1E2B1E), c(0xFF4F6B4F), c(0xFF2E6B2F),
        c(0xFFF1F6EE), c(0xFFDFEBD8), c(0xFF1E2B1E), c(0xFF4F5F4F), c(0xFFC5D6BC))
    val DARK = Theme("dark", "כהה", true,
        c(0xFF1C1B1A), c(0xFFE8E6E3), c(0xFFB3A48A), c(0xFFE0B050),
        c(0xFF1C1B1A), c(0xFF2A2826), c(0xFFE8E6E3), c(0xFFB0AAA0), c(0xFF403C37))
    val BLACK = Theme("black", "שחור", true,
        c(0xFF000000), c(0xFFE8E6E3), c(0xFFB3A48A), c(0xFFE0B050),
        c(0xFF000000), c(0xFF1A1917), c(0xFFE8E6E3), c(0xFFA8A296), c(0xFF34312D))
    val NIGHT = Theme("night", "לילה כחול", true,
        c(0xFF0F1724), c(0xFFD8E1EE), c(0xFF8FA6C4), c(0xFF7FB3FF),
        c(0xFF0F1724), c(0xFF1A2536), c(0xFFD8E1EE), c(0xFF9AAAC0), c(0xFF2B3A52))
    val CONTRAST = Theme("contrast", "ניגודיות גבוהה", true,
        c(0xFF000000), c(0xFFFFFFFF), c(0xFFFFD54F), c(0xFF4FC3F7),
        c(0xFF000000), c(0xFF101010), c(0xFFFFFFFF), c(0xFFFFE082), c(0xFF666666))

    /** Fixed themes, in the order of the settings list. */
    val ALL = listOf(LIGHT, WHITE, SEPIA, GREEN, DARK, BLACK, NIGHT, CONTRAST)

    const val SUN = "sun"
    const val SYSTEM = "system"

    /** Every choice in the settings, with the two automatic ones first. */
    val CHOICES: List<Pair<String, String>> =
        listOf(SUN to "אוטומטי: בהיר ביום, כהה בלילה", SYSTEM to "לפי הגדרת המכשיר") + ALL.map { it.id to it.label }

    fun label(id: String): String = CHOICES.firstOrNull { it.first == id }?.second ?: LIGHT.label

    /**
     * The theme to show now. [night]: it is between sunset and dawn (for "sun");
     * [systemDark]: the device is in dark mode (Android 10+; for "system").
     */
    fun resolve(id: String, night: Boolean, systemDark: Boolean): Theme = when (id) {
        SUN -> if (night) BLACK else LIGHT
        SYSTEM -> if (systemDark) BLACK else LIGHT
        else -> ALL.firstOrNull { it.id == id } ?: LIGHT
    }

    /** The accent for menus: the chosen interface color, light or dark variant. */
    fun accent(t: Theme, uiColor: String): Int = palette(uiColor).let { if (t.dark) it.primaryDark else it.primary }

    /** The next fixed theme (the reader toolbar's theme button goes round them). */
    fun next(current: Theme): Theme = ALL[(ALL.indexOf(current) + 1) % ALL.size]
}
