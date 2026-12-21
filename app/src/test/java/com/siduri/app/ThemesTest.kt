package com.siduri.app

import com.siduri.app.data.LegacyDataStore
import com.siduri.app.ui.Themes
import com.siduri.app.ui.Ui
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemesTest {
    @Test fun everyThemeIsReadable() {
        for (t in Themes.ALL) {
            assertTrue("${t.id} text", Ui.contrast(t.readerText, t.readerBg) >= 7.0)
            assertTrue("${t.id} instructions", Ui.contrast(t.readerInstr, t.readerBg) >= 3.0)
            assertTrue("${t.id} menu text", Ui.contrast(t.text, t.surface) >= 7.0)
            assertTrue("${t.id} menu sub", Ui.contrast(t.sub, t.surface) >= 3.0)
        }
        assertEquals(Themes.CHOICES.size, Themes.CHOICES.map { it.first }.toSet().size)
    }

    @Test fun automaticThemes() {
        assertEquals("black", Themes.resolve(Themes.SUN, night = true, systemDark = false).id)
        assertEquals("light", Themes.resolve(Themes.SUN, night = false, systemDark = true).id)
        assertEquals("black", Themes.resolve(Themes.SYSTEM, night = false, systemDark = true).id)
        assertEquals("sepia", Themes.resolve("sepia", night = true, systemDark = true).id)
        assertEquals("light", Themes.resolve("no-such", night = true, systemDark = true).id)
        // the reader's toolbar button goes round all of them
        var t = Themes.LIGHT
        repeat(Themes.ALL.size) { t = Themes.next(t) }
        assertEquals(Themes.LIGHT, t)
    }
}

/** Settings of version 0.5.x (a DataStore protobuf file) are read into the new store. */
class LegacyDataStoreTest {
    private fun varint(v: Long): ByteArray {
        val out = java.io.ByteArrayOutputStream(); var x = v
        while (true) { if (x and 0x7FL.inv() == 0L) { out.write(x.toInt()); break }; out.write(((x and 0x7F) or 0x80).toInt()); x = x ushr 7 }
        return out.toByteArray()
    }
    private fun field(n: Int, wire: Int, payload: ByteArray) = varint(((n shl 3) or wire).toLong()) + payload
    private fun lenDelim(n: Int, b: ByteArray) = field(n, 2, varint(b.size.toLong()) + b)
    private fun entry(key: String, value: ByteArray) = lenDelim(1, lenDelim(1, key.toByteArray()) + lenDelim(2, value))

    @Test fun decodesPreferences() {
        val dbl = java.nio.ByteBuffer.allocate(8).order(java.nio.ByteOrder.LITTLE_ENDIAN).putDouble(31.5).array()
        val flt = java.nio.ByteBuffer.allocate(4).order(java.nio.ByteOrder.LITTLE_ENDIAN).putFloat(1.7f).array()
        val file = entry("nusach", lenDelim(5, "sfard".toByteArray())) +
            entry("fontSize", field(3, 0, varint(28))) +
            entry("nikud", field(1, 0, varint(0))) +
            entry("tehillimStart", field(4, 0, varint(20440))) +
            entry("gpsLat", field(7, 1, dbl)) +
            entry("lineHeight", field(2, 5, flt))
        val m = LegacyDataStore.decode(file)
        assertEquals("sfard", m["nusach"])
        assertEquals(28, m["fontSize"])
        assertEquals(false, m["nikud"])
        assertEquals(20440L, m["tehillimStart"])
        assertEquals(31.5, m["gpsLat"])
        assertEquals(1.7f, m["lineHeight"])
    }
}
