package com.sujanix.truereadlink.data.intake

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The phone must decide exactly what validate_app_payload.py decides.
 *
 * fixtures.json was produced by running the backend's script on every case (one valid record plus
 * one record per way each rule can be broken, and the failed-table rules). Each case here must give
 * the same error fields and the same warning fields, in the same order.
 *
 * When the contract or the script changes: replace both files, rerun parity/gen.py, copy the new
 * fixtures.json here, and this test shows exactly what the app must change.
 */
class ContractParityTest {

    private val validator = PayloadValidator(IntakeTestSupport.rules)

    @Test
    fun intakeChecksMatchTheScript() {
        val cases = IntakeTestSupport.fixtures.getAsJsonArray("intake")
        var checked = 0
        for (c in cases) {
            val o = c.asJsonObject
            val name = o.get("name").asString
            val result = validator.checkIntake(IntakeTestSupport.unwrap(o.get("item")), typed = true)
            assertEquals("errors of $name", o.getAsJsonArray("errors").map { it.asString }, result.errors.map { it.field })
            assertEquals("warnings of $name", o.getAsJsonArray("warnings").map { it.asString }, result.warnings.map { it.field })
            checked++
        }
        println("Contract parity: $checked intake cases match validate_app_payload.py")
        assertTrue(checked >= 60)
    }

    @Test
    fun failedChecksMatchTheScript() {
        for (c in IntakeTestSupport.fixtures.getAsJsonArray("failed")) {
            val o = c.asJsonObject
            val name = o.get("name").asString
            val result = validator.checkFailed(IntakeTestSupport.unwrap(o.get("item")))
            assertEquals("errors of $name", o.getAsJsonArray("errors").map { it.asString }, result.errors.map { it.field })
            assertEquals("warnings of $name", o.getAsJsonArray("warnings").map { it.asString }, result.warnings.map { it.field })
        }
    }

    @Test
    fun errorCodesFollowThePlan() {
        fun codeOf(name: String): List<String> {
            val o = IntakeTestSupport.fixtures.getAsJsonArray("intake").map { it.asJsonObject }.first { it.get("name").asString == name }
            return validator.checkIntake(IntakeTestSupport.unwrap(o.get("item"))).errors.map { it.code }.distinct()
        }
        assertEquals(listOf("VALUE_OUT_OF_RANGE"), codeOf("pf_kwh_on_pf_screen"))
        assertEquals(listOf("INVALID_READING"), codeOf("today_style_kwh_not_found"))
        assertEquals(listOf("INVALID_DATE"), codeOf("prev_date_ddmmyyyy"))
        assertEquals(listOf("FIELD_TOO_LONG"), codeOf("name_101"))
        assertEquals(listOf("MISSING_FIELD"), codeOf("missing_read_at"))
        assertEquals(listOf("UNKNOWN_DISCOM"), codeOf("discom_unknown"))
        assertEquals(listOf("CAPTURE_CORRUPT"), codeOf("spoof_string"))
        assertEquals(listOf("CAPTURE_CORRUPT"), codeOf("unknown_field"))
    }

    @Test
    fun southOnlyRuleSendsNorthToTheFailedTable() {
        val north = IntakeTestSupport.fixtures.getAsJsonArray("intake").map { it.asJsonObject }
            .first { it.get("name").asString == "discom_north" }
        val p = IntakeTestSupport.unwrap(north.get("item"))
        assertTrue(validator.checkIntake(p).ok) // the script accepts NBPDCL ...
        assertEquals("UNKNOWN_DISCOM", validator.checkSouthOnly(p)?.code) // ... this South build does not
    }

    @Test
    fun shippedContractHasTheDecidedLatLongLimits() {
        assertEquals(9 to 6, IntakeTestSupport.rules.numericLimits["latitude"])
        assertEquals(9 to 6, IntakeTestSupport.rules.numericLimits["longitude"])
        assertEquals(71, IntakeTestSupport.rules.fields.size)
    }
}
