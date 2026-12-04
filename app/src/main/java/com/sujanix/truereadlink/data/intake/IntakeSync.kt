package com.sujanix.truereadlink.data.intake

import android.content.Context
import com.sujanix.truereadlink.utils.AppLog as Log
import com.sujanix.truereadlink.BuildConfig
import com.sujanix.truereadlink.data.local.dao.OutboxDao
import com.sujanix.truereadlink.data.local.entity.OutboxReading
import com.sujanix.truereadlink.data.model.MeterData
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Sends one prepared reading (OCR status worked out, photos confirmed in S3) to the backend's API
 * (8 Nov 2026; before, the phone wrote DynamoDB itself). When and how often it runs is still
 * decided by UserRepository.syncBulkData, unchanged.
 *
 *   build the T3 v2 record -> validate (same rules as validate_app_payload.py)
 *     passes -> POST north-intake.true-read.com/sync
 *     breaks a rule / refused by the API -> POST north-failed.true-read.com/sync with the error code
 *
 * A reading is done only once the API confirms it (SENT or FAILED_REPORTED). Network, server and
 * key problems leave it waiting on the phone for the next run, never dropped.
 */
@Singleton
class IntakeSync @Inject constructor(
    @ApplicationContext private val context: Context,
    private val outboxDao: OutboxDao,
    private val api: IntakeApi,
) {
    sealed class Outcome {
        object Sent : Outcome()
        data class FailedReported(val errorCode: String, val field: String) : Outcome()
        /** Network / server: stop this run, WorkManager retries with the usual backoff. */
        data class Retry(val reason: String) : Outcome()
        /** API key refused: stop this run; nothing can be sent until the key is fixed. */
        data class AuthProblem(val reason: String) : Outcome()
        /** Could not be sent anywhere this time (e.g. the failed API refused it); stays waiting. */
        data class NotReported(val reason: String) : Outcome()

        val isDone: Boolean get() = this is Sent || this is FailedReported
    }

    private val rules by lazy { ContractRules.fromAssets(context) }
    private val builder by lazy { IntakeRecordBuilder(rules) }
    private val validator by lazy { PayloadValidator(rules) }
    private val json by lazy { ApiJson(rules) }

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

    /** Logs the result of every send under INTAKE_RESULT; the send itself is [sendOnce]. */
    suspend fun send(data: MeterData): Outcome {
        Log.i(RESULT_TAG, "consumer=${data.consumerAcNo} upload started")
        val outcome = sendOnce(data)
        val line = when (outcome) {
            Outcome.Sent -> "SUCCESS -> intake API"
            is Outcome.FailedReported -> "FAILED -> failed API error=${outcome.errorCode} field=${outcome.field}"
            is Outcome.Retry -> "NOT SENT, kept on phone, will retry (${outcome.reason})"
            is Outcome.AuthProblem -> "NOT SENT, kept on phone: API key refused (${outcome.reason})"
            is Outcome.NotReported -> "NOT SENT, kept on phone: neither API accepted it (${outcome.reason})"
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

        val captured = existing?.let { IntakeRecordBuilder.Captured(it.meterType, it.kvahOcrStatus, it.createdAt) }
        val record: Map<String, Any?> = try {
            builder.build(data, captured, now)
        } catch (e: Exception) {
            Log.e(TAG, "Cannot assemble the record for ${data.consumerAcNo}", e)
            val minimal = linkedMapOf<String, Any?>(
                "consumer_account_no" to data.consumerAcNo, "section_code" to data.section,
                "discom" to data.descom.trim().uppercase(), "reader_code" to data.mrId,
            )
            return report(minimal, listOf(issue(PayloadValidator.CAPTURE_CORRUPT, "record", "${e.javaClass.simpleName}: ${e.message}")), base, attempt, now)
        }

        val check = validator.checkIntake(record)
        val errors = check.errors + listOfNotNull(validator.checkNorthOnly(record))
        // "raw_record absent" is expected from contract v2 on: not worth a log line.
        val warnings = check.warnings.filter { it.field != "raw_record" }
        if (warnings.isNotEmpty()) Log.i(TAG, "record=$recordId warnings: ${warnings.joinToString { it.field }}")
        if (errors.isEmpty()) {
            Log.i(RESULT_TAG, "record=$recordId validation PASSED")
        } else {
            Log.i(RESULT_TAG, "record=$recordId validation FAILED (${errors.size} error(s)):")
            errors.forEach { Log.i(RESULT_TAG, "  ${it.code} field=${it.field}: ${it.message}") }
            return report(record, errors, base, attempt, now)
        }

        // Debug builds only: `adb shell run-as com.sujanix.truereadlink touch files/debug_send_next_to_failed`
        // sends the next reading to the failed API, to test the failed body end to end (8 Nov 2026).
        if (BuildConfig.DEBUG && takeTestFailedSwitch()) {
            Log.w(RESULT_TAG, "record=$recordId TEST: debug switch set, sending this reading to the failed API")
            return report(record, listOf(issue(TEST_FAILED_RECORD, "record",
                "Test record from a debug build (TrueReadLink ${BuildConfig.VERSION_NAME}), not a real error")), base, attempt, now)
        }

        val body = json.body(listOf(record))
        if (BuildConfig.DEBUG) Log.d(TAG, "record=$recordId body=$body")
        if (body.length > BODY_LIMIT) {
            return report(record, listOf(issue(PayloadValidator.ITEM_TOO_LARGE, "record", "${body.length} bytes is over the queue limit")), base, attempt, now)
        }

        return when (val result = api.post(IntakeApi.INTAKE_URL, body)) {
            is IntakeApi.Result.Ok -> {
                save(OutboxReading.fromRecord(record, base.copy(
                    syncState = OutboxReading.STATE_SENT, meterRowId = data.id, sendAttempts = attempt,
                    lastAttemptAt = now, sentAt = now, lastErrorCode = null, lastErrorField = null,
                    lastErrorMessage = null, appVersion = BuildConfig.VERSION_NAME, updatedAt = now,
                )))
                Log.i(RESULT_TAG, "record=$recordId SENT to the intake API (attempt $attempt) MessageId=${result.messageId}")
                Outcome.Sent
            }
            is IntakeApi.Result.Rejected ->
                report(record, listOf(issue(PayloadValidator.API_REJECTED, "record", result.reason)), base, attempt, now)
            is IntakeApi.Result.Retry -> {
                markWaiting(record, base, attempt, now, "RETRY", result.reason)
                Outcome.Retry(result.reason)
            }
            is IntakeApi.Result.AuthProblem -> {
                markWaiting(record, base, attempt, now, "AUTH", result.reason)
                Log.e(TAG, "CRITICAL the intake API refused the key; readings stay on the phone: ${result.reason}")
                Outcome.AuthProblem(result.reason)
            }
        }
    }

    /** Sends the reading to the failed API with its error(s). */
    private suspend fun report(
        record: Map<String, Any?>,
        errors: List<PayloadValidator.Issue>,
        base: OutboxReading,
        attempt: Int,
        now: Long,
    ): Outcome {
        val first = errors.first()
        val failed = FailedItemBuilder.build(record, errors, now)
        validator.checkFailed(failed).errors.takeIf { it.isNotEmpty() }?.let {
            Log.e(TAG, "Failed record does not match the contract (bug): ${it.joinToString { e -> e.field }}")
        }
        val failedId = failed["record_id"] as String
        val message = errors.joinToString("; ") { "${it.field}: ${it.message}" }.take(1800)
        val body = json.failedBody(listOf(failed))
        if (BuildConfig.DEBUG) Log.d(TAG, "record=${base.recordId} failed body=$body")
        return when (val result = api.post(IntakeApi.FAILED_URL, body)) {
            is IntakeApi.Result.Ok -> {
                save(OutboxReading.fromRecord(record, base.copy(
                    syncState = OutboxReading.STATE_FAILED_REPORTED, sendAttempts = attempt, lastAttemptAt = now,
                    lastErrorCode = first.code, lastErrorField = first.field, lastErrorMessage = message,
                    failedRecordId = failedId, appVersion = BuildConfig.VERSION_NAME, updatedAt = now,
                )))
                Log.w(RESULT_TAG, "record=${base.recordId} FAILED_REPORTED to the failed API as ${first.code} (${first.field}) id=$failedId MessageId=${result.messageId}")
                Outcome.FailedReported(first.code, first.field)
            }
            is IntakeApi.Result.Retry -> {
                markWaiting(record, base, attempt, now, first.code, message); Outcome.Retry(result.reason)
            }
            is IntakeApi.Result.AuthProblem -> {
                markWaiting(record, base, attempt, now, first.code, message)
                Log.e(TAG, "CRITICAL the failed API refused the key; readings stay on the phone: ${result.reason}")
                Outcome.AuthProblem(result.reason)
            }
            is IntakeApi.Result.Rejected -> {
                markWaiting(record, base, attempt, now, first.code, "$message | failed API: ${result.reason}")
                Log.e(TAG, "record=${base.recordId} could not be sent to either API; kept on the phone: ${result.reason}")
                Outcome.NotReported(result.reason)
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

    /** True once per file: the switch is removed as it is used, so only one reading goes. */
    private fun takeTestFailedSwitch(): Boolean =
        runCatching { File(context.filesDir, TEST_FAILED_SWITCH).let { it.exists() && it.delete() } }.getOrDefault(false)

    private companion object {
        const val TAG = "IntakeSync"
        /** `adb logcat -s INTAKE_RESULT`: validation and where each reading went. */
        const val RESULT_TAG = "INTAKE_RESULT"
        /** The backend's queue takes up to 256 KB per message; one reading is about 4 KB. */
        const val BODY_LIMIT = 240_000
        const val TEST_FAILED_SWITCH = "debug_send_next_to_failed"
        const val TEST_FAILED_RECORD = "TEST_FAILED_RECORD"
    }
}
