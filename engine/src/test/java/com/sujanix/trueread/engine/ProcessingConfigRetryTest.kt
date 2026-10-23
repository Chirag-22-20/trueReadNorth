package com.sujanix.trueread.engine

import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.concurrent.TimeUnit

class ProcessingConfigRetryTest {
    private fun min(n: Long) = TimeUnit.MINUTES.toMillis(n)

    @Test
    fun retryDelaysGrowThenStayAtFifteenMinutes() {
        assertEquals(min(1), ProcessingConfigRepository.retryDelayMs(1))
        assertEquals(min(2), ProcessingConfigRepository.retryDelayMs(2))
        assertEquals(min(5), ProcessingConfigRepository.retryDelayMs(3))
        assertEquals(min(15), ProcessingConfigRepository.retryDelayMs(4))
        assertEquals(min(15), ProcessingConfigRepository.retryDelayMs(50))
    }

    @Test
    fun valueIsStaleAfterFifteenMinutes() {
        assertEquals(min(15), ProcessingConfigRepository.STALE_AFTER_MS)
    }

    @Test
    fun unknownModeIsRejected() {
        assertEquals(null, ProcessingMode.fromOrNull("API "))
        assertEquals(ProcessingMode.API, ProcessingMode.fromOrNull("api"))
        assertEquals(ProcessingMode.LOCAL, ProcessingMode.fromOrNull("local"))
    }
}
