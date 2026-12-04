package com.sujanix.truereadlink.ui.status

import android.app.Application
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import com.sujanix.truereadlink.session.ConsumerSession
import com.sujanix.truereadlink.ui.viewmodel.StatusViewModel
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** The Status screen's previous status: what the lookup says, Passed when it says nothing or fails. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class StatusPreviousStatusTest {

    private val session = ConsumerSession(ApplicationProvider.getApplicationContext())

    private fun load(consumer: String, lookup: suspend (String) -> String?): StatusViewModel {
        val vm = StatusViewModel(session) { lookup(it) }
        vm.loadPreviousStatus(consumer)
        shadowOf(Looper.getMainLooper()).idle()
        return vm
    }

    @Test
    fun passedFromLookupIsShownAndShared() {
        val vm = load("12523") { "Passed" }
        assertEquals("Passed", vm.uiState.value.previousStatus)
        assertEquals("Passed", session.previousStatus("12523")) // open reading screens get it too
    }

    @Test
    fun failedFromLookupIsFailed() {
        assertEquals("Failed", load("12524") { "Failed" }.uiState.value.previousStatus)
    }

    @Test
    fun noStatusFromTheApiIsPassed() {
        assertEquals("Passed", load("12525") { null }.uiState.value.previousStatus)
    }

    @Test
    fun lookupErrorIsPassedNotACrash() {
        val vm = load("12526") { throw IllegalStateException("no network") }
        assertEquals("Passed", vm.uiState.value.previousStatus)
    }
}
