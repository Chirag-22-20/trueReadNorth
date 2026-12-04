package com.sujanix.truereadlink.data.intake

import com.sujanix.truereadlink.data.intake.IntakeTestData.digital
import com.sujanix.truereadlink.data.intake.IntakeTestData.millis
import com.sujanix.truereadlink.data.model.MeterData
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.TimeZone

/**
 * The contract v2 record built from a saved reading (8 Nov 2026): values copied unchanged, only
 * their format normalised, and every valid reading passes the validator (proven equal to the
 * backend's script by ContractParityTest). The JSON body itself is checked by BackendSampleTest.
 */
class IntakeRecordBuilderTest {

    private val rules = IntakeTestSupport.rules
    private val builder = IntakeRecordBuilder(rules)
    private val validator = PayloadValidator(rules)
    private val originalZone = TimeZone.getDefault()

    @After fun restoreZone() = TimeZone.setDefault(originalZone)

    private val now = millis("2026-10-23T13:10:00+05:30")

    private fun build(d: MeterData, captured: IntakeRecordBuilder.Captured? = null) = builder.build(d, captured, now)

    private fun assertLands(record: Map<String, Any?>) {
        val r = validator.checkIntake(record)
        assertTrue("errors: ${r.errors}", r.ok)
        assertEquals(null, validator.checkNorthOnly(record))
    }

    @Test
    fun digitalReadingLandsWithValuesUnchanged() {
        val r = build(digital())
        assertLands(r)
        assertEquals(rules.fields.keys.toList(), r.keys.toList())
        assertEquals(68, r.size) // +reader_name (4 Dec 2026)
        assertEquals("NBPDCL#12523#5301#2026-10-01", r["record_id"])
        assertEquals("PENDING", r["status"])
        assertEquals("2026-10-23T13:02:30+05:30", r["read_at"])
        assertEquals(r["read_at"], r["pending_at"])
        assertEquals("2026-10-23", r["reading_date"])
        assertEquals("2026-10-01", r["billing_month"])
        assertEquals("2026-08-20", r["previous_read_date"])
        assertEquals(IntakeRecordBuilder.isoTimestamp(now), r["synced_at"])
        assertEquals("6350", r["kwh_reading"]); assertEquals("6350", r["kwh_ocr_reading"])
        assertEquals("7.04", r["md_reading"]); assertEquals("7.04", r["md_ocr_reading"])
        assertEquals("7.41", r["calculated_kva"])
        assertEquals("0.95", r["pf_reading"]); assertEquals("3827", r["kvah_reading"])
        assertEquals("Passed", r["kvah_ocr_status"])
        assertEquals("digital", r["meter_type"])
        assertEquals("1", r["meter_multiplication_factor"])
        assertEquals("7.2.17 NB", r["ai_model_version"])
        assertEquals("KWH Local Reading", r["reader_remark"])
        assertEquals("YES", r["kwh_img_check_code"])
        assertEquals("kwh", r["kwh_parameter_type"])
        assertEquals(false, r["is_spoofed"])
        // Not edited: no change details.
        for (f in listOf("change_type", "overridden_ocr_reading", "overridden_ocr_status_code",
            "overridden_ocr_exception_code", "changed_by", "calculated_kvah", "ekwh_reading", "ekwh_img_key")) {
            assertTrue("$f present", r.containsKey(f)); assertNull(f, r[f])
        }
        // Removed in contract v2.
        for (f in listOf("raw_record", "source", "attempts", "status_discom", "received_at")) assertFalse(f, r.containsKey(f))
    }

    @Test
    fun mdReadingIsTheMdTheReaderConfirmed() {
        // OCR 9856 (the kWh register on the MD photo), the reader typed 2.45; calculated kVA kept apart.
        val r = build(digital().copy(ocrMdReading = "9856", mdReaderReading = "2.45", mdManualReading = "2.72", calculatedKva = "2.72"))
        assertEquals("2.45", r["md_reading"])
        assertEquals("9856", r["md_ocr_reading"])
        assertEquals("2.72", r["calculated_kva"])
    }

    @Test
    fun readingSavedBeforeThisBuildKeepsTheOcrMd() {
        assertEquals("7.04", build(digital().copy(mdReaderReading = ""))["md_reading"])
    }

    @Test
    fun editedKwhCarriesWhatOcrSaidBeforeTheEdit() {
        val r = build(digital().copy(ocrKwhReading = "13001", kwhManualReading = "13007",
            ocrKwhStatus = "Failed", kwhOcrException = "Incorrect Reading"))
        assertLands(r)
        assertEquals("13007", r["kwh_reading"]); assertEquals("13001", r["kwh_ocr_reading"])
        assertEquals("Failed", r["kwh_ocr_status_code"]); assertEquals("Incorrect Reading", r["kwh_ocr_exception_code"])
        assertEquals("1", r["change_type"])
        assertEquals("13001", r["overridden_ocr_reading"])
        assertEquals("Passed", r["overridden_ocr_status_code"])
        // No exception before the edit: sent empty since 2 Dec 2026 (blank = NULL in the contract).
        assertEquals(null, r["overridden_ocr_exception_code"])
        assertEquals("MR123", r["changed_by"])
    }

    /** 4 Dec 2026: METER_READER_NAME goes out as reader_name, right after reader; at most 100 characters. */
    @Test
    fun readerNameIsSent() {
        val r = build(digital().copy(readerName = " SUSHIL KUMAR "))
        assertLands(r)
        assertEquals("SUSHIL KUMAR", r["reader_name"])
        val keys = r.keys.toList()
        assertEquals(keys.indexOf("reader") + 1, keys.indexOf("reader_name"))
        assertEquals(null, build(digital().copy(readerName = ""))["reader_name"])
        val long = build(digital().copy(readerName = "A".repeat(150)))
        assertLands(long)
        assertEquals(100, (long["reader_name"] as String).length)
    }

    /** 2 Dec 2026: "No Exception Found" is never sent; other exceptions are sent as they are. */
    @Test
    fun noExceptionFoundIsSentEmpty() {
        val r = build(digital().copy(kwhOcrException = "No Exception Found", mdOcrException = "No Exception Found",
            pfOcrException = "Meter Dirty"))
        assertLands(r)
        assertEquals(null, r["kwh_ocr_exception_code"])
        assertEquals(null, r["md_ocr_exception_code"])
        assertEquals("Meter Dirty", r["pf_ocr_exception_code"])
    }

    @Test
    fun editedSpoofedPhotoWasImageSpoofedBeforeTheEdit() {
        val r = build(digital().copy(ocrKwhReading = "13001", kwhManualReading = "13007", isSpoof = true))
        assertEquals("Image Spoofed", r["overridden_ocr_exception_code"])
    }

    @Test
    fun sameValueWrittenDifferentlyIsNotAnEdit() {
        assertNull(build(digital().copy(ocrKwhReading = "06350", kwhManualReading = "6350"))["change_type"])
        assertNull(build(digital().copy(ocrKwhReading = "Not Found", kwhManualReading = "6350"))["change_type"])
        assertNull(build(digital().copy(ocrKwhReading = "", kwhManualReading = ""))["change_type"])
    }

    @Test
    fun readerRemarkSourceThenTheReadersOwnRemark() {
        assertEquals("KWH API Reading", build(digital().copy(feederName = "API Reading"))["reader_remark"])
        assertEquals("KWH Local Reading, meter cover broken", build(digital().copy(mrRemark = "meter cover broken"))["reader_remark"])
        assertEquals("meter cover broken", build(digital().copy(feederName = "", mrRemark = "meter cover broken"))["reader_remark"])
        assertNull(build(digital().copy(feederName = "", mrRemark = " "))["reader_remark"])
    }

    @Test
    fun imgCheckCodeFromTheKwhScreenElseTheVisit() {
        assertEquals("YES", build(digital().copy(dtc = "YES", presentMeterStatus = "Something else"))["kwh_img_check_code"])
        assertEquals("NO", build(digital().copy(dtc = "NO"))["kwh_img_check_code"])
        assertEquals("NO", build(digital().copy(dtc = "", presentMeterStatus = "Door Locked"))["kwh_img_check_code"])
        assertEquals("YES", build(digital().copy(dtc = ""))["kwh_img_check_code"]) // OK visit
    }

    @Test
    fun parameterTypesAreWhatTheModelDetected() {
        val r = build(digital().copy(kwhParameterType = "kvah", mdParameterType = "kwh"))
        assertEquals("kvah", r["kwh_parameter_type"])
        assertEquals("kwh", r["md_parameter_type"]) // e.g. MD photo showing the kWh register
    }

    @Test
    fun analogDefaultsKeepTheirTextUntilTheBody() {
        val d = digital().copy(BA_Bill_DATE = "analog", ocrKwhReading = "09759", kwhManualReading = "09759",
            Kvah_Reading = "09759", manualKvah = "09759")
        val r = build(d)
        assertLands(r)
        assertEquals("09759", r["kwh_reading"]) // the body sends the number 9759
        assertNull(r["change_type"])
    }

    @Test
    fun notFoundAndBlanksBecomeNull() {
        val d = digital().copy(ocrKwhReading = "Not Found", kwhOcrException = "", consumerName = " N/A ", mrRemark = "  ", feederName = "")
        val r = build(d)
        assertLands(r)
        assertNull(r["kwh_ocr_reading"]); assertNull(r["kwh_ocr_exception_code"]); assertNull(r["consumer_name"]); assertNull(r["reader_remark"])
    }

    @Test
    fun doorLockedWithNoReadings() {
        val d = digital().copy(
            presentMeterStatus = "Door Locked", abnormality = "Meter Broken/Seal", dtc = "", feederName = "",
            ocrKwhReading = "", kwhManualReading = "", ocrMdReading = "", mdManualReading = "", mdReaderReading = "",
            presentPf = "", pfManualReading = "", Kvah_Reading = "", manualKvah = "",
            kwhImage = "", mdImage = "", pfImage = "", Kvah_Image = "", calculatedKva = "",
        )
        val r = build(d)
        assertLands(r)
        assertEquals("Door Locked", r["meter_status_code"])
        assertEquals("NO", r["kwh_img_check_code"])
        assertNull(r["kwh_reading"]); assertNull(r["md_reading"]); assertNull(r["kwh_img_key"])
    }

    @Test
    fun quotedImageKeysAndSpoofFlag() {
        val r = build(digital().copy(kwhImage = "\"https://x/k.jpg\"", isSpoof = true))
        assertLands(r)
        assertEquals("https://x/k.jpg", r["kwh_img_key"])
        assertEquals(true, r["is_spoofed"])
    }

    @Test
    fun ruleBreaksAreLeftForTheValidator() {
        val pf = validator.checkIntake(build(digital().copy(pfManualReading = "6507")))
        assertEquals(listOf("VALUE_OUT_OF_RANGE"), pf.errors.map { it.code })
        val date = validator.checkIntake(build(digital().copy(prevReadingDate = "31-31-2026")))
        assertEquals(listOf("previous_read_date"), date.errors.map { it.field })
    }

    @Test
    fun discomIsAlwaysNorthRegardlessOfInput() {
        // This North build hardcodes the sent discom to NBPDCL so every reading lands in the
        // North tables; WrongDiscomGate blocks a non-NBPDCL consumer before any record is built.
        assertEquals("NBPDCL", build(digital().copy(descom = " sbpdcl "))["discom"])
        assertEquals("NBPDCL", build(digital().copy(descom = "N/A"))["discom"])
        // The checkNorthOnly gate accepts the always-NBPDCL output and only rejects a non-NBPDCL
        // record if one is ever built; it is defence in depth against future callers.
        assertEquals(null, validator.checkNorthOnly(build(digital())))
    }

    @Test
    fun lateEveningReadingStaysInItsIstMonthWhateverThePhoneZone() {
        TimeZone.setDefault(TimeZone.getTimeZone("UTC"))
        val d = digital().copy(readingDate = millis("2026-10-31T23:45:00+05:30").toString())
        val r = build(d)
        assertEquals("2026-10-31T23:45:00+05:30", r["read_at"])
        assertEquals("2026-10-01", r["billing_month"])
        TimeZone.setDefault(TimeZone.getTimeZone("America/New_York"))
        assertEquals(r["record_id"], build(d)["record_id"])
        assertLands(r)
    }

    @Test
    fun resendKeepsTheSameRecordIdAndTheSubmitSnapshot() {
        val first = build(digital())
        val afterBilling = build(digital().copy(BA_Bill_ID = "B1", BA_Bill_DATE = "2026-10-24", BA_PreviousReadingStatus = "Billed"),
            captured = IntakeRecordBuilder.Captured("digital", "Passed", now))
        assertEquals(first["record_id"], afterBilling["record_id"])
        assertEquals(builder.recordIdFor(digital()), first["record_id"])
        assertEquals("digital", afterBilling["meter_type"])
        assertEquals("Passed", afterBilling["kvah_ocr_status"])
    }

    @Test
    fun billingMergedWithoutSnapshotSendsNullNotBillingValues() {
        val r = build(digital().copy(BA_Bill_ID = "B1", BA_Bill_DATE = "2026-10-24", BA_PreviousReadingStatus = "Billed"))
        assertNull(r["meter_type"]); assertNull(r["kvah_ocr_status"])
        assertLands(r)
    }

    @Test
    fun brokenReadingDateIsAMissingReadAt() {
        val check = validator.checkIntake(build(digital().copy(readingDate = "abc")))
        assertTrue(check.errors.any { it.field == "read_at" && it.code == "MISSING_FIELD" })
    }
}
