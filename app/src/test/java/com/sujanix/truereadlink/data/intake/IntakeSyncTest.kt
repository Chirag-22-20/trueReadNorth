package com.sujanix.truereadlink.data.intake

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.sujanix.truereadlink.data.intake.IntakeTestData.digital
import com.sujanix.truereadlink.data.local.dao.OutboxDao
import com.sujanix.truereadlink.data.local.entity.OutboxReading
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The upload path end to end, with the API replaced by a fake: which URL a reading goes to, the
 * body sent, what the outbox row says afterwards, and that nothing is ever dropped. Uses the
 * contract file the app ships (assets) and the real record builder, validator and body builder.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class) // plain Application: no Firebase/WorkManager start-up
class IntakeSyncTest {

    /** Answers each post() with the next queued result (Ok when the queue is empty) and records it. */
    private class FakeApi(vararg results: IntakeApi.Result) : IntakeApi() {
        private val queue = ArrayDeque(results.toList())
        val calls = mutableListOf<Pair<String, String>>()
        val urls get() = calls.map { it.first }
        fun record(i: Int = 0): JsonObject =
            JsonParser.parseString(calls[i].second).asJsonObject.getAsJsonArray("records").single().asJsonObject
        override suspend fun post(url: String, body: String): Result {
            calls += url to body
            return queue.removeFirstOrNull() ?: Result.Ok("m-${calls.size}")
        }
    }

    private class FakeOutboxDao : OutboxDao {
        val rows = linkedMapOf<String, OutboxReading>()
        override suspend fun upsert(row: OutboxReading) { rows[row.recordId] = row }
        override suspend fun get(recordId: String): OutboxReading? = rows[recordId]
        override suspend fun countInState(state: String): Int = rows.values.count { it.syncState == state }
        override suspend fun deleteSentOlderThan(cutoff: Long): Int {
            val old = rows.values.filter { it.syncState == OutboxReading.STATE_SENT && it.updatedAt < cutoff }
            old.forEach { rows.remove(it.recordId) }
            return old.size
        }
    }

    private val context: Application = ApplicationProvider.getApplicationContext()
    private val dao = FakeOutboxDao()

    private fun sync(api: FakeApi) = IntakeSync(context, dao, api)

    private fun onlyRow() = dao.rows.values.single()

    @Test
    fun validReadingIsPostedToTheIntakeApiAndMarkedSent() = runBlocking {
        val api = FakeApi()
        val outcome = sync(api).send(digital())
        assertEquals(IntakeSync.Outcome.Sent, outcome)
        assertTrue(outcome.isDone)
        assertEquals(listOf(IntakeApi.INTAKE_URL), api.urls)
        val r = api.record()
        assertEquals("NBPDCL", r.get("discom").asString)
        assertEquals("12523", r.get("consumer_account_no").asString)
        assertTrue(r.get("kwh_reading").asJsonPrimitive.isNumber)
        assertEquals(68, r.size()) // +reader_name (4 Dec 2026)
        assertEquals(OutboxReading.STATE_SENT, onlyRow().syncState)
        assertEquals(1, onlyRow().sendAttempts)
    }

    @Test
    fun aReadingThatBreaksTheContractGoesOnlyToTheFailedApi() = runBlocking {
        // kWh display captured on the PF screen (seen on 23 Oct).
        val api = FakeApi()
        val outcome = sync(api).send(digital().copy(pfManualReading = "6507"))
        assertTrue(outcome is IntakeSync.Outcome.FailedReported)
        assertEquals(PayloadValidator.VALUE_OUT_OF_RANGE, (outcome as IntakeSync.Outcome.FailedReported).errorCode)
        assertTrue(outcome.isDone) // reported with its error code: done, nothing lost
        assertEquals(listOf(IntakeApi.FAILED_URL), api.urls)
        val failed = api.record()
        assertEquals("pf_reading", failed.get("error_field").asString)
        assertEquals("app", failed.get("stage").asString)
        assertEquals("6507", failed.getAsJsonObject("payload").get("pf_reading").toString())
        assertEquals(OutboxReading.STATE_FAILED_REPORTED, onlyRow().syncState)
    }

    @Test
    fun serverErrorKeepsTheReadingWaitingAndTheNextRunSendsIt() = runBlocking {
        val first = sync(FakeApi(IntakeApi.Result.Retry("HTTP 500: Internal Server Error"))).send(digital())
        assertTrue(first is IntakeSync.Outcome.Retry)
        assertFalse(first.isDone)
        assertEquals(OutboxReading.STATE_SAVED, onlyRow().syncState)
        assertEquals("RETRY", onlyRow().lastErrorCode)

        val api = FakeApi()
        assertEquals(IntakeSync.Outcome.Sent, sync(api).send(digital()))
        assertEquals(listOf(IntakeApi.INTAKE_URL), api.urls)
        assertEquals(2, onlyRow().sendAttempts)
        assertEquals(1, dao.rows.size) // resend updates the same row, no duplicate
    }

    @Test
    fun refusedKeyStopsWithoutSendingToTheFailedApi() = runBlocking {
        val api = FakeApi(IntakeApi.Result.AuthProblem("HTTP 403: Forbidden"))
        val outcome = sync(api).send(digital())
        assertTrue(outcome is IntakeSync.Outcome.AuthProblem)
        assertFalse(outcome.isDone)
        assertEquals(listOf(IntakeApi.INTAKE_URL), api.urls)
        assertEquals(OutboxReading.STATE_SAVED, onlyRow().syncState)
    }

    @Test
    fun aReadingTheIntakeApiRejectsIsReportedToTheFailedApi() = runBlocking {
        val api = FakeApi(IntakeApi.Result.Rejected("HTTP 400: Bad Request"))
        val outcome = sync(api).send(digital())
        assertTrue(outcome is IntakeSync.Outcome.FailedReported)
        assertEquals(PayloadValidator.API_REJECTED, (outcome as IntakeSync.Outcome.FailedReported).errorCode)
        assertEquals(listOf(IntakeApi.INTAKE_URL, IntakeApi.FAILED_URL), api.urls)
    }

    @Test
    fun whenBothApisRefuseTheReadingStaysOnThePhone() = runBlocking {
        val api = FakeApi(IntakeApi.Result.Rejected("HTTP 400"), IntakeApi.Result.Rejected("HTTP 404"))
        val outcome = sync(api).send(digital())
        assertTrue(outcome is IntakeSync.Outcome.NotReported)
        assertFalse(outcome.isDone)
        assertEquals(OutboxReading.STATE_SAVED, onlyRow().syncState)
    }

    @Test
    fun aReadingAlreadyConfirmedStaysConfirmedAfterALaterRetry() = runBlocking {
        assertEquals(IntakeSync.Outcome.Sent, sync(FakeApi()).send(digital()))
        sync(FakeApi(IntakeApi.Result.Retry("timeout"))).send(digital())
        assertEquals(OutboxReading.STATE_SENT, onlyRow().syncState)
    }

    @Test
    fun meterTypeSavedAtSubmitIsSentEvenAfterTheBillingMergeOverwritesIt() = runBlocking {
        val api = FakeApi()
        val s = sync(api)
        s.captureAtSubmit(digital())
        // The billing merge reuses BA_Bill_DATE / BA_PreviousReadingStatus for billing values.
        s.send(digital().copy(BA_Bill_DATE = "2026-10-01", BA_PreviousReadingStatus = "OK"))
        assertEquals("digital", api.record().get("meter_type").asString)
    }
}
