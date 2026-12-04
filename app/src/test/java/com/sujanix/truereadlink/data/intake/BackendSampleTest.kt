package com.sujanix.truereadlink.data.intake

import com.google.gson.JsonElement
import com.google.gson.JsonNull
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.google.gson.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The app's request body against the backend's own samples (8 Nov 2026), field for field.
 * Only the values the backend asked to be different from its sample are allowed to differ.
 */
class BackendSampleTest {

    private val rules = IntakeTestSupport.rules
    private val builder = IntakeRecordBuilder(rules)
    private val json = ApiJson(rules)
    private val validator = PayloadValidator(rules)

    /** Agreed differences from the sample: what the model detected, and option A for the overrides. */
    private val agreed = mapOf<String, JsonElement>(
        "kwh_parameter_type" to JsonPrimitive("kwh"),          // sample "Parameters Unavailable"; backend: whatever the models detected
        "md_parameter_type" to JsonPrimitive("md"),
        "pf_parameter_type" to JsonPrimitive("pf"),
        "overridden_ocr_status_code" to JsonPrimitive("Passed"),             // sample "Failed"; backend chose option A (status before the edit)
        "overridden_ocr_exception_code" to JsonNull.INSTANCE,               // "No Exception Found" is sent empty (2 Dec 2026)
    )

    private val addedAfterSample = setOf("reader_name")

    private fun body(): JsonObject {
        val record = builder.build(IntakeTestData.backendSampleReading(), null, IntakeTestData.sampleSentAt)
        val check = validator.checkIntake(record)
        assertTrue("errors ${check.errors}", check.ok)
        val sent = JsonParser.parseString(json.body(listOf(record))).asJsonObject
        return sent.getAsJsonArray("records").single().asJsonObject
    }

    @Test
    fun everyFieldOfTheIntakeSampleInTheSameOrder() {
        val sample = IntakeTestSupport.backendIntakeSample
        val sent = body()
        // Fields added after the sample (8 Nov 2026): reader_name (4 Dec 2026).
        assertEquals(sample.keySet().toList(), sent.keySet().toList() - addedAfterSample)
        for ((k, want) in sample.entrySet()) {
            // 2 Dec 2026: "No Exception Found" in the sample is sent empty (NULL) by the app.
            val noException = want.isJsonPrimitive && want.asString == "No Exception Found"
            assertEquals("field $k", agreed[k] ?: if (noException) JsonNull.INSTANCE else want, sent.get(k))
        }
    }

    @Test
    fun numbersAreJsonNumbersNotText() {
        val sent = body()
        for (k in listOf("kwh_reading", "kwh_ocr_reading", "previous_reading", "md_reading", "pf_reading",
            "latitude", "longitude", "calculated_kvah", "meter_multiplication_factor", "change_type")) {
            assertTrue("$k is a number", sent.get(k).asJsonPrimitive.isNumber)
        }
        assertEquals("13007", sent.get("kwh_reading").toString())
        assertEquals("1.47", sent.get("md_reading").toString())
        assertEquals("24.753018", sent.get("latitude").toString())
        assertEquals("13985.5", sent.get("calculated_kvah").toString())
        assertTrue(sent.get("is_spoofed").asJsonPrimitive.isBoolean)
    }

    @Test
    fun theFailedSampleShape() {
        val sample = IntakeTestSupport.backendFailedSample
        // The sample's case: a kWh display photographed on the PF screen (PF 773).
        val reading = IntakeTestData.backendSampleReading().copy(
            consumerAcNo = "230109144440", presentPf = "773", pfManualReading = "773",
        )
        val record = builder.build(reading, null, IntakeTestData.sampleSentAt)
        val errors = validator.checkIntake(record).errors
        assertEquals(listOf("pf_reading", "pf_ocr_reading"), errors.map { it.field })
        assertEquals(PayloadValidator.VALUE_OUT_OF_RANGE, errors.first().code)

        val item = FailedItemBuilder.build(record, errors, IntakeTestData.millis("2026-11-04T09:30:18+05:30"))
        val sent = JsonParser.parseString(json.failedBody(listOf(item))).asJsonObject.getAsJsonArray("records").single().asJsonObject
        assertEquals(sample.keySet().toList(), sent.keySet().toList())
        for (k in listOf("failed_at", "failed_date", "stage", "error_code", "error_field", "discom", "section_code",
            "consumer_account_no", "reader_code", "read_at", "billing_month", "resolution")) {
            assertEquals("field $k", sample.get(k), sent.get(k))
        }
        assertTrue(Regex("FAILED#[0-9a-f]{24}").matches(sent.get("record_id").asString))
        // payload: the reading without status / pending_at, typed like an intake record.
        val payload = sent.getAsJsonObject("payload")
        assertEquals(sample.getAsJsonObject("payload").keySet().toList(), payload.keySet().toList() - addedAfterSample)
        assertTrue("reader_name in the failed payload", "reader_name" in payload.keySet())
        assertEquals("773", payload.get("pf_reading").toString())
        assertTrue(validator.checkFailed(item).ok)
    }
}
