package com.sujanix.truereadlink.data.intake

import com.sujanix.truereadlink.data.model.MeterData
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZonedDateTime
import java.util.TimeZone

/**
 * The record built from a saved reading: values copied unchanged, only their format normalised,
 * and every valid reading passes the contract (the validator is proven equal to the backend's
 * script by ContractParityTest).
 */
class IntakeRecordBuilderTest {

    private val rules = IntakeTestSupport.rules
    private val builder = IntakeRecordBuilder(rules)
    private val validator = PayloadValidator(rules)
    private val mapper = DynamoItemMapper(rules.fields)
    private val originalZone = TimeZone.getDefault()

    @After fun restoreZone() = TimeZone.setDefault(originalZone)

    private fun millis(iso: String) = ZonedDateTime.parse(iso).toInstant().toEpochMilli()

    private val now = millis("2026-10-23T13:10:00+05:30")

    /** A digital kWh + KW + PF + kVAh reading, as SummaryScreen saves it. */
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

    private fun build(d: MeterData, captured: IntakeRecordBuilder.Captured? = null) =
        builder.build(d, captured, mapOf("cons_ac_no" to d.consumerAcNo), now)

    /** What the script sees: the app's wire JSON unwrapped. */
    private fun throughWire(record: Map<String, Any?>) = IntakeTestSupport.unwrapJson(mapper.wireJson(record))

    private fun assertLands(record: Map<String, Any?>) {
        val r = validator.checkIntake(throughWire(record))
        assertTrue("errors: ${r.errors}", r.ok)
        assertEquals(null, validator.checkSouthOnly(record))
    }

    @Test
    fun parameterTypesFromTheEngineAreSent() {
        val r = build(digital().copy(kwhParameterType = "kwh", mdParameterType = "md", pfParameterType = "pf"))
        assertLands(r)
        assertEquals("kwh", r["kwh_parameter_type"])
        assertEquals("md", r["md_parameter_type"])
        assertEquals("pf", r["pf_parameter_type"])
    }

    @Test
    fun aDifferentParameterOnThePhotoIsSentAsTheEngineSawIt() {
        // e.g. the reader photographed the kVAh screen for kWh: the model says "kvah".
        val r = build(digital().copy(kwhParameterType = "kvah"))
        assertLands(r)
        assertEquals("kvah", r["kwh_parameter_type"])
        assertNull(r["md_parameter_type"])
    }

    @Test
    fun digitalReadingLandsWithValuesUnchanged() {
        val r = build(digital())
        assertLands(r)
        assertEquals("SBPDCL#12523#5301#2026-10-01", r["record_id"])
        assertEquals("PENDING", r["status"])
        assertEquals("2026-10-23T13:02:30+05:30", r["read_at"])
        assertEquals(r["read_at"], r["pending_at"])
        assertEquals("2026-10-23", r["reading_date"])
        assertEquals("2026-10-01", r["billing_month"])
        assertEquals("2026-08-20", r["previous_read_date"])
        assertEquals("6350", r["kwh_reading"])
        assertEquals("6350", r["kwh_ocr_reading"])
        // Decided 23 Oct: both MD fields carry the MD OCR reading; the calculated KVA has its own field.
        assertEquals("7.04", r["md_reading"])
        assertEquals("7.04", r["md_ocr_reading"])
        assertEquals("7.41", r["calculated_kva"])
        assertEquals("0.95", r["pf_reading"])
        assertEquals("3827", r["kvah_reading"])
        assertEquals("Passed", r["kvah_ocr_status"])
        assertEquals("digital", r["meter_type"])
        assertEquals(false, r["is_spoofed"])
        assertEquals("AG01", r["agency_code"])
        assertEquals(0, r["attempts"])
        assertEquals("android-app", r["source"])
        assertEquals("PENDING#SBPDCL", r["status_discom"])
        // Decided NULLs and empty-to-NULL.
        assertEquals("YES", r["kwh_img_check_code"]) // OK visit
        for (f in listOf("meter_multiplication_factor", "kwh_parameter_type", "md_parameter_type",
            "pf_parameter_type", "changed_by", "change_type", "overridden_ocr_reading", "overridden_ocr_status_code",
            "overridden_ocr_exception_code", "calculated_kvah", "ekwh_reading", "ekwh_img_key")) {
            assertTrue("$f present", r.containsKey(f)); assertNull(f, r[f])
        }
        // synced_at = when the app sends it (the build time), ISO 8601 +05:30.
        assertEquals(IntakeRecordBuilder.isoTimestamp(now), r["synced_at"])
        assertTrue((r["synced_at"] as String).endsWith("+05:30"))
        assertEquals(rules.fields.keys.toList(), r.keys.toList())
    }

    @Test
    fun analogDefaultsKeepTheirText() {
        val d = digital().copy(
            BA_Bill_DATE = "analog", ocrKwhReading = "09759", kwhManualReading = "09759",
            ocrMdReading = "5.0", mdManualReading = "5.0", presentPf = "0.9", pfManualReading = "0.9",
            Kvah_Reading = "09759", manualKvah = "09759",
        )
        val r = build(d)
        assertLands(r)
        assertEquals("09759", r["kwh_reading"])
        val wire = mapper.toWire(r)
        assertEquals(mapOf("S" to "09759"), wire["kwh_reading"]) // S, not N: the zero is kept
    }

    @Test
    fun notFoundAndBlanksBecomeNull() {
        val d = digital().copy(ocrKwhReading = "Not Found", kwhOcrException = "", consumerName = " N/A ", mrRemark = "  ")
        val r = build(d)
        assertLands(r)
        assertNull(r["kwh_ocr_reading"]); assertNull(r["kwh_ocr_exception_code"]); assertNull(r["consumer_name"]); assertNull(r["reader_remark"])
        assertEquals(mapOf("NULL" to true), mapper.toWire(r)["kwh_ocr_reading"])
    }

    @Test
    fun doorLockedWithNoReadings() {
        val d = digital().copy(
            presentMeterStatus = "Door Locked", abnormality = "Meter Broken/Seal", ocrKwhReading = "", kwhManualReading = "",
            ocrMdReading = "", mdManualReading = "", presentPf = "", pfManualReading = "", Kvah_Reading = "", manualKvah = "",
            kwhImage = "", mdImage = "", pfImage = "", Kvah_Image = "", calculatedKva = "",
        )
        val r = build(d)
        assertLands(r)
        assertEquals("Door Locked", r["meter_status_code"])
        assertEquals("NO", r["kwh_img_check_code"])
        assertNull(r["kwh_reading"]); assertNull(r["kwh_img_key"])
    }

    @Test
    fun eKwhRowsWhenPresent() {
        val d = digital().copy(ekwhManualReading = "12", ocrEKwhReading = "11", eKvahManualReading = "13", ocrEKvahReading = "13",
            eKwh_Image = "https://x/ekwh.jpg", eKvah_Image = "https://x/ekvah.jpg")
        val r = build(d)
        assertLands(r)
        assertEquals("12", r["ekwh_reading"]); assertEquals("11", r["ekwh_ocr_reading"]); assertEquals("https://x/ekvah.jpg", r["ekvah_img_key"])
    }

    @Test
    fun quotedImageKeysAndSpoofFlag() {
        val r = build(digital().copy(kwhImage = "\"https://x/k.jpg\"", isSpoof = true))
        assertLands(r)
        assertEquals("https://x/k.jpg", r["kwh_img_key"])
        assertEquals(true, r["is_spoofed"])
        assertEquals(mapOf("BOOL" to true), mapper.toWire(r)["is_spoofed"])
    }

    @Test
    fun ruleBreaksAreLeftForTheValidator() {
        // kWh display captured on the PF screen (seen on 23 Oct): not changed, rejected.
        val pf = validator.checkIntake(throughWire(build(digital().copy(pfManualReading = "6507"))))
        assertEquals(listOf("VALUE_OUT_OF_RANGE"), pf.errors.map { it.code })
        // A date nobody can read stays as it is and is reported.
        val date = validator.checkIntake(throughWire(build(digital().copy(prevReadingDate = "31-31-2026"))))
        assertEquals(listOf("previous_read_date"), date.errors.map { it.field })
        // Discom from the billing app must be SBPDCL for this build.
        val discom = build(digital().copy(descom = "N/A"))
        assertFalse(validator.checkIntake(throughWire(discom)).ok)
    }

    @Test
    fun discomIsUpperCasedAndNorthIsRefused() {
        assertEquals("SBPDCL", build(digital().copy(descom = " sbpdcl "))["discom"])
        val north = build(digital().copy(descom = "NBPDCL"))
        assertEquals("UNKNOWN_DISCOM", validator.checkSouthOnly(north)?.code)
    }

    @Test
    fun lateEveningReadingStaysInItsIstMonthWhateverThePhoneZone() {
        TimeZone.setDefault(TimeZone.getTimeZone("UTC"))
        val d = digital().copy(readingDate = millis("2026-10-31T23:45:00+05:30").toString())
        val r = build(d)
        assertEquals("2026-10-31T23:45:00+05:30", r["read_at"])
        assertEquals("2026-10-31", r["reading_date"])
        assertEquals("2026-10-01", r["billing_month"])
        TimeZone.setDefault(TimeZone.getTimeZone("America/New_York"))
        assertEquals(r["record_id"], build(d)["record_id"])
        assertLands(r)
    }

    @Test
    fun resendKeepsTheSameRecordId() {
        val first = build(digital())
        val afterBilling = build(digital().copy(BA_Bill_ID = "B1", BA_Bill_DATE = "2026-10-24", BA_PreviousReadingStatus = "Billed"),
            captured = IntakeRecordBuilder.Captured("digital", "Passed", now))
        assertEquals(first["record_id"], afterBilling["record_id"])
        assertEquals(builder.recordIdFor(digital()), first["record_id"])
        // Values captured at Submit win over the columns the billing merge overwrote.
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
    fun receivedAtIsTheSubmitTimeWhenKnown() {
        val saved = millis("2026-10-23T13:02:31+05:30")
        assertEquals("2026-10-23T13:02:31+05:30", build(digital(), IntakeRecordBuilder.Captured("digital", "Passed", saved))["received_at"])
        assertEquals("2026-10-23T13:10:00+05:30", build(digital())["received_at"])
    }

    @Test
    fun brokenReadingDateIsAMissingReadAt() {
        val r = build(digital().copy(readingDate = "abc"))
        val check = validator.checkIntake(throughWire(r))
        assertTrue(check.errors.any { it.field == "read_at" && it.code == "MISSING_FIELD" })
    }
}
