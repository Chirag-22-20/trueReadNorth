package com.sujanix.truereadlink.data.intake

import java.security.MessageDigest

/**
 * The failed record for a reading the app's own validator refuses (or the intake API refuses),
 * POSTed to the failed API (backend sample 05_example_failed_item_1.json, 8 Nov 2026):
 *
 *   record_id FAILED#<24 hex>, failed_at, failed_date, stage "app", error_code, error_field,
 *   error_message, discom, section_code, consumer_account_no, reader_code, read_at,
 *   billing_month, resolution "OPEN", payload = the reading without status / pending_at.
 *
 * record_id is FAILED#<first 24 hex of sha256> of the reading without the values that change on
 * every try (synced_at), so the same bad reading resent replaces its own failed record.
 */
object FailedItemBuilder {

    private const val MAX_MESSAGE = 1800
    const val STAGE_APP = "app"
    const val RESOLUTION_OPEN = "OPEN"

    fun build(
        record: Map<String, Any?>,
        errors: List<PayloadValidator.Issue>,
        nowMillis: Long,
    ): LinkedHashMap<String, Any?> {
        require(errors.isNotEmpty()) { "A failed item needs at least one error" }
        val first = errors.first()
        val failedAt = IntakeRecordBuilder.isoTimestamp(nowMillis)
        val discom = record["discom"] as? String
        return linkedMapOf(
            "record_id" to failedId(record),
            "failed_at" to failedAt,
            "failed_date" to failedAt.take(10),
            "stage" to STAGE_APP,
            "error_code" to first.code,
            "error_field" to first.field,
            "error_message" to errors.joinToString("; ") { "${it.field}: ${it.message}" }.take(MAX_MESSAGE),
            "discom" to if (discom == PayloadValidator.NORTH_DISCOM || discom == "NBPDCL") discom else "UNKNOWN",
            "section_code" to record["section_code"],
            "consumer_account_no" to record["consumer_account_no"],
            "reader_code" to record["reader_code"],
            "read_at" to record["read_at"],
            "billing_month" to record["billing_month"],
            "resolution" to RESOLUTION_OPEN,
            // A failed record must never look like a pending reading.
            "payload" to LinkedHashMap(record).apply { remove("status"); remove("pending_at") },
        )
    }

    fun failedId(record: Map<String, Any?>): String {
        // synced_at changes on every send (received_at / raw_record were removed in contract v2):
        // a resend must replace its own failed record, not add a new one.
        val stable = record.filterKeys { it != "received_at" && it != "raw_record" && it != "synced_at" }.toSortedMap()
        val digest = MessageDigest.getInstance("SHA-256").digest(IntakeJson.plainJson(stable).toByteArray(Charsets.UTF_8))
        return "FAILED#" + digest.joinToString("") { "%02x".format(it) }.take(24)
    }
}
