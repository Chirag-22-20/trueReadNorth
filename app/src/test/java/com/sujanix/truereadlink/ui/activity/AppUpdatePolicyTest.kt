package com.sujanix.truereadlink.ui.activity

import com.sujanix.truereadlink.ui.activity.AppUpdatePolicy.Decision
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Locks the forced-update rule from Remote Config new_sb_fg_version. */
@RunWith(RobolectricTestRunner::class) // real org.json
@Config(sdk = [34], application = android.app.Application::class)
class AppUpdatePolicyTest {

    private val config = """{"subdivisions":[
        {"name":"KOILWAR","version_code":15,"min_supported_version_code":12,"models_version":3},
        {"name":"DAUD","version_code":0,"min_supported_version_code":0},
        {"name":"BAD","version_code":10,"min_supported_version_code":11},
        {"name":"koilwar","version_code":99,"min_supported_version_code":1}
    ]}"""

    private fun decide(subDiv: String, installed: Int, json: String = config) = AppUpdatePolicy.decide(json, subDiv) { installed }

    @Test
    fun olderVersionMustUpdate() {
        val d = decide("KOILWAR", 14)
        assertTrue(d is Decision.MustUpdate)
        d as Decision.MustUpdate
        assertEquals(14, d.currentVersion)
        assertEquals(15, d.latestVersion)
        assertEquals(3, d.entry.optInt("models_version"))
    }

    @Test
    fun everyReleaseIsMandatoryEvenAboveTheMinimum() = assertTrue(decide("KOILWAR", 13) is Decision.MustUpdate)

    @Test
    fun latestOrNewerIsUpToDate() {
        assertTrue(decide("KOILWAR", 15) is Decision.UpToDate)
        assertTrue(decide("KOILWAR", 16) is Decision.UpToDate)
    }

    @Test
    fun nameMatchIsTrimmedAndIgnoresCaseAndTheFirstEntryWins() {
        // " koilwar " matches the first KOILWAR entry (15), not the later "koilwar" one (99).
        assertTrue(decide(" koilwar ", 15) is Decision.UpToDate)
    }

    @Test
    fun unusableVersionsAreInvalid() {
        assertEquals(Decision.Invalid("DAUD"), decide("DAUD", 1))
        assertEquals(Decision.Invalid("BAD"), decide("BAD", 1)) // minimum above latest
    }

    @Test
    fun unknownSubdivisionAndMissingList() {
        assertEquals(Decision.NotFound, decide("ARRAH", 1))
        assertEquals(Decision.MissingSubdivisions, decide("KOILWAR", 1, """{"other":1}"""))
        assertEquals(Decision.NotFound, decide("KOILWAR", 1, """{"subdivisions": []}""")) // the default value
    }

    @Test
    fun unreadableJsonThrowsAsBefore() {
        try {
            decide("KOILWAR", 1, "not json"); fail("expected an exception")
        } catch (e: Exception) {
            // MainActivity logs "App version check failed" and skips the rest, as before.
        }
    }
}
