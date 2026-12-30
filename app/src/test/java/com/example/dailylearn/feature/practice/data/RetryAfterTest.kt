package com.example.dailylearn.feature.practice.data

import org.junit.Assert.assertEquals
import org.junit.Test

class RetryAfterTest {
    @Test fun handlesSecondsDatesAndMalformedHeaders() {
        assertEquals(12_000L, retryDelayMillis(" 12 ", 500))
        assertEquals(1_500L, retryDelayMillis("Thu, 01 Jan 1970 00:00:02 GMT", 500))
        assertEquals(0L, retryDelayMillis("Thu, 01 Jan 1970 00:00:02 GMT", 3000))
        for (value in listOf(null, "invalid", "-2")) assertEquals(0L, retryDelayMillis(value, 0))
    }
}
