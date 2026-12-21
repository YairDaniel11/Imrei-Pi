package com.siduri.app

import com.siduri.app.prayer.isPurimFor
import com.siduri.app.data.alertFor
import com.siduri.app.data.toggleAlertFor
import com.siduri.app.zmanim.ZmanimCalc
import org.junit.Assert.assertEquals
import org.junit.Test
import com.siduri.app.util.LocalDate

class PurimTest {
    @Test fun purimByCustom() {
        // 5787 is a leap year: 14 Adar II = 2027-03-23, 15 Adar II = 2027-03-24
        val d14 = ZmanimCalc.jewishCalendar(LocalDate.of(2027, 3, 23), true)
        val d15 = ZmanimCalc.jewishCalendar(LocalDate.of(2027, 3, 24), true)
        val adarI = ZmanimCalc.jewishCalendar(LocalDate.of(2027, 2, 21), true)  // 14 Adar I (Purim Katan)
        assertEquals(listOf(true, false, true), listOf("fourteenth", "fifteenth", "both").map { isPurimFor(d14, it) })
        assertEquals(listOf(false, true, true), listOf("fourteenth", "fifteenth", "both").map { isPurimFor(d15, it) })
        assertEquals(false, isPurimFor(adarI, "both"))
    }
}

class AlertForTest {
    @org.junit.Test fun perPrayer() {
        val ids = listOf("svc:shacharit", "svc:mincha", "svc:maariv")
        var s = com.siduri.app.data.AppSettings(alert = true)
        org.junit.Assert.assertTrue(s.alertFor("svc:mincha"))
        s = s.toggleAlertFor("svc:mincha", ids)  // off for mincha only
        org.junit.Assert.assertEquals(listOf(true, false, true), ids.map { s.alertFor(it) })
        s = com.siduri.app.data.AppSettings(alert = false).toggleAlertFor("svc:maariv", ids)  // on for maariv only
        org.junit.Assert.assertEquals(listOf(false, false, true), ids.map { s.alertFor(it) })
    }
}
