package com.sujanix.truereadlink.ui.activity

import android.app.Application
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Forced Engine update (decided 27 Oct 2026): the required Engine version comes from Remote Config
 * new_sb_fg_version, field engine_version_code of the reader's subdivision; the app's built-in
 * minimum (2) still applies.
 */
@RunWith(RobolectricTestRunner::class) // real org.json
@Config(sdk = [34], application = Application::class)
class EngineRequiredVersionTest {

    @Test
    fun engineVersionIsReadFromTheSubdivisionEntry() {
        val entry = JSONObject("""{"name":"DAUD","version_code":14,"min_supported_version_code":12,"models_version":3,"engine_version_code":3}""")
        assertEquals(3, AppUpdatePolicy.engineVersion(entry))
    }

    @Test
    fun missingOrUnusableFieldMeansNoRemoteValue() {
        assertNull(AppUpdatePolicy.engineVersion(JSONObject("""{"name":"DAUD","version_code":14}""")))
        assertNull(AppUpdatePolicy.engineVersion(JSONObject("""{"engine_version_code":0}""")))
        assertNull(AppUpdatePolicy.engineVersion(JSONObject("""{"engine_version_code":-5}""")))
        assertNull(AppUpdatePolicy.engineVersion(JSONObject("""{"engine_version_code":"abc"}""")))
    }

    @Test
    fun aNumberSentAsTextStillCounts() {
        assertEquals(4, AppUpdatePolicy.engineVersion(JSONObject("""{"engine_version_code":"4"}""")))
    }

    @Test
    fun remoteConfigRaisesTheRequiredVersionButNeverBelowTheAppMinimum() {
        // App minimum is 1 since the Engine was renumbered to versionCode 1 (3 Nov 2026).
        assertEquals(1L, EnginePackage.requiredVersion(null))
        assertEquals(1L, EnginePackage.requiredVersion(0))
        assertEquals(1L, EnginePackage.requiredVersion(1))
        assertEquals(2L, EnginePackage.requiredVersion(2))
        assertEquals(5L, EnginePackage.requiredVersion(5))
    }

    @Test
    fun theDecisionEntryCarriesTheEngineVersion() {
        val json = """{"subdivisions":[{"name":"DAUD","version_code":14,"min_supported_version_code":12,"engine_version_code":4}]}"""
        val decision = AppUpdatePolicy.decide(json, "DAUD") { 14 }
        decision as AppUpdatePolicy.Decision.UpToDate
        assertEquals(4, AppUpdatePolicy.engineVersion(decision.entry))
    }
}
