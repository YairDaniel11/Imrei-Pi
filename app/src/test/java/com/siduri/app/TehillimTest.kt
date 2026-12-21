package com.siduri.app

import com.siduri.app.data.AppSettings
import com.siduri.app.prayer.Tehillim
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import com.siduri.app.util.LocalDate

class TehillimTest {
    @Test fun divisionsCoverTheBook() {
        fun chapters(l: List<List<Tehillim.Seg>>) = l.flatten().map { it.ch }.distinct()
        assertEquals((1..150).toList(), chapters(Tehillim.MONTH))
        assertEquals((1..150).toList(), chapters(Tehillim.WEEK))
        assertEquals((1..150).toList(), chapters(Tehillim.BOOKS))
        assertEquals(30, Tehillim.MONTH.size)
    }

    @Test fun hebrewNumbers() {
        assertEquals("טו", Tehillim.hebNum(15)); assertEquals("טז", Tehillim.hebNum(16))
        assertEquals("קיט", Tehillim.hebNum(119)); assertEquals("קנ", Tehillim.hebNum(150)); assertEquals("ל", Tehillim.hebNum(30))
    }

    @Test fun monthAndWeek() {
        // 2026-12-17 is Thursday, 7 Tevet 5787
        val d = LocalDate.of(2026, 12, 17)
        val m = Tehillim.portion(AppSettings(tehillimMode = "month"), d, true)
        assertEquals(39, m.second.first().ch); assertTrue(m.first.contains("יום ז "))
        val w = Tehillim.portion(AppSettings(tehillimMode = "week"), d, true)
        assertEquals(90, w.second.first().ch)
    }

    @Test fun chaptersSkipShabbat() {
        val start = LocalDate.of(2026, 12, 17)  // Thursday
        val s = AppSettings(tehillimMode = "chapters", tehillimPerDay = 10, tehillimStart = start.toEpochDay())
        assertEquals(1, Tehillim.portion(s, start, true).second.first().ch)
        assertEquals(11, Tehillim.portion(s, start.plusDays(1), true).second.first().ch)  // Friday
        // Sunday follows Friday: Shabbat is not counted
        assertEquals(21, Tehillim.portion(s, start.plusDays(3), true).second.first().ch)
        // wraps after 150
        val w = Tehillim.portion(s.copy(tehillimPerDay = 100), start.plusDays(1), true).second.map { it.ch }
        assertEquals(101, w.first()); assertEquals(50, w.last())
    }

    @Test fun shabbatCountedWhenChosen() {
        val start = LocalDate.of(2026, 12, 17)  // Thursday
        val s = AppSettings(tehillimMode = "chapters", tehillimPerDay = 10, tehillimStart = start.toEpochDay(),
            tehillimDays = (1..7).toSet())
        // Thu, Fri, Shabbat counted: Sunday starts at chapter 31
        assertEquals(31, Tehillim.portion(s, start.plusDays(3), true).second.first().ch)
    }
}
