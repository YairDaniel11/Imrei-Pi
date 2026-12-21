package com.siduri.app

import com.siduri.app.util.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The app's own LocalDate (Android 4.4 has no java.time) against java.time on the JVM. */
class DatesTest {
    @Test fun matchesJavaTime() {
        var j = java.time.LocalDate.of(1890, 1, 1)
        val end = java.time.LocalDate.of(2110, 12, 31)
        while (!j.isAfter(end)) {
            val d = LocalDate.ofEpochDay(j.toEpochDay())
            assertEquals(j.toString(), d.toString())
            assertEquals(j.toEpochDay(), LocalDate.of(j.year, j.monthValue, j.dayOfMonth).toEpochDay())
            assertEquals(j.dayOfWeek.value, d.dayOfWeek.value)
            j = j.plusDays(13)
        }
    }

    @Test fun arithmetic() {
        val d = LocalDate.of(2024, 2, 28)
        assertEquals(LocalDate.of(2024, 2, 29), d.plusDays(1))
        assertEquals(LocalDate.of(2024, 3, 1), d.plusDays(2))
        assertEquals(LocalDate.of(2023, 12, 31), LocalDate.of(2024, 1, 1).minusDays(1))
        assertTrue(d.isBefore(d.plusDays(1)))
        assertEquals(LocalDate.parse("2026-12-21"), LocalDate.of(2026, 12, 21))
        val tz = java.util.TimeZone.getTimeZone("Asia/Jerusalem")
        val start = LocalDate.of(2026, 12, 21).startMillis(tz)
        assertEquals(LocalDate.of(2026, 12, 21), LocalDate.at(start, tz))
        assertEquals(LocalDate.of(2026, 12, 20), LocalDate.at(start - 1, tz))
    }
}
