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

internal object Text {
    /** A text's lines, trimmed, without the empty ones (renderTextBlock in the plugin). */
    fun lines(text: String): List<String> {
        if (text.indexOf('\n') < 0) { val t = text.trim(); return if (t.isEmpty()) emptyList() else listOf(t) }
        return text.split('\n').map { it.trim() }.filter { it.isNotEmpty() }
    }

    private val TAG = Regex("<[^>]*>")
    private val MARKS = Regex("\\p{Mn}")
    private val PUNCT = Regex("[׳״'\"״,:.־׀׃׳״()\\[\\]]")
    private val SPACES = Regex("(?U)\\s+")

    /** HTML tags, nikud, te'amim and Hebrew punctuation taken out: a key to compare texts by. */
    fun plain(s: String): String =
        s.replace(TAG, " ").replace(MARKS, "").replace(PUNCT, "").replace(SPACES, " ").trim()
}
