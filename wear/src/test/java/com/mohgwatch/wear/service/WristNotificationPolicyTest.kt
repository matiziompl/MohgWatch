package com.mohgwatch.wear.service

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WristNotificationPolicyTest {
    @Test fun unchangedOrFirstKnownStateIsSilent() {
        for (worn in listOf(true, false)) {
            assertFalse(WristNotificationPolicy.shouldNotify(previous = worn, worn = worn, mode = "both"))
            assertFalse(WristNotificationPolicy.shouldNotify(previous = null, worn = worn, mode = "both"))
        }
        assertFalse(WristNotificationPolicy.shouldNotify(previous = false, worn = false, mode = "off_only"))
    }

    @Test fun realChangeFollowsTheChosenMode() {
        assertTrue(WristNotificationPolicy.shouldNotify(previous = false, worn = true, mode = "both"))
        assertTrue(WristNotificationPolicy.shouldNotify(previous = true, worn = false, mode = "both"))
        assertTrue(WristNotificationPolicy.shouldNotify(previous = true, worn = false, mode = "off_only"))
        assertFalse(WristNotificationPolicy.shouldNotify(previous = false, worn = true, mode = "off_only"))
        assertFalse(WristNotificationPolicy.shouldNotify(previous = true, worn = false, mode = "none"))
    }
}
