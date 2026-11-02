package com.sujanix.truereadlink.data.repository

import org.junit.Assert.assertEquals
import org.junit.Test

/** MD status sent to DynamoDB = the status saved at Confirm (was always re-analysed to "Failed"). */
class UploadStatusTest {

    private val analysedAsFailed = { "Failed" to "Incorrect Reading" }

    @Test fun savedPassedIsKept() =
        assertEquals("Passed" to "", UploadStatus.keepSaved("Passed", "", analysedAsFailed))

    @Test fun savedPassedKeepsItsException() =
        assertEquals("Passed" to "Image Spoofed", UploadStatus.keepSaved("Passed", "Image Spoofed", analysedAsFailed))

    @Test fun savedFailedIsKept() =
        assertEquals("Failed" to "Incorrect Reading", UploadStatus.keepSaved("Failed", "Incorrect Reading") { "Passed" to "" })

    @Test fun nothingSavedFallsBackToTheOldAnalysis() {
        assertEquals("Failed" to "Incorrect Reading", UploadStatus.keepSaved("", "", analysedAsFailed))
        assertEquals("" to "", UploadStatus.keepSaved("", "") { "" to "" })
    }
}
