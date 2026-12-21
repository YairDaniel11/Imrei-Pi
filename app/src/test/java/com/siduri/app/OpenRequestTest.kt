package com.siduri.app

import com.siduri.app.data.AppSettings
import com.siduri.app.prayer.OpenRequest
import com.siduri.app.prayer.Prayers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Requests from the "עוזר אישי" assistant: "פתח לי את תפילת ערבית", "עלינו לשבח", "שיר של יום". */
class OpenRequestTest {
    private val s = AppSettings()

    @Test fun parsesIds() {
        assertEquals(OpenRequest("svc:maariv", null), OpenRequest.parse("prayer=maariv"))
        assertEquals(OpenRequest("svc:mincha", "אשרי"), OpenRequest.parse("prayer=mincha&section=אשרי"))
        assertEquals(OpenRequest(null, "עלינו לשבח"), OpenRequest.parse("section=עלינו לשבח"))
        assertEquals(OpenRequest("svc:maariv", null), OpenRequest.parse("prayer=ערבית"))
        assertEquals(OpenRequest(null, "שיר של יום"), OpenRequest.parse("שיר של יום"))
        assertEquals(OpenRequest(null, "עלינו לשבח"), OpenRequest.parse(null, "פתח לי את עלינו לשבח"))
        assertNull(OpenRequest.parse("", ""))
    }

    private val shacharit = listOf("פתיחת אליהו", "פסוקי דזמרה", "אשרי", "קריאת שמע וברכותיה", "קריאת שמע", "עמידה", "חזרת הש\"ץ",
        "קדושה", "תחנון", "אשרי ובא לציון", "שיר של יום", "עלינו לשבח", "י\"ג עיקרים")
    private val maariv = listOf("קריאת שמע", "עמידה", "שיר למעלות", "עלינו לשבח")

    @Test fun matchesHeadings() {
        assertEquals(3, OpenRequest.matchLabel("עלינו לשבח", maariv))
        assertEquals(3, OpenRequest.matchLabel("עלינו", maariv))
        assertEquals(10, OpenRequest.matchLabel("שיר של יום", shacharit))
        assertEquals(-1, OpenRequest.matchLabel("שיר של יום", maariv))
        assertEquals(5, OpenRequest.matchLabel("שמונה עשרה", shacharit))
        assertEquals(5, OpenRequest.matchLabel("תפילת העמידה", shacharit))
        assertEquals(8, OpenRequest.matchLabel("נפילת אפיים", shacharit))
        assertEquals(2, OpenRequest.matchLabel("אשרי", shacharit))
        assertEquals(4, OpenRequest.matchLabel("קריאת שמע", shacharit))
        assertEquals(6, OpenRequest.matchLabel("חזרת השץ", shacharit))
        assertEquals(12, OpenRequest.matchLabel("יג עיקרים", shacharit))
        assertEquals(7, OpenRequest.matchLabel("הקדושה", shacharit))
        assertEquals(2, OpenRequest.matchLabel("שיר המעלות", maariv))
        assertEquals(-1, OpenRequest.matchLabel("הלל", shacharit))
        // with nikud in the heading
        assertEquals(0, OpenRequest.matchLabel("עלינו לשבח", listOf("עָלֵינוּ לְשַׁבֵּחַ")))
    }

    @Test fun findsWholePrayersByName() {
        assertEquals("svc:maariv", OpenRequest.prayerByName("ערבית", s)?.id)
        assertEquals("svc:maariv", OpenRequest.prayerByName("תפילת מעריב", s)?.id)
        assertEquals("extra:birkat_hamazon", OpenRequest.prayerByName("ברכת המזון", s)?.id)
        assertEquals("extra:tefilat_haderech", OpenRequest.prayerByName("תפילת הדרך", s)?.id)
        assertEquals("extra:meein_shalosh", OpenRequest.prayerByName("מעין שלוש", s)?.id)
        assertEquals("extra:kriat_shema_al_hamita", OpenRequest.prayerByName("קריאת שמע על המיטה", s)?.id)
        assertEquals("teh:daily", OpenRequest.prayerByName("תהילים יומי", s)?.id)
        assertEquals("svc:omer", OpenRequest.prayerByName("ספירת העומר", s)?.id)
        // headings are not whole prayers
        assertNull(OpenRequest.prayerByName("עלינו לשבח", s))
        assertNull(OpenRequest.prayerByName("שיר של יום", s))
        assertNull(OpenRequest.prayerByName("קריאת שמע", s))
    }

    @Test fun aleinuMenuItemIsAShortcut() {
        val p = Prayers.byId("go:עלינו לשבח")
        assertEquals("עלינו לשבח", p?.title)
        assertEquals(true, p?.isShortcut)
        val ids = Prayers.extras.map { it.id }
        assertEquals(ids.indexOf("extra:tefilat_haderech") - 1, ids.indexOf("go:עלינו לשבח"))
    }

    @Test fun currentPrayerIsSearchedFirst() {
        assertEquals(listOf("svc:maariv", "svc:shacharit", "svc:mincha"), OpenRequest.searchOrder("svc:maariv"))
        assertEquals("svc:mincha", OpenRequest.searchOrder("svc:mincha").first())
    }
}
