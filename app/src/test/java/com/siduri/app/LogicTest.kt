package com.siduri.app

import com.siduri.app.data.AppSettings
import com.siduri.app.data.AutoRule
import com.siduri.app.prayer.DayModel
import com.siduri.app.prayer.Prayers
import com.siduri.app.prayer.isSlichotDay
import com.siduri.app.prayer.orderedPrayers
import com.siduri.app.zmanim.Place
import com.siduri.app.zmanim.ZmanKey
import com.siduri.app.zmanim.ZmanimCalc
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import com.siduri.app.util.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.Date

class LogicTest {
    private val jlm = AppSettings(cityId = "jerusalem")
    private fun at(y: Int, m: Int, d: Int, h: Int, min: Int): Date =
        Date.from(ZonedDateTime.of(y, m, d, h, min, 0, 0, ZoneId.of("Asia/Jerusalem")).toInstant())

    @Test fun zmanimAreOrderedAndPlausible() {
        val z = ZmanimCalc.zmanim(LocalDate.of(2026, 12, 16), Place.from(jlm))
        val m = z.associate { it.key to it.time }
        listOf(ZmanKey.ALOS, ZmanKey.SUNRISE, ZmanKey.SOF_SHMA_GRA, ZmanKey.CHATZOS, ZmanKey.SUNSET, ZmanKey.TZEIT)
            .zipWithNext().forEach { (a, b) -> assertTrue("$a < $b", m[a]!!.before(m[b]!!)) }
        val sunrise = m[ZmanKey.SUNRISE]!!.toInstant().atZone(ZoneId.of("Asia/Jerusalem"))
        assertTrue("sunrise around 6:30, was $sunrise", sunrise.hour == 6)
    }

    @Test fun currentPrayerFollowsTheDay() {
        assertEquals("svc:shacharit", DayModel.compute(jlm, at(2026, 12, 16, 7, 30)).current)
        assertEquals("svc:mincha", DayModel.compute(jlm, at(2026, 12, 16, 13, 30)).current)
        assertEquals("svc:maariv", DayModel.compute(jlm, at(2026, 12, 16, 19, 0)).current)
        assertEquals("svc:maariv", DayModel.compute(jlm, at(2026, 12, 17, 2, 0)).current)
        // after sunset the halachic day advances; ערבית belongs to tomorrow's date
        val eve = DayModel.compute(jlm, at(2026, 12, 16, 19, 0))
        assertEquals(LocalDate.of(2026, 12, 17), eve.nightDate)
        assertEquals(LocalDate.of(2026, 12, 16), eve.dateFor(Prayers.byId("svc:mincha")!!))
        val late = DayModel.compute(jlm, at(2026, 12, 17, 2, 0))
        assertEquals(LocalDate.of(2026, 12, 17), late.nightDate)
    }

    @Test fun listStartsWithCurrent() {
        val day = DayModel.compute(jlm, at(2026, 12, 16, 13, 30))
        val l = orderedPrayers(jlm, day)
        assertEquals(listOf("svc:mincha", "svc:maariv", "svc:shacharit"), l.take(3).map { it.id })
        // Chanukah 5787 starts on the evening of Dec 4, 2026: not today
        assertFalse(l.take(4).any { it.id == "extra:hadlakat_ner_chanukah" })
    }

    @Test fun noPrayersOnShabbatAndFridayNightMaarivHidden() {
        // Friday Dec 18, 2026 afternoon: mincha yes, maariv (ליל שבת) no
        val fri = DayModel.compute(jlm, at(2026, 12, 18, 13, 0))
        val ids = orderedPrayers(jlm, fri).map { it.id }
        assertTrue("svc:mincha" in ids)
        assertFalse("svc:maariv" in ids)
        // Shabbat morning: nothing
        assertTrue(orderedPrayers(jlm, DayModel.compute(jlm, at(2026, 12, 19, 9, 0))).isEmpty())
        // Motzaei Shabbat: maariv is back
        val motzash = DayModel.compute(jlm, at(2026, 12, 19, 18, 0))
        assertEquals("svc:maariv", orderedPrayers(jlm, motzash).first().id)
    }

    @Test fun cholHamoedIsAllowed() {
        // Chol HaMoed Pesach 5787: April 25, 2027 (Sunday)
        val d = DayModel.compute(jlm, at(2027, 4, 25, 8, 0))
        assertEquals("svc:shacharit", orderedPrayers(jlm, d).first().id)
        // First day of Pesach (April 22, 2027): nothing
        assertTrue(orderedPrayers(jlm, DayModel.compute(jlm, at(2027, 4, 22, 9, 0))).isEmpty())
    }

    @Test fun omerShownAtNightInSeason() {
        val d = DayModel.compute(jlm, at(2027, 5, 3, 20, 0))
        val ids = orderedPrayers(jlm, d).map { it.id }
        assertEquals(listOf("svc:maariv", "svc:omer"), ids.take(2))
    }

    @Test fun slichotAshkenaz() {
        // RH 5788 = Sat Oct 2, 2027 → slichot from Sunday Sep 26 (Motzaei Shabbat Sep 25)
        assertFalse(isSlichotDay(LocalDate.of(2027, 9, 25), true))
        assertTrue(isSlichotDay(LocalDate.of(2027, 9, 26), true))
        assertFalse(isSlichotDay(LocalDate.of(2027, 10, 2), true))
        assertTrue(isSlichotDay(LocalDate.of(2027, 10, 5), true))
        assertFalse(isSlichotDay(LocalDate.of(2027, 10, 11), true)) // Yom Kippur
    }

    @Test fun autoRuleWindows() {
        val r = AutoRule("a", "svc:shacharit", setOf(1, 2, 3, 4, 5), 6 * 60, 9 * 60)
        assertTrue(r.matches(1, 7 * 60))
        assertFalse(r.matches(7, 7 * 60))
        assertFalse(r.matches(1, 9 * 60))
        val night = AutoRule("b", "svc:maariv", setOf(1), 22 * 60, 2 * 60)
        assertTrue(night.matches(1, 23 * 60))
        assertTrue(night.matches(2, 60))      // Monday 01:00 belongs to Sunday night
        assertFalse(night.matches(1, 60))
        // JSON round trip
        assertEquals(r, AutoRule.fromJson(r.toJson()))
    }
}

class MenuOrderTest {
    private fun at(h: Int): java.util.Date =
        java.util.Date.from(java.time.ZonedDateTime.of(2026, 12, 16, h, 0, 0, 0, java.time.ZoneId.of("Asia/Jerusalem")).toInstant())

    @org.junit.Test fun customOrderHiddenAndCurrentFirst() {
        val s = com.siduri.app.data.AppSettings(
            homeOrder = listOf("extra:birkat_hamazon", "svc:maariv", "svc:shacharit"),
            homeHidden = setOf("svc:mincha"),
            customPrayers = listOf(com.siduri.app.data.CustomPrayer("c1", "תפילה שלי", "# א\nטקסט")),
        )
        val day = com.siduri.app.prayer.DayModel.compute(s, at(8))
        val ids = com.siduri.app.prayer.orderedPrayers(s, day).map { it.id }
        // current (shacharit) first, then the custom order, mincha hidden, custom prayer present
        org.junit.Assert.assertEquals(listOf("svc:shacharit", "extra:birkat_hamazon", "svc:maariv"), ids.take(3))
        org.junit.Assert.assertFalse("svc:mincha" in ids)
        org.junit.Assert.assertTrue("custom:c1" in ids)
        // without "current first" the saved order wins
        val ids2 = com.siduri.app.prayer.orderedPrayers(s.copy(currentFirst = false), day).map { it.id }
        org.junit.Assert.assertEquals("extra:birkat_hamazon", ids2.first())
    }
}
