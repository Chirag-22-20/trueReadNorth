package com.sujanix.truereadlink.data.intake

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FailedItemAndWriterTest {

    private val rules = IntakeTestSupport.rules
    private val validator = PayloadValidator(rules)
    private val failedMapper = DynamoItemMapper(rules.failedFields)

    private val record = linkedMapOf<String, Any?>(
        "record_id" to "SBPDCL#12523#5301#2026-10-01", "status" to "PENDING", "discom" to "SBPDCL",
        "consumer_account_no" to "12523", "section_code" to "5301", "reader_code" to "MR123",
        "pf_reading" to "6507", "received_at" to "2026-10-23T13:02:31+05:30",
        "raw_record" to mapOf("prsnt_rdng" to "6350", "is_spoofed" to false),
    )
    private val errors = listOf(PayloadValidator.Issue("pf_reading", "VALUE_OUT_OF_RANGE", "does not fit numeric(4,3)"))

    @Test
    fun failedItemMatchesTheFailedContract() {
        val item = FailedItemBuilder.build(record, errors, 1, "7.2.14", "dev1", 1792745994914)
        val asScriptSeesIt = IntakeTestSupport.unwrapJson(failedMapper.wireJson(item))
        val check = validator.checkFailed(asScriptSeesIt)
        assertTrue("errors ${check.errors}", check.ok)
        assertTrue("warnings ${check.warnings}", check.warnings.isEmpty())
        assertEquals("VALUE_OUT_OF_RANGE", item["error_code"])
        assertEquals("pf_reading", item["error_field"])
        assertFalse(item.containsKey("status")); assertFalse(item.containsKey("pending_at"))
        assertEquals(mapOf("N" to "1"), failedMapper.toWire(item)["attempt_count"])
        assertTrue((failedMapper.toWire(item)["payload"] as Map<*, *>).containsKey("M"))
    }

    @Test
    fun sameBadReadingResentLandsOnTheSameFailedItem() {
        val a = FailedItemBuilder.failedId(record)
        val b = FailedItemBuilder.failedId(record + mapOf("received_at" to "2026-10-24T09:00:00+05:30", "raw_record" to mapOf("x" to "y")))
        assertEquals(a, b)
        assertTrue(Regex("FAILED#[0-9a-f]{24}").matches(a))
        assertNotEquals(a, FailedItemBuilder.failedId(record + ("pf_reading" to "6508")))
    }

    @Test
    fun unknownDiscomIsMarkedUnknown() {
        val item = FailedItemBuilder.build(record + ("discom" to "XYZ"), errors, 1, "7.2.14", null, 1792745994914)
        assertEquals("UNKNOWN", item["discom"])
    }

    @Test
    fun eachAwsErrorHasAFixedAction() {
        assertTrue(DynamoWriter.classify("ProvisionedThroughputExceededException", 400, "") is DynamoWriter.Result.Retry)
        assertTrue(DynamoWriter.classify("ThrottlingException", 400, "") is DynamoWriter.Result.Retry)
        assertTrue(DynamoWriter.classify("InternalServerError", 500, "") is DynamoWriter.Result.Retry)
        assertTrue(DynamoWriter.classify(null, 503, "") is DynamoWriter.Result.Retry)
        assertTrue(DynamoWriter.classify("AccessDeniedException", 400, "") is DynamoWriter.Result.AuthProblem)
        assertTrue(DynamoWriter.classify("UnrecognizedClientException", 400, "") is DynamoWriter.Result.AuthProblem)
        assertTrue(DynamoWriter.classify("ValidationException", 400, "Item size has exceeded the maximum allowed size") is DynamoWriter.Result.TooLarge)
        assertTrue(DynamoWriter.classify("ValidationException", 400, "One or more parameter values were invalid") is DynamoWriter.Result.Rejected)
        assertTrue(DynamoWriter.classify("ResourceNotFoundException", 400, "Requested resource not found") is DynamoWriter.Result.Rejected)
    }

    @Test
    fun mapperTypesFollowTheContract() {
        val mapper = DynamoItemMapper(rules.fields)
        val w = mapper.toWire(linkedMapOf(
            "attempts" to 0, "kwh_reading" to "0100", "is_spoofed" to false, "latitude" to null,
            "office" to mapOf("zone_name" to "Patna", "circle_name" to null),
            "raw_record" to mapOf("n" to java.math.BigDecimal("1.50"), "b" to true, "s" to ""),
        ))
        assertEquals(mapOf("N" to "0"), w["attempts"])
        assertEquals(mapOf("S" to "0100"), w["kwh_reading"])
        assertEquals(mapOf("BOOL" to false), w["is_spoofed"])
        assertEquals(mapOf("NULL" to true), w["latitude"])
        assertEquals(mapOf("M" to mapOf("zone_name" to mapOf("S" to "Patna"), "circle_name" to mapOf("NULL" to true))), w["office"])
        assertEquals(mapOf("M" to mapOf("n" to mapOf("N" to "1.50"), "b" to mapOf("BOOL" to true), "s" to mapOf("S" to ""))), w["raw_record"])
    }
}
