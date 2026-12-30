package com.example.dailylearn.feature.journey.domain

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FlameReminderPolicyTest {
    private fun eligible(enabled: Boolean = true, permission: Boolean = true, hour: Int = 20,
        minute: Int = 0, studied: Boolean = false, sent: Boolean = false) =
        FlameReminderPolicy.shouldNotify(enabled, permission, hour, minute, 20, 0, studied, sent)

    @Test fun firesAtOrAfterChosenLocalTimeOnly() {
        assertFalse(eligible(hour = 19, minute = 59))
        assertTrue(eligible())
        assertTrue(eligible(hour = 23, minute = 59))
        assertFalse(eligible(hour = 0, minute = 1))
    }

    @Test fun respectsSwitchPermissionStudyAndDailyDeduplication() {
        assertFalse(eligible(enabled = false))
        assertFalse(eligible(permission = false))
        assertFalse(eligible(studied = true))
        assertFalse(eligible(sent = true))
    }
}
