package com.sujanix.truereadlink.ui.status

import android.app.Application
import com.sujanix.truereadlink.data.local.entity.Meter
import com.sujanix.truereadlink.ui.viewmodel.StatusViewModel
import com.sujanix.truereadlink.session.ConsumerSession
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Offline status lock (decided 27 Oct 2026): offline, captured readings lock the visit to OK and a
 * door locked / meter defective photo locks it to that status; never online; no undo; the lock
 * stays if the internet comes back.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class StatusLockTest {

    private fun m(type: String) = Meter(isKwhOrMD = type, consumerNo = "c1")

    @Test
    fun capturedReadingsAreTheReadingTypesOnly() {
        assertFalse(StatusRules.hasCapturedReading(emptyList()))
        assertFalse(StatusRules.hasCapturedReading(listOf(m("E"))))
        listOf("KWH", "MD", "PF", "KVAH", "EKWH", "EKVAH").forEach {
            assertTrue(it, StatusRules.hasCapturedReading(listOf(m(it))))
        }
    }

    @Test
    fun offlineOkWithReadingsLocksToOk() {
        assertEquals("Ok", StatusRules.statusLock(true, "Ok", hasCapturedReading = true, specialPhotoTaken = false))
        assertNull(StatusRules.statusLock(true, "Ok", hasCapturedReading = false, specialPhotoTaken = false))
    }

    @Test
    fun offlineSpecialStatusLocksOnceThePhotoIsTaken() {
        assertNull(StatusRules.statusLock(true, "Door Locked", hasCapturedReading = false, specialPhotoTaken = false))
        assertEquals("Door Locked", StatusRules.statusLock(true, "Door Locked", false, specialPhotoTaken = true))
        assertEquals("Meter Defective", StatusRules.statusLock(true, "Meter Defective", false, specialPhotoTaken = true))
        // The photo decides for a special status, even if readings were captured before.
        assertEquals("Door Locked", StatusRules.statusLock(true, "Door Locked", hasCapturedReading = true, specialPhotoTaken = true))
    }

    @Test
    fun neverLockedOnline() {
        assertNull(StatusRules.statusLock(false, "Ok", hasCapturedReading = true, specialPhotoTaken = false))
        assertNull(StatusRules.statusLock(false, "Door Locked", false, specialPhotoTaken = true))
        assertNull(StatusRules.statusLock(false, "Meter Defective", false, specialPhotoTaken = true))
    }

    @Test
    fun messagesNameWhatWasCaptured() {
        assertEquals("Readings already captured for OK. Status can't be changed.", StatusRules.lockMessage("Ok"))
        assertEquals("Door locked photo already taken. Status can't be changed.", StatusRules.lockMessage("Door Locked"))
        assertEquals("Meter defective photo already taken. Status can't be changed.", StatusRules.lockMessage("Meter Defective"))
    }

    @Test
    fun theLockIsSetOnceAndStaysWhenTheInternetComesBack() {
        val vm = StatusViewModel(ConsumerSession(ApplicationProvider.getApplicationContext())) { null }
        vm.setOfflineMode(true)
        vm.lockStatus("Door Locked")
        vm.lockStatus("Ok") // a later lock does not replace it (no undo)
        assertEquals("Door Locked", vm.uiState.value.lockedStatus)

        vm.setOfflineMode(false) // internet back: NEXT instead of SAVE FOR LATER, lock kept
        assertFalse(vm.uiState.value.showSaveForLater)
        assertEquals("Door Locked", vm.uiState.value.lockedStatus)
    }
}
