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
 * The DynamoDB success / failed cases of the manual test list, one test each, so the expected
 * result written in the list is the one the app really gives (TrueReadIntakeSouth on success,
 * TrueReadFailedSouth with the error code on a broken rule, kept on the phone when offline).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class ManualValidationCasesTest {

    private class FakeWriter(vararg results: DynamoWriter.Result) : DynamoWriter() {
        private val queue = ArrayDeque(results.toList())
        val tables = mutableListOf<String>()
        override suspend fun put(table: String, item: Map<String, AttributeValue>): Result {
            tables += table
            return queue.removeFirstOrNull() ?: Result.Ok
        }
    }

    private class FakeOutboxDao : OutboxDao {
        val rows = linkedMapOf<String, OutboxReading>()
        override suspend fun upsert(row: OutboxReading) { rows[row.recordId] = row }
        override suspend fun get(recordId: String): OutboxReading? = rows[recordId]
        override suspend fun countInState(state: String): Int = rows.values.count { it.syncState == state }
        override suspend fun deleteSentOlderThan(cutoff: Long): Int = 0
    }

    private val context: Application = ApplicationProvider.getApplicationContext()

    private fun millis(iso: String) = ZonedDateTime.parse(iso).toInstant().toEpochMilli()

    /** A valid South reading as Summary saves it. */
    private fun ok() = MeterData(
        id = 7, descom = "SBPDCL", zone = "Patna", circle = "Patna East", division = "Kankarbagh",
        subDivision = "Kankarbagh 1", subDivisionCode = "5301", section = "5301", areaCode = "A1",
        billingAgencyName = "Sujanix", billingAgencyType = "MR", mrId = "123", mrPhone = "9876543210",
        consumerAcNo = "2151", consumerName = "Ram Kumar", tariffCategory = "DS-I (D)", meterNo = "M1001",
        meterPhase = "1", preReading = "10452", prevReadingDate = "20-09-2026",
        readingDate = millis("2026-10-29T11:02:30+05:30").toString(),
        latitude = "25.594095", longitude = "85.137566", presentMeterStatus = "Ok", abnormality = "Everything is Ok",
        mrRemark = "", ocrKwhStatus = "Passed", ocrKwhReading = "10600", kwhManualReading = "10600",
        kwhImage = "https://sujanix.s3.amazonaws.com/meter-images/October-2026/5301/kwh.jpg",
        ocrMdStatus = "Passed", ocrMdReading = "2.4", mdManualReading = "2.4",
        ocrPfStatus = "Passed", presentPf = "0.92", pfManualReading = "0.92",
        BA_Bill_DATE = "digital", isSpoof = false,
    )

    private fun send(data: MeterData, writer: FakeWriter = FakeWriter()): Pair<IntakeSync.Outcome, FakeWriter> =
        runBlocking { IntakeSync(context, FakeOutboxDao(), writer).send(data) to writer }

    private fun assertFailed(data: MeterData, code: String, field: String) {
        val (outcome, writer) = send(data)
        assertTrue("expected FAILED, got $outcome", outcome is IntakeSync.Outcome.FailedReported)
        outcome as IntakeSync.Outcome.FailedReported
        assertEquals(code, outcome.errorCode)
        assertEquals(field, outcome.field)
        assertEquals(listOf(DynamoWriter.FAILED_TABLE_SOUTH), writer.tables)
    }

    private fun assertSuccess(data: MeterData) {
        val (outcome, writer) = send(data)
        assertEquals(IntakeSync.Outcome.Sent, outcome)
        assertEquals(listOf(DynamoWriter.INTAKE_TABLE_SOUTH), writer.tables)
    }

    // ---- success

    @Test fun okReadingGoesToIntake() = assertSuccess(ok())

    @Test fun editedReadingGoesToIntake() = assertSuccess(ok().copy(kwhManualReading = "10650", ocrKwhStatus = "Failed"))

    @Test fun doorLockedGoesToIntake() = assertSuccess(
        ok().copy(
            presentMeterStatus = "Door Locked", abnormality = "Door Locked",
            ocrKwhStatus = "", ocrKwhReading = "", kwhManualReading = "", ocrMdReading = "", mdManualReading = "",
            presentPf = "", pfManualReading = "", ocrMdStatus = "", ocrPfStatus = "",
        )
    )

    @Test fun meterDefectiveGoesToIntake() = assertSuccess(
        ok().copy(
            presentMeterStatus = "Meter Defective", abnormality = "Broken",
            ocrKwhStatus = "", ocrKwhReading = "", kwhManualReading = "", ocrMdReading = "", mdManualReading = "",
            presentPf = "", pfManualReading = "",
        )
    )

    @Test fun calculatedKvaAndKvahGoToIntake() = assertSuccess(
        ok().copy(Kvah_Reading = "10600", manualKvah = "11200", calculatedKvah = "11200", calculatedKva = "2.66")
    )

    @Test fun nullSentinelNameIsSentAsNullNotFailed() = assertSuccess(ok().copy(consumerName = "NA", meterNo = "null"))

    // ---- failed (TrueReadFailedSouth)

    @Test fun noBoardCodeFails() = assertFailed(ok().copy(descom = "N/A"), PayloadValidator.MISSING_FIELD, "discom")

    @Test fun northDiscomFails() = assertFailed(ok().copy(descom = "NBPDCL"), PayloadValidator.UNKNOWN_DISCOM, "discom")

    @Test fun noSectionCodeFails() = assertFailed(ok().copy(section = ""), PayloadValidator.MISSING_FIELD, "section_code")

    @Test fun noConsumerNoFails() = assertFailed(ok().copy(consumerAcNo = ""), PayloadValidator.MISSING_FIELD, "consumer_account_no")

    @Test fun consumerNoOver20CharsFails() =
        assertFailed(ok().copy(consumerAcNo = "123456789012345678901"), PayloadValidator.FIELD_TOO_LONG, "consumer_account_no")

    @Test fun consumerNameOver100CharsFails() =
        assertFailed(ok().copy(consumerName = "A".repeat(101)), PayloadValidator.FIELD_TOO_LONG, "consumer_name")

    @Test fun categoryOver30CharsFails() =
        assertFailed(ok().copy(tariffCategory = "C".repeat(31)), PayloadValidator.FIELD_TOO_LONG, "tariff_category")

    @Test fun meterNoOver30CharsFails() =
        assertFailed(ok().copy(meterNo = "M".repeat(31)), PayloadValidator.FIELD_TOO_LONG, "meter_serial_no")

    @Test fun remarkOver255CharsFails() =
        assertFailed(ok().copy(mrRemark = "r".repeat(256)), PayloadValidator.FIELD_TOO_LONG, "reader_remark")

    @Test fun pf10OrMoreFails() = assertFailed(ok().copy(pfManualReading = "10"), PayloadValidator.VALUE_OUT_OF_RANGE, "pf_reading")

    @Test fun previousReadingNotANumberFails() =
        assertFailed(ok().copy(preReading = "12a"), PayloadValidator.INVALID_READING, "previous_reading")

    @Test fun previousReadingTooBigFails() =
        assertFailed(ok().copy(preReading = "12345678901"), PayloadValidator.VALUE_OUT_OF_RANGE, "previous_reading")

    @Test fun badPreviousReadingDateFails() =
        assertFailed(ok().copy(prevReadingDate = "31-02-2026"), PayloadValidator.INVALID_DATE, "previous_read_date")

    // ---- not sent, kept on the phone

    @Test fun noInternetKeepsItOnThePhone() {
        val (outcome, _) = send(ok(), FakeWriter(DynamoWriter.Result.Retry("io: Unable to resolve host")))
        assertTrue(outcome is IntakeSync.Outcome.Retry)
        assertFalse(outcome.isDone)
    }

    @Test fun refusedKeysKeepItOnThePhone() {
        val (outcome, _) = send(ok(), FakeWriter(DynamoWriter.Result.AuthProblem("UnrecognizedClientException (400)")))
        assertTrue(outcome is IntakeSync.Outcome.AuthProblem)
        assertFalse(outcome.isDone)
    }
}
