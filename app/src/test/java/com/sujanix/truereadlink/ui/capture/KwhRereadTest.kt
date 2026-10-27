package com.sujanix.truereadlink.ui.capture

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Decided 27 Oct 2026: a kWh confirmed offline is verified again once online, by sending its
 * saved photo to the Engine again when the kWh screen opens.
 */
class KwhRereadTest {

    @Test
    fun kwhConfirmedOfflineOpenedOnlineIsReadAgain() {
        assertTrue(ReadingCaptureViewModel.needsReread("KWH", savedOffline = true, isOfflineNow = false))
    }

    @Test
    fun stillOfflineNothingChanges() {
        assertFalse(ReadingCaptureViewModel.needsReread("KWH", savedOffline = true, isOfflineNow = true))
    }

    @Test
    fun kwhConfirmedOnlineIsNotReadAgain() {
        assertFalse(ReadingCaptureViewModel.needsReread("KWH", savedOffline = false, isOfflineNow = false))
    }

    @Test
    fun onlyKwh() {
        listOf("KVAH", "MD", "PF").forEach {
            assertFalse(it, ReadingCaptureViewModel.needsReread(it, savedOffline = true, isOfflineNow = false))
        }
    }
}
