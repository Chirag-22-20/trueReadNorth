package com.sujanix.truereadlink.data.intake

import com.google.gson.JsonParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FailedItemAndApiTest {

    private val rules = IntakeTestSupport.rules
    private val validator = PayloadValidator(rules)
    private val json = ApiJson(rules)

    private val record = linkedMapOf<String, Any?>(
        "record_id" to "SBPDCL#12523#5301#2026-10-01", "status" to "PENDING", "pending_at" to "2026-10-23T13:02:30+05:30",
        "discom" to "SBPDCL", "consumer_account_no" to "12523", "section_code" to "5301", "reader_code" to "MR123",
        "read_at" to "2026-10-23T13:02:30+05:30", "billing_month" to "2026-10-01",
        "pf_reading" to "6507", "synced_at" to "2026-10-23T13:10:00+05:30",
    )
    private val errors = listOf(PayloadValidator.Issue("pf_reading", "VALUE_OUT_OF_RANGE", "does not fit numeric(4,3)"))

    @Test
    fun failedItemMatchesTheFailedContract() {
        val item = FailedItemBuilder.build(record, errors, 1792745994914)
        val check = validator.checkFailed(item)
        assertTrue("errors ${check.errors}", check.ok)
        assertTrue("warnings ${check.warnings}", check.warnings.isEmpty())
        assertEquals("VALUE_OUT_OF_RANGE", item["error_code"]); assertEquals("pf_reading", item["error_field"])
        assertEquals("app", item["stage"]); assertEquals("OPEN", item["resolution"])
        assertEquals("2026-10-23T13:02:30+05:30", item["read_at"]); assertEquals("2026-10-01", item["billing_month"])
        assertFalse(item.containsKey("status")); assertFalse(item.containsKey("pending_at"))
        @Suppress("UNCHECKED_CAST") val payload = item["payload"] as Map<String, Any?>
        assertFalse(payload.containsKey("status")); assertFalse(payload.containsKey("pending_at"))
        assertEquals("6507", payload["pf_reading"])
    }

    @Test
    fun sameBadReadingResentLandsOnTheSameFailedRecord() {
        val a = FailedItemBuilder.failedId(record)
        assertEquals(a, FailedItemBuilder.failedId(record + ("synced_at" to "2026-10-24T09:00:00+05:30")))
        assertTrue(Regex("FAILED#[0-9a-f]{24}").matches(a))
        assertNotEquals(a, FailedItemBuilder.failedId(record + ("pf_reading" to "6508")))
    }

    @Test
    fun unknownDiscomIsMarkedUnknown() {
        assertEquals("UNKNOWN", FailedItemBuilder.build(record + ("discom" to "XYZ"), errors, 1792745994914)["discom"])
    }

    @Test
    fun eachHttpAnswerHasAFixedAction() {
        val ok = """{"SendMessageResponse":{"ResponseMetadata":{"RequestId":"r1"},"SendMessageResult":{"MessageId":"m-123"}}}"""
        assertEquals(IntakeApi.Result.Ok("m-123"), IntakeApi.classify(200, ok))
        // What the API really answers (8 Nov 2026): the queue's XML.
        val xml = """<?xml version="1.0"?><SendMessageResponse xmlns="http://queue.amazonaws.com/doc/2012-11-05/">""" +
            "<SendMessageResult><MessageId>8c333b50-fa37-47f8-9169-eae49fdb373d</MessageId>" +
            "<MD5OfMessageBody>7eadea03fcd6cb17feb601eec74ca70b</MD5OfMessageBody></SendMessageResult>" +
            "<ResponseMetadata><RequestId>40f88ad1-2a00-0000-0000-000000000000</RequestId></ResponseMetadata></SendMessageResponse>"
        assertEquals(IntakeApi.Result.Ok("8c333b50-fa37-47f8-9169-eae49fdb373d"), IntakeApi.classify(200, xml))
        assertTrue(IntakeApi.classify(200, """{"message":"ok"}""") is IntakeApi.Result.Retry) // no queue answer: not trusted
        assertTrue(IntakeApi.classify(200, "<SendMessageResponse></SendMessageResponse>") is IntakeApi.Result.Retry)
        assertTrue(IntakeApi.classify(500, """{"message":"Internal Server Error"}""") is IntakeApi.Result.Retry)
        assertTrue(IntakeApi.classify(503, "") is IntakeApi.Result.Retry)
        assertTrue(IntakeApi.classify(429, "") is IntakeApi.Result.Retry)
        assertTrue(IntakeApi.classify(403, """{"message":"Forbidden"}""") is IntakeApi.Result.AuthProblem)
        assertTrue(IntakeApi.classify(401, "") is IntakeApi.Result.AuthProblem)
        assertTrue(IntakeApi.classify(400, """{"message":"Bad Request"}""") is IntakeApi.Result.Rejected)
        assertTrue(IntakeApi.classify(404, """{"message":"Not Found"}""") is IntakeApi.Result.Rejected)
    }

    @Test
    fun bodyTypesFollowTheContract() {
        val body = JsonParser.parseString(json.body(listOf(linkedMapOf(
            "kwh_reading" to "00.25", "kvah_reading" to "6350.125", "md_reading" to "1.4705", "pf_reading" to "0.950",
            "previous_reading" to "010773", "latitude" to "24.753018", "is_spoofed" to false, "consumer_name" to "Ram",
            "ekwh_reading" to null, "office" to mapOf("zone_name" to "Patna", "circle_name" to null),
        )))).asJsonObject
        val r = body.getAsJsonArray("records").single().asJsonObject
        assertEquals("0.25", r.get("kwh_reading").toString())      // number, not "0.25"
        assertEquals("6350.13", r.get("kvah_reading").toString())  // 2 decimals, rounded
        assertEquals("1.471", r.get("md_reading").toString())      // MD 3 decimals
        assertEquals("0.95", r.get("pf_reading").toString())
        assertEquals("10773", r.get("previous_reading").toString())
        assertEquals("24.753018", r.get("latitude").toString())
        assertEquals("false", r.get("is_spoofed").toString())
        assertEquals("\"Ram\"", r.get("consumer_name").toString())
        assertTrue(r.get("ekwh_reading").isJsonNull)                // empty -> null, still sent
        assertTrue(r.getAsJsonObject("office").get("circle_name").isJsonNull)
    }
}
