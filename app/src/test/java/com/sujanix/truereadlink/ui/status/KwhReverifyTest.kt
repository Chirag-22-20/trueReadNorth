package com.sujanix.truereadlink.ui.status

import android.app.Application
import com.sujanix.truereadlink.data.local.entity.Meter
import com.sujanix.truereadlink.data.model.StatusUiState
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Decided 27 Oct 2026: online, a kWh reading confirmed offline must be confirmed again (open kWh,
 * Confirm) before NEXT. The internet coming back used to enable NEXT with the offline reading.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class KwhReverifyTest {

    private fun kwh(offline: Boolean) = Meter(isKwhOrMD = "KWH", isOflineMode = offline, consumerNo = "c1")

    @Test
    fun onlineWithAKwhConfirmedOfflineNeedsReverify() {
        assertTrue(StatusRules.kwhNeedsReverify(listOf(kwh(offline = true)), isOffline = false))
    }

    @Test
    fun confirmingAgainOnlineClearsIt() {
        // Confirm saves a new kWh row; the latest one counts.
        assertFalse(StatusRules.kwhNeedsReverify(listOf(kwh(offline = true), kwh(offline = false)), isOffline = false))
    }

    @Test
    fun offlineNothingChanges() {
        assertFalse(StatusRules.kwhNeedsReverify(listOf(kwh(offline = true)), isOffline = true))
    }

    @Test
    fun aKwhConfirmedOnlineOrNoKwhNeedsNothing() {
        assertFalse(StatusRules.kwhNeedsReverify(listOf(kwh(offline = false)), isOffline = false))
        assertFalse(StatusRules.kwhNeedsReverify(emptyList(), isOffline = false))
        // Other rows (MD, door locked) don't count, only kWh.
        assertFalse(
            StatusRules.kwhNeedsReverify(
                listOf(Meter(isKwhOrMD = "MD", isOflineMode = true), Meter(isKwhOrMD = "E", isOflineMode = true)),
                isOffline = false
            )
        )
    }

    @Test
    fun nextWaitsForTheReverifyButDoorLockedDoesNot() {
        val ready = StatusUiState(isLocationFetched = true, isClick = true)
        assertTrue(StatusRules.nextEnabled(ready))
        assertFalse(StatusRules.nextEnabled(ready.copy(kwhNeedsReverify = true)))
        val doorLocked = StatusUiState(
            isLocationFetched = true, isSpecialStatus = true, status = "Door Locked",
            imageUri = android.net.Uri.parse("file:///x.jpg"), abnormalities = "Faulty", kwhNeedsReverify = true,
        )
        assertTrue(StatusRules.nextEnabled(doorLocked))
    }
}
