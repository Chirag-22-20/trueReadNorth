package com.sujanix.truereadlink.data.intake

import java.security.MessageDigest

/**
 * The TrueReadFailedSouth item for a reading the app cannot write to the intake table.
 *
 * record_id is FAILED#<first 24 hex of sha256> of the record without the values that change on
 * every try (received_at, raw_record, synced_at), so the same bad reading resent replaces its own item
 * instead of piling up copies. No status / pending_at: the failed table must never be picked up
 * by the consumer.
 */
object FailedItemBuilder {

    private const val MAX_MESSAGE = 1800
    private const val MAX_PAYLOAD_JSON = 300_000

    fun build(
        record: Map<String, Any?>,
        errors: List<PayloadValidator.Issue>,
        attemptCount: Int,
        appVersion: String,
        deviceId: String?,
        nowMillis: Long,
    ): LinkedHashMap<String, Any?> {
        require(errors.isNotEmpty()) { "A failed item needs at least one error" }
        val first = errors.first()
        val failedAt = IntakeRecordBuilder.isoTimestamp(nowMillis)
        val discom = record["discom"] as? String
        val payloadJson = DynamoItemMapper.plainJson(record).let {
            if (it.length <= MAX_PAYLOAD_JSON) it else DynamoItemMapper.plainJson(record - "raw_record")
        }
        return linkedMapOf(
            "record_id" to failedId(record),
            "failed_at" to failedAt,
            "failed_date" to failedAt.take(10),
            "error_code" to first.code,
            "error_message" to errors.joinToString("; ") { "${it.field}: ${it.message}" }.take(MAX_MESSAGE),
            "error_field" to first.field,
            "discom" to if (discom == PayloadValidator.SOUTH_DISCOM || discom == "NBPDCL") discom else "UNKNOWN",
            "source" to IntakeRecordBuilder.SOURCE,
            "payload" to record,
            "payload_json" to payloadJson,
            "consumer_account_no" to record["consumer_account_no"],
            "section_code" to record["section_code"],
            "reader_code" to record["reader_code"],
            "app_version" to appVersion,
            "device_id" to deviceId,
            "attempt_count" to attemptCount,
        )
    }

    fun failedId(record: Map<String, Any?>): String {
        // synced_at changes on every send, so it is left out like received_at: a resend must
        // replace its own failed item, not add a new one.
        val stable = record.filterKeys { it != "received_at" && it != "raw_record" && it != "synced_at" }.toSortedMap()
        val digest = MessageDigest.getInstance("SHA-256").digest(DynamoItemMapper.plainJson(stable).toByteArray(Charsets.UTF_8))
        return "FAILED#" + digest.joinToString("") { "%02x".format(it) }.take(24)
    }
}
