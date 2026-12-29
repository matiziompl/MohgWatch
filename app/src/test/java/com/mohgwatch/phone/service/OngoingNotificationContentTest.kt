package com.mohgwatch.phone.service

import com.mohgwatch.core.model.DataSource
import com.mohgwatch.core.model.GlucoseReading
import com.mohgwatch.core.model.GlucoseUnit
import com.mohgwatch.core.model.TrendArrow
import com.mohgwatch.core.model.UserSettings
import com.mohgwatch.core.model.WristStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class OngoingNotificationContentTest {
    private val now = 1_800_000_000_000L
    private val pl = UserSettings(language = "pl")
    private fun reading(value: Float, minutesAgo: Long, trend: TrendArrow = TrendArrow.STABLE) =
        GlucoseReading(value, trend, now - minutesAgo * 60_000, false, false)

    private fun build(settings: UserSettings = pl, latest: GlucoseReading? = reading(154f, 2), previous: GlucoseReading? = reading(157f, 7),
                      wrist: WristStatus = WristStatus.ON_WRIST, error: String? = null) =
        OngoingNotificationContent.build(settings, latest, previous, wrist, error, now)

    @Test fun `title is the current reading with its trend arrow`() {
        val content = build()
        assertEquals("154 →", content.title)
        assertEquals("Δ : −3 · Na ręku", content.text)
        assertEquals("2 min temu · LibreLinkUp", content.subText)
    }

    @Test fun `test data is marked and never looks like a real reading`() {
        val content = OngoingNotificationContent.test(pl, reading(55f, 0, TrendArrow.FALLING))
        assertEquals("TEST 55 ↘", content.title)
        assertEquals("Dane testowe, to nie jest prawdziwy pomiar", content.text)
        assertNull(content.subText)
    }

    @Test fun `title uses the user unit`() {
        val content = build(settings = pl.copy(unit = GlucoseUnit.MMOL_L), latest = reading(162f, 1, TrendArrow.RISING), previous = reading(153f, 6))
        assertEquals("%.1f ↗".format(162f / 18.0182f), content.title)
        assertEquals("Δ : +0,5 · Na ręku", content.text)
    }

    @Test fun `stale data shows the last value with its age and no trend`() {
        val content = build(latest = reading(154f, 23), previous = reading(150f, 28))
        assertEquals("154 · 23 min temu", content.title)
        assertEquals("LibreLinkUp", content.subText)
    }

    @Test fun `no reading at all reads as missing data`() {
        val content = build(latest = null, previous = null)
        assertEquals("Brak danych", content.title)
        assertEquals("Na ręku", content.text)
    }

    @Test fun `errors replace the body under the title`() {
        val content = build(latest = reading(154f, 23), error = "Brak połączenia z internetem.")
        assertEquals("154 · 23 min temu", content.title)
        assertEquals("Brak połączenia z internetem.", content.text)
    }

    @Test fun `switches hide delta, wrist status and source`() {
        val content = build(settings = pl.copy(notificationShowDelta = false, showWristStatusInNotification = false,
            showSourceInNotification = false))
        assertNull(content.text)
        assertEquals("2 min temu", content.subText)
    }

    @Test fun `delta needs a previous reading at most fifteen minutes older`() {
        assertEquals("Zdjęty", build(previous = reading(150f, 18), wrist = WristStatus.OFF_WRIST).text)
        assertEquals("Δ : 0", build(previous = reading(154f, 5), settings = pl.copy(showWristStatusInNotification = false)).text)
        assertEquals("Δ : +12", build(latest = reading(166f, 1), previous = reading(154f, 6),
            settings = pl.copy(showWristStatusInNotification = false)).text)
    }

    @Test fun `xDrip source and english texts`() {
        val content = build(settings = UserSettings(language = "en", dataSource = DataSource.XDRIP), latest = null, previous = null,
            wrist = WristStatus.UNKNOWN)
        assertEquals("No data", content.title)
        assertEquals("No watch data", content.text)
        assertEquals("xDrip+", content.subText)
    }
}
