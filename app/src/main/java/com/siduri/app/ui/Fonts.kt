package com.siduri.app.ui

import android.content.Context
import android.graphics.Typeface

/**
 * Fonts for the prayer text (all with nikud), bundled in assets/fonts under the SIL Open
 * Font License, plus the phone's own. Ezra SIL is downloaded at build time. Only Ezra SIL and
 * Noto Serif Hebrew have te'amim.
 */
object Fonts {
    data class Font(val id: String, val label: String, val file: String?)

    val ALL = listOf(
        Font("david", "דוד", "DavidLibre-Regular.ttf"),
        Font("frank", "פרנק רוהל", "FrankRuhlLibre.ttf"),
        Font("noto", "נוטו סריף", "NotoSerifHebrew.ttf"),
        Font("ezra", "עזרא SIL", "EzraSIL.ttf"),
        Font("alef", "אלף", "Alef-Regular.ttf"),
        Font("system", "של המכשיר", null),
    )

    private val cache = HashMap<String, Typeface>()

    fun available(ctx: Context): List<Font> = ALL.filter { f ->
        f.file == null || runCatching { ctx.assets.open("fonts/" + f.file).close() }.isSuccess
    }

    fun get(ctx: Context, id: String): Typeface = synchronized(cache) {
        cache[id] ?: run {
            val f = ALL.firstOrNull { it.id == id }
            val tf = f?.file?.let { runCatching { Typeface.createFromAsset(ctx.assets, "fonts/$it") }.getOrNull() }
                ?: Typeface.DEFAULT
            cache[id] = tf
            tf
        }
    }

    /**
     * The font for a text with te'amim: [id] if it has them, else Noto Serif Hebrew. The others
     * have no te'amim, and an old Android shows an empty box in place of each one.
     */
    fun teamim(ctx: Context, id: String): Typeface = get(ctx, if (id in WITH_TEAMIM && available(ctx).any { it.id == id }) id else "noto")
    private val WITH_TEAMIM = setOf("noto", "ezra")

    /** The menus: the phone's font, or a Hebrew serif for the classic style. */
    fun ui(ctx: Context, kind: String): Typeface = if (kind == "serif") get(ctx, "frank") else Typeface.DEFAULT
}
