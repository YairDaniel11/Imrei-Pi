package com.siduri.app.engine

/**
 * One element of a prayer as shown: a section header, an instruction, a special insert,
 * prayer text, or the note on what is said only with a minyan.
 * [lines]: the text's lines, trimmed, empty ones left out; may hold <b>…</b>.
 */
class Item(@JvmField val type: Char, @JvmField val lines: List<String>) {
    val text: String get() = lines.joinToString("\n")

    companion object {
        const val HEADER = 'H'
        const val INSTRUCTION = 'I'
        const val SPECIAL = 'S'
        const val PRAYER = 'P'
        const val NOTE = 'N'
    }
}

/** A prayer ready to show: its items, and for each section header, its index in [items]. */
class Rendered(val items: List<Item>, val nav: List<Int>) {
    val sections: List<String> get() = nav.map { items[it].lines.firstOrNull() ?: "" }
}

/** What JavaScript's \s matches (Android 4.4's regex has no (?U), and Java's \s is ASCII only). */
internal const val WS = "[\\s\\u00A0\\u1680\\u2000-\\u200A\\u2028\\u2029\\u202F\\u205F\\u3000\\uFEFF]"

internal object Text {
    /** A text's lines, trimmed, without the empty ones (renderTextBlock in the plugin). */
    fun lines(text: String): List<String> {
        if (text.indexOf('\n') < 0) { val t = text.trim(); return if (t.isEmpty()) emptyList() else listOf(t) }
        return text.split('\n').map { it.trim() }.filter { it.isNotEmpty() }
    }

    private val TAG = Regex("<[^>]*>")
    private val MARKS = Regex("\\p{Mn}")
    private val PUNCT = Regex("[׳״'\"״,:.־׀׃׳״()\\[\\]]")
    private val SPACES = Regex(WS + "+")

    /** HTML tags, nikud, te'amim and Hebrew punctuation taken out: a key to compare texts by. */
    fun plain(s: String): String =
        s.replace(TAG, " ").replace(MARKS, "").replace(PUNCT, "").replace(SPACES, " ").trim()
}
