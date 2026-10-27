package com.sujanix.truereadlink.ui.screens

import android.app.Application
import android.net.Uri
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.sujanix.truereadlink.data.model.StatusUiState
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Status screen sections on a real Compose host (Robolectric): what the reader sees and can press.
 * Locks NEXT / SAVE FOR LATER, the reading cards and the offline door-locked / defective review.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class StatusScreenUiTest {

    @get:Rule
    val compose = createComposeRule()

    /** The sections sit in a Column on the real screen; without it they would overlap. */
    private fun show(content: @Composable ColumnScope.() -> Unit) = compose.setContent { Column(content = content) }

    private val photo = Uri.parse("file:///data/user/0/com.sujanix.truereadlink/files/trueread_images/door.jpg")
    private val allCaptured = StatusUiState(hasKwh = true, hasMd = true, hasPf = true, hasKvah = true, hasEkwh = true, hasEkvah = true)

    // ---------------------------------------------------------------- NEXT / SAVE FOR LATER

    @Test
    fun nextStaysLockedUntilEveryRequiredReadingIsCaptured() {
        val state = mutableStateOf(StatusUiState(isLocationFetched = true, isClick = false))
        var next = 0
        show { StatusActions(uiState = state.value, onSaveForLater = {}, onNext = { next++ }) }

        compose.onNodeWithText("NEXT").assertIsNotEnabled()
        state.value = state.value.copy(isClick = true)
        compose.onNodeWithText("NEXT").assertIsEnabled().performClick()
        assertEquals(1, next)
    }

    @Test
    fun nextNeedsLocation() {
        show { StatusActions(uiState = StatusUiState(isClick = true, isLocationFetched = false), onSaveForLater = {}, onNext = {}) }
        compose.onNodeWithText("NEXT").assertIsNotEnabled()
    }

    @Test
    fun offlineShowsSaveForLaterInsteadOfNextAndItDoesNotNeedLocation() {
        var saved = 0
        show {
            StatusActions(
                uiState = allCaptured.copy(isOfflineMode = true, showSaveForLater = true, isLocationFetched = false),
                onSaveForLater = { saved++ }, onNext = {},
            )
        }
        compose.onNodeWithText("NEXT").assertDoesNotExist()
        compose.onNodeWithText("SAVE FOR LATER").assertIsEnabled().performClick()
        assertEquals(1, saved)
    }

    @Test
    fun saveForLaterWaitsForAllReadings() {
        show {
            StatusActions(
                uiState = allCaptured.copy(hasPf = false, isOfflineMode = true, showSaveForLater = true),
                onSaveForLater = {}, onNext = {},
            )
        }
        compose.onNodeWithText("SAVE FOR LATER").assertIsNotEnabled()
    }

    @Test
    fun onlineHasNoSaveForLater() {
        show { StatusActions(uiState = allCaptured.copy(isLocationFetched = true, isClick = true), onSaveForLater = {}, onNext = {}) }
        compose.onNodeWithText("SAVE FOR LATER").assertDoesNotExist()
        compose.onNodeWithText("NEXT").assertIsDisplayed()
    }

    @Test
    fun specialStatusNextNeedsPhotoAndReason() {
        val state = mutableStateOf(StatusUiState(status = "Door Locked", isSpecialStatus = true, isLocationFetched = true))
        show { StatusActions(uiState = state.value, onSaveForLater = {}, onNext = {}) }

        compose.onNodeWithText("NEXT").assertIsNotEnabled()
        state.value = state.value.copy(imageUri = photo)
        compose.onNodeWithText("NEXT").assertIsNotEnabled()
        state.value = state.value.copy(abnormalities = "Refused Reading")
        compose.onNodeWithText("NEXT").assertIsEnabled()
    }

    // ---------------------------------------------------------------- reading cards

    @Test
    fun onlyTheRequiredReadingCardsAreShown() {
        show {
            StatusReadingCards(
                uiState = StatusUiState(showMd = true, showKvah = true, isClickable = true),
                onKwhClick = {}, onMdClick = {}, onPfClick = {}, onKvahClick = {}, onEkwhClick = {}, onEkvahClick = {},
            )
        }
        compose.onNodeWithText("kWh").assertIsDisplayed()
        compose.onNodeWithText("Maximum demand").assertIsDisplayed()
        compose.onNodeWithText("kVAh").assertIsDisplayed()
        compose.onNodeWithText("Power factor").assertDoesNotExist()
        compose.onNodeWithText("E-kWh").assertDoesNotExist()
        compose.onNodeWithText("E-kVAh").assertDoesNotExist()
    }

    @Test
    fun tappingACardOpensThatReading() {
        val opened = mutableListOf<String>()
        show {
            StatusReadingCards(
                uiState = StatusUiState(showMd = true, showPf = true, isClickable = true),
                onKwhClick = { opened += "kwh" }, onMdClick = { opened += "md" }, onPfClick = { opened += "pf" },
                onKvahClick = {}, onEkwhClick = {}, onEkvahClick = {},
            )
        }
        compose.onNodeWithContentDescription("Capture kWh").performClick()
        compose.onNodeWithContentDescription("Capture Maximum demand").performClick()
        compose.onNodeWithContentDescription("Capture Power factor").performClick()
        assertEquals(listOf("kwh", "md", "pf"), opened)
    }

    // ---------------------------------------------------------------- offline door locked / defective

    @Test
    fun offlineReviewShowsThePhotoTheReasonAndNoReadings() {
        var retakes = 0
        var reasonTaps = 0
        show {
            StatusOfflineSpecialReview(
                uiState = StatusUiState(status = "Door Locked", isSpecialStatus = true, isOfflineMode = true,
                    imageUri = photo, abnormalities = "Refused Reading"),
                onRetake = { retakes++ }, onChangeReason = { reasonTaps++ },
            )
        }
        compose.onNodeWithText("Photo of the premises").assertIsDisplayed()
        compose.onNodeWithText("✓  Photo added").assertIsDisplayed()
        compose.onNodeWithText("Refused Reading").assertIsDisplayed()
        compose.onNodeWithText("No readings").assertIsDisplayed()

        compose.onNodeWithText("↻  Retake").performClick()
        compose.onNodeWithText("Reason · tap to change").performClick()
        assertEquals(1, retakes)
        assertEquals(1, reasonTaps)
    }

    @Test
    fun offlineReviewBeforeAnyPhoto() {
        show {
            StatusOfflineSpecialReview(
                uiState = StatusUiState(status = "Meter Defective", isSpecialStatus = true, isOfflineMode = true),
                onRetake = {}, onChangeReason = {},
            )
        }
        compose.onNodeWithText("Photo of the meter").assertIsDisplayed()
        compose.onNodeWithText("No photo yet").assertIsDisplayed()
        compose.onNodeWithText("Take photo").assertIsDisplayed()
        compose.onNodeWithText("Reason not selected").assertIsDisplayed()
    }

    @Test
    fun onlineWithAnOfflineKwhNextWaitsAndSaysWhy() {
        val state = mutableStateOf(StatusUiState(isLocationFetched = true, isClick = true, kwhNeedsReverify = true))
        show { StatusActions(uiState = state.value, onSaveForLater = {}, onNext = {}) }
        compose.onNodeWithText("NEXT").assertIsNotEnabled()
        compose.onNodeWithText("kWh was read offline", substring = true).assertIsDisplayed()

        state.value = state.value.copy(kwhNeedsReverify = false) // kWh confirmed again online
        compose.onNodeWithText("NEXT").assertIsEnabled()
        compose.onNodeWithText("kWh was read offline", substring = true).assertDoesNotExist()
    }

    // ---------------------------------------------------------------- offline status lock

    @Test
    fun lockedToOkTheOtherStatusesExplainInsteadOfSwitching() {
        val selected = mutableListOf<String>()
        val lockedTaps = mutableListOf<String>()
        show {
            MeterStatusSelector(
                selectedStatus = "Ok", enabled = true, onStatusSelected = { selected += it },
                lockedStatus = "Ok", onLockedTap = { lockedTaps += it },
            )
        }
        compose.onNodeWithText("Door locked").performClick()
        compose.onNodeWithText("Defective").performClick()
        compose.onNodeWithText("OK").performClick()
        assertEquals(listOf("Ok"), selected)          // only the locked status reacts
        assertEquals(listOf("Ok", "Ok"), lockedTaps)  // the others show the lock message
    }

    @Test
    fun lockedToDoorLockedOkAndDefectiveAreBlocked() {
        val selected = mutableListOf<String>()
        val lockedTaps = mutableListOf<String>()
        show {
            MeterStatusSelector(
                selectedStatus = "Door Locked", enabled = true, onStatusSelected = { selected += it },
                lockedStatus = "Door Locked", onLockedTap = { lockedTaps += it },
            )
        }
        compose.onNodeWithText("OK").performClick()
        compose.onNodeWithText("Defective").performClick()
        assertEquals(emptyList<String>(), selected)
        assertEquals(listOf("Door Locked", "Door Locked"), lockedTaps)
    }

    @Test
    fun withoutALockEveryStatusCanBeChosen() {
        val selected = mutableListOf<String>()
        show { MeterStatusSelector(selectedStatus = "Ok", enabled = true, onStatusSelected = { selected += it }) }
        compose.onNodeWithText("Door locked").performClick()
        compose.onNodeWithText("Defective").performClick()
        compose.onNodeWithText("OK").performClick()
        assertEquals(listOf("Door Locked", "Meter Defective", "Ok"), selected)
    }

    @Test
    fun infoRowShowsCategoryLoadAndLastVisit() {
        show { StatusInfoRow(category = "DS-II (D)", contractLoad = "5.0", previousStatus = "Failed") }
        compose.onNodeWithText("DS-II (D)", substring = true).assertIsDisplayed()
        compose.onNodeWithText("5.0 kW", substring = true).assertIsDisplayed()
        compose.onNodeWithText("Last visit failed", substring = true).assertIsDisplayed()
    }
}
