package com.sujanix.truereadlink.ui.screens

import android.app.Application
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import com.sujanix.truereadlink.data.local.entity.Meter
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Summary screen sections on a real Compose host (Robolectric): Submit, reading cards, chips, remarks. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class SummaryScreenUiTest {

    @get:Rule
    val compose = createComposeRule()

    // ---------------------------------------------------------------- Submit

    @Test
    fun submitIsPressedOnceThenShowsSaving() {
        val submitting = mutableStateOf(false)
        var presses = 0
        compose.setContent {
            SummarySubmitBar(isSubmitting = submitting.value, onSubmit = { presses++; submitting.value = true })
        }
        compose.onNodeWithText("Submit").assertIsEnabled().performClick()
        compose.onNodeWithText("Saving…").assertIsNotEnabled()
        assertEquals(1, presses)
    }

    // ---------------------------------------------------------------- reading cards

    private val kwh = Meter(isKwhOrMD = "KWH")
    private val md = Meter(isKwhOrMD = "MD")

    @Test
    fun readingCardsShowTheReadingsAndTheirSource() {
        compose.setContent {
            Column {
                SummaryReadingsDetails(
                    images = emptyList(),
                    kwhMeter = kwh, mdMeter = md, pfMeter = null, kvahMeter = null,
                    kwhReading = "6350", kwhManualReading = "6350",
                    mdReading = "7.04", mdManualReading = "7.41",
                    pfReading = "", pfManualReading = "",
                    kvahReading = "", kvahManualReading = "",
                    kvaIsCalculated = true, pfIsCalculated = false, kvahIsCalculated = false,
                    onEdit = {},
                )
            }
        }
        compose.onNodeWithContentDescription("Edit kWh").assertIsDisplayed()  // title "kWh" and unit "kWh" are both text
        compose.onNodeWithText("6350").assertIsDisplayed()
        compose.onNodeWithText("✓ OCR").assertIsDisplayed()          // manual equals OCR
        compose.onNodeWithText("Maximum demand").assertIsDisplayed()
        compose.onNodeWithText("7.41").assertIsDisplayed()           // the manual value is shown
        compose.onNodeWithText("✎ Calculated").assertIsDisplayed()   // KVA calculated
        compose.onNodeWithText("Power factor").assertDoesNotExist()
        compose.onNodeWithText("Kvah").assertDoesNotExist()
    }

    @Test
    fun calculatedKvaAndKvahAreShownWithTheCapturedReading() {
        compose.setContent {
            Column {
                SummaryReadingsDetails(
                    images = emptyList(),
                    kwhMeter = null, mdMeter = md, pfMeter = null, kvahMeter = Meter(isKwhOrMD = "KVAH"),
                    kwhReading = "", kwhManualReading = "",
                    mdReading = "4.5", mdManualReading = "4.5",
                    pfReading = "", pfManualReading = "",
                    kvahReading = "1500", kvahManualReading = "1500",
                    kvaIsCalculated = true, pfIsCalculated = false, kvahIsCalculated = true,
                    calculatedKva = "5.00", calculatedKvah = "1600",
                    onEdit = {},
                )
            }
        }
        compose.onNodeWithText("5.00").assertIsDisplayed()
        compose.onNodeWithText("kVA").assertIsDisplayed()
        compose.onNodeWithText("Calculated from 4.5 kW").assertIsDisplayed()
        compose.onNodeWithText("1600").assertIsDisplayed()
        compose.onNodeWithText("Calculated from 1500 kWh").assertIsDisplayed()
    }

    @Test
    fun valuesFilledForAnAnalogMeterHaveNoPencil() {
        compose.setContent {
            Column {
                SummaryReadingsDetails(
                    images = emptyList(),
                    kwhMeter = kwh, mdMeter = md, pfMeter = null, kvahMeter = null,
                    kwhReading = "6350", kwhManualReading = "", mdReading = "5.0", mdManualReading = "5.0",
                    pfReading = "", pfManualReading = "", kvahReading = "", kvahManualReading = "",
                    kvaIsCalculated = true, pfIsCalculated = false, kvahIsCalculated = false,
                    canEditMd = false,
                    onEdit = {},
                )
            }
        }
        compose.onNodeWithContentDescription("Edit kWh").assertIsDisplayed()
        compose.onNodeWithContentDescription("Edit Maximum demand").assertDoesNotExist()
        compose.onNodeWithText("5.0").assertIsDisplayed() // no calculation: the saved value in kW
    }

    @Test
    fun editGoesBackToThatReading() {
        val routes = mutableListOf<String>()
        compose.setContent {
            Column {
                SummaryReadingsDetails(
                    images = emptyList(),
                    kwhMeter = kwh, mdMeter = md, pfMeter = null, kvahMeter = null,
                    kwhReading = "6350", kwhManualReading = "", mdReading = "7.04", mdManualReading = "",
                    pfReading = "", pfManualReading = "", kvahReading = "", kvahManualReading = "",
                    kvaIsCalculated = false, pfIsCalculated = false, kvahIsCalculated = false,
                    onEdit = { routes += it },
                )
            }
        }
        compose.onNodeWithContentDescription("Edit kWh").performClick()
        compose.onNodeWithContentDescription("Edit Maximum demand").performClick()
        assertEquals(listOf("kwh", "md"), routes)
    }

    @Test
    fun aMissingReadingSaysNotFound() {
        compose.setContent {
            Column {
                SummaryReadingsDetails(
                    images = emptyList(),
                    kwhMeter = kwh, mdMeter = null, pfMeter = null, kvahMeter = null,
                    kwhReading = "", kwhManualReading = "", mdReading = "", mdManualReading = "",
                    pfReading = "", pfManualReading = "", kvahReading = "", kvahManualReading = "",
                    kvaIsCalculated = false, pfIsCalculated = false, kvahIsCalculated = false,
                    onEdit = {},
                )
            }
        }
        compose.onNodeWithText("Not Found").assertIsDisplayed()
    }

    // ---------------------------------------------------------------- chips

    @Test
    fun statusChipSaysMeterOkAndCountsPhotos() {
        compose.setContent { SummaryStatusChips(isSpecialStatus = false, meterStatus = "YES", images = listOf("/a.jpg", "/b.jpg")) }
        compose.onNodeWithText("Meter OK").assertIsDisplayed()
        compose.onNodeWithText("2 photos").assertIsDisplayed()
    }

    @Test
    fun specialStatusChipShowsTheStatus() {
        compose.setContent { SummaryStatusChips(isSpecialStatus = true, meterStatus = "Door Locked", images = listOf("/a.jpg")) }
        compose.onNodeWithText("Door Locked").assertIsDisplayed()
        compose.onNodeWithText("1 photo").assertIsDisplayed()
    }

    // ---------------------------------------------------------------- remarks

    @Test
    fun remarksAreTypedAndSaved() {
        var saved: String? = null
        compose.setContent {
            var remarks by remember { mutableStateOf("") }
            SummaryRemarksDialog(
                remarks = remarks,
                onRemarksChange = { remarks = it },
                onSave = { saved = remarks },
                onDismiss = {},
            )
        }
        compose.onNode(hasSetTextAction()).performTextInput("Gate locked, neighbour informed")
        compose.onNodeWithText("Save").performClick()
        assertEquals("Gate locked, neighbour informed", saved)
    }

    @Test
    fun remarksButtonSaysAddOrEdit() {
        val remarks = mutableStateOf("")
        var taps = 0
        compose.setContent { SummaryRemarksButton(remarks = remarks.value, onClick = { taps++ }) }
        compose.onNodeWithText("Add remarks").performClick()
        remarks.value = "rmk"
        compose.onNodeWithText("Edit remarks").assertIsDisplayed()
        assertEquals(1, taps)
    }
}
