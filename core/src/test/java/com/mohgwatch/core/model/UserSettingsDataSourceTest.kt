package com.mohgwatch.core.model

import org.junit.Assert.assertEquals
import org.junit.Test

class UserSettingsDataSourceTest {
    @Test fun `xDrip uses its own freshness limit and fixed check cadence without touching LibreLinkUp values`() {
        val libre = UserSettings(pollIntervalMinutes = 3, staleDataMinutes = 10)
        assertEquals(10, libre.activeStaleDataMinutes)
        assertEquals(3, libre.activePollIntervalMinutes)
        val xdrip = libre.copy(dataSource = DataSource.XDRIP)
        assertEquals(15, xdrip.activeStaleDataMinutes)
        assertEquals(15 * 60_000L, xdrip.staleAfterMillis)
        assertEquals(UserSettings.XDRIP_CHECK_MINUTES, xdrip.activePollIntervalMinutes)
        assertEquals(3, xdrip.pollIntervalMinutes)
        assertEquals(10, xdrip.staleDataMinutes)
    }
}
