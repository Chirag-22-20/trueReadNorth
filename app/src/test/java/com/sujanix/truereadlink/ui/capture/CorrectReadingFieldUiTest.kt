package com.sujanix.truereadlink.ui.capture

import android.app.Application
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTextReplacement
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The edit field: label, detected parameter, and a refused change leaves the text as it was. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class CorrectReadingFieldUiTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun showsLabelValueAndParameter_andKeepsTheTextWhenAChangeIsRefused() {
        val accepted = mutableListOf<String>()
        compose.setContent {
            CorrectReadingField(reading = "0.52", value = "0.52", parameterLabel = "MD", onChange = { text ->
                DigitEditRule.typed(text, 7)?.let { accepted += it } != null
            })
        }
        compose.onNodeWithText("Correct reading", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithText("MD", useUnmergedTree = true).assertIsDisplayed()
        compose.onNode(hasSetTextAction()).performTextReplacement("0.55")
        compose.onNodeWithText("0.55", useUnmergedTree = true).assertIsDisplayed()
        compose.onNode(hasSetTextAction()).performTextReplacement("0.5555")
        compose.onNodeWithText("0.55", useUnmergedTree = true).assertIsDisplayed()
        assertEquals(listOf("0.55"), accepted)
    }
}
