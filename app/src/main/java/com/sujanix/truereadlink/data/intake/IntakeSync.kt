package com.sujanix.truereadlink.data.intake

import android.annotation.SuppressLint
import android.content.Context
import android.provider.Settings
import com.sujanix.truereadlink.utils.AppLog as Log
import com.google.gson.Gson
import com.sujanix.truereadlink.BuildConfig
import com.sujanix.truereadlink.data.local.dao.OutboxDao
import com.sujanix.truereadlink.data.local.entity.OutboxReading
import com.sujanix.truereadlink.data.model.MeterData
import com.sujanix.truereadlink.data.model.toMeterDataRemote
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Sends one prepared reading (OCR status worked out, photos confirmed in S3) to DynamoDB.
 * This replaces the consumers_bulk call; when and how often it runs is still decided by
 * UserRepository.syncBulkData, unchanged.
 *
 *   build the T3 record -> validate (same rules as validate_app_payload.py)
 *     passes -> PutItem TrueReadIntakeSouth
 *     breaks a rule / refused as invalid -> PutItem TrueReadFailedSouth with the error code
 *
 * A reading is done only once DynamoDB confirms the write (SENT or FAILED_REPORTED). Network,
 * throttling and key problems leave it waiting for the next run, never dropped.
 */
@Singleton
class IntakeSync @Inject constructor(
    @ApplicationContext private val context: Context,
    private val outboxDao: OutboxDao,
    private val writer: DynamoWriter,
) {
    sealed class Outcome {
        object Sent : Outcome()
        data class FailedReported(val errorCode: String, val field: String) : Outcome()
        /** Network / throttling: stop this run, WorkManager retries with the usual backoff. */
        data class Retry(val reason: String) : Outcome()
        /** Keys refused: stop this run; nothing can be written until the keys are fixed. */
        data class AuthProblem(val reason: String) : Outcome()
        /** Could not be written anywhere this time (e.g. the failed table refused it); stays waiting. */
        data class NotReported(val reason: String) : Outcome()

        val isDone: Boolean get() = this is Sent || this is FailedReported
    }

    private val rules by lazy { ContractRules.fromAssets(context) }
    private val builder by lazy { IntakeRecordBuilder(rules) }
    private val validator by lazy { PayloadValidator(rules) }
    private val intakeMapper by lazy { DynamoItemMapper(rules.fields) }
    private val failedMapper by lazy { DynamoItemMapper(rules.failedFields) }
    private val gson = Gson()

    @SuppressLint("HardwareIds")
    private val deviceId: String? = runCatching {
        Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID)
    }.getOrNull()

    /**
     * Called at Submit, right after the reading is saved. Keeps the values the billing merge later
     * overwrites in meter_table (meter type, kVAh OCR status) and when the reading was saved.
     */
    suspend fun captureAtSubmit(data: MeterData) {
        runCatching {
            val now = System.currentTimeMillis()
            outboxDao.upsert(
                OutboxReading(
                    recordId = builder.recordIdFor(data),
                    syncState = OutboxReading.STATE_SAVED,
                    meterRowId = data.id.takeIf { it != 0 },
                    appVersion = BuildConfig.VERSION_NAME,
                    createdAt = now,
                    updatedAt = now,
                    discom = builder.text(data.descom)?.uppercase(),
                    consumerAccountNo = builder.text(data.consumerAcNo),
                    sectionCode = builder.text(data.section),
                    meterType = builder.text(data.BA_Bill_DATE),
                    kvahOcrStatus = builder.text(data.BA_PreviousReadingStatus),
                )
            )
        }.onFailure { Log.e(TAG, "Could not save the Submit snapshot for ${data.consumerAcNo}", it) }
    }

    /** Logs the result of every send under DYNAMO_RESULT (debug builds); the send itself is unchanged. */
    suspend fun send(data: MeterData): Outcome {
        Log.i(RESULT_TAG, "consumer=${data.consumerAcNo} upload started")
        val outcome = sendOnce(data)
        val line = when (outcome) {
            Outcome.Sent -> "SUCCESS -> ${DynamoWriter.INTAKE_TABLE_SOUTH}"
            is Outcome.FailedReported -> "FAILED -> ${DynamoWriter.FAILED_TABLE_SOUTH} error=${outcome.errorCode} field=${outcome.field}"
            is Outcome.Retry -> "NOT SENT, kept on phone, will retry (${outcome.reason})"
            is Outcome.AuthProblem -> "NOT SENT, kept on phone: AWS keys refused (${outcome.reason})"
            is Outcome.NotReported -> "NOT SENT, kept on phone: neither table accepted it (${outcome.reason})"
        }
        Log.i(RESULT_TAG, "consumer=${data.consumerAcNo} RESULT=$line")
        return outcome
    }

    private suspend fun sendOnce(data: MeterData): Outcome {
        val now = System.currentTimeMillis()
        val recordId = runCatching { builder.recordIdFor(data) }.getOrDefault(data.consumerAcNo)
        val existing = runCatching { outboxDao.get(recordId) }.getOrNull()
        val base = existing ?: OutboxReading(recordId = recordId, createdAt = now, updatedAt = now)
        val attempt = base.sendAttempts + 1

        val raw: Map<String, Any?>? = runCatching {
            @Suppress("UNCHECKED_CAST")
            DynamoItemMapper.fromJson(gson.toJsonTree(data.toMeterDataRemote())) as Map<String, Any?>
        }.onFailure { Log.w(TAG, "raw_record not available for ${data.consumerAcNo}", it) }.getOrNull()

        val captured = existing?.let { IntakeRecordBuilder.Captured(it.meterType, it.kvahOcrStatus, it.createdAt) }
        val record: Map<String, Any?> = try {
            builder.build(data, captured, raw, now)
        } catch (e: Exception) {
            Log.e(TAG, "Cannot assemble the record for ${data.consumerAcNo}", e)
            val minimal = linkedMapOf<String, Any?>(
                "consumer_account_no" to data.consumerAcNo, "section_code" to data.section,
                "discom" to data.descom.trim().uppercase(), "reader_code" to data.mrId, "raw_record" to raw,
            )
            return report(minimal, listOf(issue(PayloadValidator.CAPTURE_CORRUPT, "record", "${e.javaClass.simpleName}: ${e.message}")), base, attempt, now)
        }

        val check = validator.checkIntake(record)
        val errors = check.errors + listOfNotNull(validator.checkSouthOnly(record))
        if (check.warnings.isNotEmpty()) {
            Log.i(TAG, "record=$recordId warnings: ${check.warnings.joinToString { it.field }}")
        }
        if (errors.isEmpty()) {
            Log.i(RESULT_TAG, "record=$recordId validation PASSED")
        } else {
            Log.i(RESULT_TAG, "record=$recordId validation FAILED (${errors.size} error(s)):")
            errors.forEach { Log.i(RESULT_TAG, "  ${it.code} field=${it.field}: ${it.message}") }
        }
        if (errors.isNotEmpty()) {
            Log.w(TAG, "record=$recordId breaks the contract: ${errors.joinToString { "${it.code}:${it.field}" }}")
            return report(record, errors, base, attempt, now)
        }

        if (BuildConfig.DEBUG) Log.d(TAG, "record=$recordId item=${intakeMapper.wireJson(record)}")
        var toSend = record
        if (intakeMapper.approximateSize(toSend) > ITEM_LIMIT) toSend = record - "raw_record"
        if (intakeMapper.approximateSize(toSend) > ITEM_LIMIT) {
            return report(record, listOf(issue(PayloadValidator.ITEM_TOO_LARGE, "record", "over 400 KB without raw_record")), base, attempt, now)
        }

        var result = writer.put(DynamoWriter.INTAKE_TABLE_SOUTH, intakeMapper.toAttributeValues(toSend))
        if (result is DynamoWriter.Result.TooLarge && toSend.containsKey("raw_record")) {
            Log.w(TAG, "record=$recordId too large, resending without raw_record")
            toSend = record - "raw_record"
            result = writer.put(DynamoWriter.INTAKE_TABLE_SOUTH, intakeMapper.toAttributeValues(toSend))
        }
        return when (result) {
            DynamoWriter.Result.Ok -> {
                save(OutboxReading.fromRecord(record, base.copy(
                    syncState = OutboxReading.STATE_SENT, meterRowId = data.id, sendAttempts = attempt,
                    lastAttemptAt = now, sentAt = now, lastErrorCode = null, lastErrorField = null,
                    lastErrorMessage = null, appVersion = BuildConfig.VERSION_NAME, updatedAt = now,
                )))
                Log.i(TAG, "record=$recordId SENT to ${DynamoWriter.INTAKE_TABLE_SOUTH} (attempt $attempt)")
                Outcome.Sent
            }
            is DynamoWriter.Result.TooLarge ->
                report(record, listOf(issue(PayloadValidator.ITEM_TOO_LARGE, "record", result.reason)), base, attempt, now)
            is DynamoWriter.Result.Rejected ->
                report(record, listOf(issue(PayloadValidator.AWS_WRITE_FAILED, "record", result.reason)), base, attempt, now)
            is DynamoWriter.Result.Retry -> {
                markWaiting(record, base, attempt, now, "RETRY", result.reason)
                Outcome.Retry(result.reason)
            }
            is DynamoWriter.Result.AuthProblem -> {
                markWaiting(record, base, attempt, now, "AUTH", result.reason)
                Log.e(TAG, "CRITICAL DynamoDB refused the keys; readings stay on the phone: ${result.reason}")
                Outcome.AuthProblem(result.reason)
            }
        }
    }

    /** Writes the reading to TrueReadFailedSouth. */
    private suspend fun report(
        record: Map<String, Any?>,
        errors: List<PayloadValidator.Issue>,
        base: OutboxReading,
        attempt: Int,
        now: Long,
    ): Outcome {
        val first = errors.first()
        val failed = FailedItemBuilder.build(record, errors, attempt, BuildConfig.VERSION_NAME, deviceId, now)
        validator.checkFailed(failed).errors.takeIf { it.isNotEmpty() }?.let {
            Log.e(TAG, "Failed item does not match the contract (bug): ${it.joinToString { e -> e.field }}")
        }
        var result = writer.put(DynamoWriter.FAILED_TABLE_SOUTH, failedMapper.toAttributeValues(failed))
        if (result is DynamoWriter.Result.TooLarge) {
            val smaller = LinkedHashMap(failed).apply { put("payload", record - "raw_record") }
            result = writer.put(DynamoWriter.FAILED_TABLE_SOUTH, failedMapper.toAttributeValues(smaller))
        }
        val failedId = failed["record_id"] as String
        val message = errors.joinToString("; ") { "${it.field}: ${it.message}" }.take(1800)
        return when (result) {
            DynamoWriter.Result.Ok -> {
                save(OutboxReading.fromRecord(record, base.copy(
                    syncState = OutboxReading.STATE_FAILED_REPORTED, sendAttempts = attempt, lastAttemptAt = now,
                    lastErrorCode = first.code, lastErrorField = first.field, lastErrorMessage = message,
                    failedRecordId = failedId, appVersion = BuildConfig.VERSION_NAME, updatedAt = now,
                )))
                Log.w(TAG, "record=${base.recordId} FAILED_REPORTED to ${DynamoWriter.FAILED_TABLE_SOUTH} as ${first.code} (${first.field}) id=$failedId")
                Outcome.FailedReported(first.code, first.field)
            }
            is DynamoWriter.Result.Retry -> {
                markWaiting(record, base, attempt, now, first.code, message); Outcome.Retry(result.reason)
            }
            is DynamoWriter.Result.AuthProblem -> {
                markWaiting(record, base, attempt, now, first.code, message)
                Log.e(TAG, "CRITICAL DynamoDB refused the keys; readings stay on the phone: ${result.reason}")
                Outcome.AuthProblem(result.reason)
            }
            is DynamoWriter.Result.TooLarge, is DynamoWriter.Result.Rejected -> {
                markWaiting(record, base, attempt, now, first.code, "$message | failed table: $result")
                Log.e(TAG, "record=${base.recordId} could not be written to either table; kept on the phone: $result")
                Outcome.NotReported(result.toString())
            }
        }
    }

    private suspend fun markWaiting(record: Map<String, Any?>, base: OutboxReading, attempt: Int, now: Long, code: String, message: String) {
        save(OutboxReading.fromRecord(record, base.copy(
            sendAttempts = attempt, lastAttemptAt = now, lastErrorCode = code,
            lastErrorMessage = message.take(1800), updatedAt = now,
        )).let {
            // A reading already confirmed stays confirmed (only its retry details change).
            if (base.syncState == OutboxReading.STATE_SENT) it.copy(syncState = OutboxReading.STATE_SENT) else it
        })
    }

    private suspend fun save(row: OutboxReading) {
        runCatching { outboxDao.upsert(row) }.onFailure { Log.e(TAG, "Could not update outbox row ${row.recordId}", it) }
    }

    private fun issue(code: String, field: String, message: String) = PayloadValidator.Issue(field, code, message)

    private companion object {
        const val TAG = "IntakeSync"
        /** `adb logcat -s DYNAMO_RESULT`: validation and where each reading went. */
        const val RESULT_TAG = "DYNAMO_RESULT"
        const val ITEM_LIMIT = 390_000
    }
}
