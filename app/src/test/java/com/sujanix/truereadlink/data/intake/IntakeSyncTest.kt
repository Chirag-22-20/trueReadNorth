package com.sujanix.truereadlink.data.intake

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.amazonaws.services.dynamodbv2.model.AttributeValue
import com.sujanix.truereadlink.data.local.dao.OutboxDao
import com.sujanix.truereadlink.data.local.entity.OutboxReading
import com.sujanix.truereadlink.data.model.MeterData
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.ZonedDateTime

/**
 * The upload path end to end, with DynamoDB replaced by a fake: which table a reading goes to,
 * what the outbox row says afterwards, and that nothing is ever dropped. Uses the contract file
 * the app ships (assets) and the real record builder and validator.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class) // plain Application: no Firebase/WorkManager start-up
class IntakeSyncTest {

    /** Answers each put() with the next queued result (Ok when the queue is empty) and records the table. */
    private class FakeWriter(vararg results: DynamoWriter.Result) : DynamoWriter() {
        private val queue = ArrayDeque(results.toList())
        val calls = mutableListOf<Pair<String, Map<String, AttributeValue>>>()
        val tables get() = calls.map { it.first }
        override suspend fun put(table: String, item: Map<String, AttributeValue>): Result {
            calls += table to item
            return queue.removeFirstOrNull() ?: Result.Ok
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

    private fun sync(writer: FakeWriter) = IntakeSync(context, dao, writer)

    private fun millis(iso: String) = ZonedDateTime.parse(iso).toInstant().toEpochMilli()

    /** A valid South digital reading, as the Summary screen saves it (same as IntakeRecordBuilderTest). */
    private fun digital() = MeterData(
        id = 7, descom = "SBPDCL", zone = "Patna", circle = "Patna East", division = "Kankarbagh",
        subDivision = "Kankarbagh 1", subDivisionCode = "5301", section = "5301", areaCode = "A1",
        billingAgencyName = "Sujanix", billingAgencyType = "MR", mrId = "MR123", mrPhone = "9876543210",
        consumerAcNo = "12523", consumerName = "Test Consumer", tariffCategory = "DS-II", meterNo = "MTR0001",
        meterPhase = "1", preReading = "6000", prevReadingDate = "20-08-2026",
        readingDate = millis("2026-10-23T13:02:30+05:30").toString(),
        latitude = "25.594095", longitude = "85.137566", presentMeterStatus = "Ok", abnormality = "Everything is Ok",
        mrRemark = "rmk", ocrKwhStatus = "Passed", ocrKwhReading = "6350", kwhManualReading = "6350",
        kwhImage = "https://sujanix.s3.amazonaws.com/meter-images/October-2026/5301/kwh.jpg",
        ocrMdStatus = "Passed", ocrMdReading = "7.04", mdManualReading = "7.41",
        mdImage = "https://sujanix.s3.amazonaws.com/meter-images/October-2026/5301/md.jpg",
        ocrPfStatus = "Passed", presentPf = "0.95", pfManualReading = "0.95",
        pfImage = "https://sujanix.s3.amazonaws.com/meter-images/October-2026/5301/pf.jpg",
        BA_AgencyID = "AG01", BA_Bill_DATE = "digital", BA_PreviousReadingStatus = "Passed",
        Kvah_Reading = "3827", manualKvah = "3827",
        Kvah_Image = "https://sujanix.s3.amazonaws.com/meter-images/October-2026/5301/kvah.jpg",
        calculatedKva = "7.41", calculatedKvah = "", isSpoof = false,
    )

    private fun onlyRow() = dao.rows.values.single()

    @Test
    fun validReadingIsWrittenToTheIntakeTableAndMarkedSent() = runBlocking {
        val writer = FakeWriter()
        val outcome = sync(writer).send(digital())
        assertEquals(IntakeSync.Outcome.Sent, outcome)
        assertTrue(outcome.isDone)
        assertEquals(listOf(DynamoWriter.INTAKE_TABLE_SOUTH), writer.tables)
        val item = writer.calls.single().second
        assertEquals("SBPDCL", item["discom"]?.s)
        assertEquals("12523", item["consumer_account_no"]?.s)
        assertEquals(OutboxReading.STATE_SENT, onlyRow().syncState)
        assertEquals(1, onlyRow().sendAttempts)
    }

    @Test
    fun aReadingThatBreaksTheContractGoesOnlyToTheFailedTable() = runBlocking {
        // kWh display captured on the PF screen (seen on 23 Oct).
        val writer = FakeWriter()
        val outcome = sync(writer).send(digital().copy(pfManualReading = "6507"))
        assertTrue(outcome is IntakeSync.Outcome.FailedReported)
        assertEquals(PayloadValidator.VALUE_OUT_OF_RANGE, (outcome as IntakeSync.Outcome.FailedReported).errorCode)
        assertTrue(outcome.isDone) // reported with its error code: done, nothing lost
        assertEquals(listOf(DynamoWriter.FAILED_TABLE_SOUTH), writer.tables)
        assertEquals(OutboxReading.STATE_FAILED_REPORTED, onlyRow().syncState)
    }

    @Test
    fun noNetworkKeepsTheReadingWaitingAndTheNextRunSendsIt() = runBlocking {
        val first = sync(FakeWriter(DynamoWriter.Result.Retry("timeout"))).send(digital())
        assertTrue(first is IntakeSync.Outcome.Retry)
        assertFalse(first.isDone)
        assertEquals(OutboxReading.STATE_SAVED, onlyRow().syncState)
        assertEquals("RETRY", onlyRow().lastErrorCode)

        val writer = FakeWriter()
        assertEquals(IntakeSync.Outcome.Sent, sync(writer).send(digital()))
        assertEquals(listOf(DynamoWriter.INTAKE_TABLE_SOUTH), writer.tables)
        assertEquals(2, onlyRow().sendAttempts)
        assertEquals(1, dao.rows.size) // resend updates the same row, no duplicate
    }

    @Test
    fun refusedKeysStopWithoutWritingToTheFailedTable() = runBlocking {
        val writer = FakeWriter(DynamoWriter.Result.AuthProblem("AccessDeniedException"))
        val outcome = sync(writer).send(digital())
        assertTrue(outcome is IntakeSync.Outcome.AuthProblem)
        assertFalse(outcome.isDone)
        assertEquals(listOf(DynamoWriter.INTAKE_TABLE_SOUTH), writer.tables)
        assertEquals(OutboxReading.STATE_SAVED, onlyRow().syncState)
    }

    @Test
    fun aReadingTheIntakeTableRejectsIsReportedToTheFailedTable() = runBlocking {
        val writer = FakeWriter(DynamoWriter.Result.Rejected("ValidationException"))
        val outcome = sync(writer).send(digital())
        assertTrue(outcome is IntakeSync.Outcome.FailedReported)
        assertEquals(PayloadValidator.AWS_WRITE_FAILED, (outcome as IntakeSync.Outcome.FailedReported).errorCode)
        assertEquals(listOf(DynamoWriter.INTAKE_TABLE_SOUTH, DynamoWriter.FAILED_TABLE_SOUTH), writer.tables)
    }

    @Test
    fun whenBothTablesRefuseTheReadingStaysOnThePhone() = runBlocking {
        val writer = FakeWriter(DynamoWriter.Result.Rejected("ValidationException"), DynamoWriter.Result.Rejected("ResourceNotFound"))
        val outcome = sync(writer).send(digital())
        assertTrue(outcome is IntakeSync.Outcome.NotReported)
        assertFalse(outcome.isDone)
        assertEquals(OutboxReading.STATE_SAVED, onlyRow().syncState)
    }

    @Test
    fun aReadingAlreadyConfirmedStaysConfirmedAfterALaterRetry() = runBlocking {
        assertEquals(IntakeSync.Outcome.Sent, sync(FakeWriter()).send(digital()))
        sync(FakeWriter(DynamoWriter.Result.Retry("timeout"))).send(digital())
        assertEquals(OutboxReading.STATE_SENT, onlyRow().syncState)
    }

    @Test
    fun meterTypeSavedAtSubmitIsSentEvenAfterTheBillingMergeOverwritesIt() = runBlocking {
        val writer = FakeWriter()
        val s = sync(writer)
        s.captureAtSubmit(digital())
        // The billing merge reuses BA_Bill_DATE / BA_PreviousReadingStatus for billing values.
        s.send(digital().copy(BA_Bill_DATE = "2026-10-01", BA_PreviousReadingStatus = "OK"))
        assertEquals("digital", writer.calls.single().second["meter_type"]?.s)
    }
}
