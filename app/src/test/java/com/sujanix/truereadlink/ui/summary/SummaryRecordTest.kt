package com.sujanix.truereadlink.ui.summary

import com.sujanix.truereadlink.data.local.entity.Meter
import com.sujanix.truereadlink.data.local.entity.SectionData
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Locks the record SummaryScreen saves at Submit, field by field, exactly as the screen built it
 * before it was moved into SummaryRecord (including the fields reused for other values).
 */
class SummaryRecordTest {

    private val extras = mapOf(
        "BOARD_CODE" to "NBPDCL", "AGENCY_ID" to "FLUENTGRID", "SUB_DIVISION_CODE" to "1014",
        "AREA_CODE" to "1298", "METER_READER_ID" to "123", "CATEGORY" to "KJ", "PHASE" to "1",
        "PREV_READING_DATE" to "20-08-2026", "SCAN_TYPE" to "KVAH",
    )
    private val section = SectionData(
        discom = "NBPDCL", zone = "NORTH BIHAR IPDS", circleName = "ARRAH", divisionName = "ARRAH",
        divisionCode = "217", subDivOrTown = "KOILWAR", subDivCode = "1014", sectionName = "S",
        sectionCode = "21762", agencyName = "BCITS", agencyCode = "001",
    )
    private val kwh = Meter(meterStatus = "Ok", evOk = "kwh-ev", abnormalities = "kwh-abn", remark = "kwh-rmk",
        kwhStatus = "Failed", exceptions = "Incorrect Reading", isSpoof = true)
    private val md = Meter(evOk = "md-ev", kwhStatus = "Passed", exceptions = "md-exc")
    private val pf = Meter(evOk = "pf-ev", kwhStatus = "pf-st", exceptions = "pf-exc")
    private val kvah = Meter(kwhStatus = "kvah-st")

    private fun build(
        extra: (String) -> String? = { extras[it] },
        kwhMeter: Meter? = kwh, mdMeter: Meter? = md, pfMeter: Meter? = pf, kvahMeter: Meter? = kvah,
        readerName: String = "",
    ) = SummaryRecord.meterData(
        readerName = readerName,
        extra = extra, section = section, sectionCode = "21762", mrPhone = "7001958679", meterType = "analog",
        consumerNo = "2151", consumerName = "TestSujanix", meterNo = "985145", prevReading = "250",
        latitude = "12.9590664", longitude = "77.6471252", status = "Ok", abnormality = "Everything is Ok",
        remarks = "rmk", kwhMeter = kwhMeter, mdMeter = mdMeter, pfMeter = pfMeter, kvahMeter = kvahMeter,
        kwhReading = "09759.4", kwhManualReading = "097594", kwhImage = "/k.jpg",
        mdReading = "5.0", kvaManual = "5.55", mdImage = "/m.jpg",
        pfReading = "0.9", pfManualReading = "0.91", pfImage = "/p.jpg",
        kvahReading = "3827", kvahImage = "/v.jpg",
        eKwhReading = "e1", eKwhManualReading = "e2", eKwhImage = "/e.jpg",
        eKvahReading = "e3", eKvahManualReading = "e4", eKvahImage = "/ev.jpg",
        kvahManual = "3828", calculatedKva = "5.555555555555555", calculatedKvah = "ckvah",
        readingDate = "1793007595405", phoneMaker = "XiaomiRedmi Note 9 Pro", androidVersion = "12",
    )

    @Test
    fun parameterTypesComeFromEachTempRow() {
        val d = build(
            kwhMeter = kwh.copy(readingType = "kvah"),
            mdMeter = md.copy(readingType = "md"),
            pfMeter = pf.copy(readingType = ""),
        )
        assertEquals("kvah", d.kwhParameterType)
        assertEquals("md", d.mdParameterType)
        assertEquals("", d.pfParameterType)
    }

    /** A visit where kVAh was photographed (kvahManual = "", nothing calculated). */
    private fun kvahVisit(kvahMeter: Meter?) = SummaryRecord.meterData(
        extra = { extras[it] }, section = section, sectionCode = "21762", mrPhone = "1", meterType = "digital",
        consumerNo = "2151", consumerName = "T", meterNo = "1", prevReading = "250", latitude = "", longitude = "",
        status = "Ok", abnormality = "Everything is Ok", remarks = "", kwhMeter = kwh, mdMeter = md, pfMeter = pf,
        kvahMeter = kvahMeter,
        kwhReading = "6350", kwhManualReading = "6350", kwhImage = "", mdReading = "", kvaManual = "", mdImage = "",
        pfReading = "", pfManualReading = "", pfImage = "", kvahReading = kvahMeter?.readingKwh.orEmpty(), kvahImage = "",
        eKwhReading = "", eKwhManualReading = "", eKwhImage = "", eKvahReading = "", eKvahManualReading = "", eKvahImage = "",
        kvahManual = "", calculatedKva = "", calculatedKvah = "", readingDate = "1",
    )

    @Test
    fun capturedKvahIsSentAsTheConfirmedValue() =
        assertEquals("002286", kvahVisit(kvah.copy(readingKwh = "002286", manual = "002286")).manualKvah)

    @Test
    fun editedKvahIsSentAsTheEditedValue() =
        assertEquals("002290", kvahVisit(kvah.copy(readingKwh = "002286", manual = "002290")).manualKvah)

    @Test
    fun calculatedKvahKeepsItsValue() = assertEquals("3828", build().manualKvah)

    @Test
    fun noKvahMeansNoKvahReading() = assertEquals("", kvahVisit(null).manualKvah)

    @Test
    fun noTempRowMeansNoParameterType() {
        val d = build(mdMeter = null, pfMeter = null)
        assertEquals("", d.mdParameterType)
        assertEquals("", d.pfParameterType)
    }

    @Test
    fun everyFieldIsFilledAsBefore() {
        val d = build()
        val expected = linkedMapOf<String, Any?>(
            "descom" to d.descom, "zone" to d.zone, "circle" to d.circle, "division" to d.division,
            "BA_PreviousReadingStatus" to d.BA_PreviousReadingStatus, "BA_Bill_DATE" to d.BA_Bill_DATE,
            "BA_Div" to d.BA_Div, "BA_AgencyID" to d.BA_AgencyID, "subDivision" to d.subDivision,
            "subDivisionCode" to d.subDivisionCode, "section" to d.section, "mrUnit" to d.mrUnit,
            "areaCode" to d.areaCode, "billingAgencyName" to d.billingAgencyName,
            "billingAgencyType" to d.billingAgencyType, "mrId" to d.mrId, "mrPhone" to d.mrPhone,
            "consumerAcNo" to d.consumerAcNo, "consumerName" to d.consumerName, "tariffCategory" to d.tariffCategory,
            "meterNo" to d.meterNo, "meterPhase" to d.meterPhase, "preReading" to d.preReading,
            "preMdReading" to d.preMdReading, "prevPfReading" to d.prevPfReading, "prevReadingDate" to d.prevReadingDate,
            "latitude" to d.latitude, "longitude" to d.longitude, "presentMeterStatus" to d.presentMeterStatus,
            "abnormality" to d.abnormality, "mrRemark" to d.mrRemark,
            "ocrKwhStatus" to d.ocrKwhStatus, "ocrKwhReading" to d.ocrKwhReading, "kwhManualReading" to d.kwhManualReading,
            "kwhOcrException" to d.kwhOcrException, "kwhImage" to d.kwhImage,
            "ocrMdStatus" to d.ocrMdStatus, "ocrMdReading" to d.ocrMdReading, "mdManualReading" to d.mdManualReading,
            "mdOcrException" to d.mdOcrException, "mdImage" to d.mdImage,
            "ocrPfStatus" to d.ocrPfStatus, "presentPf" to d.presentPf, "pfManualReading" to d.pfManualReading,
            "pfOcrException" to d.pfOcrException, "pfImage" to d.pfImage,
            "modelVersion" to d.modelVersion, "phone_maker" to d.phone_maker, "androidVersion" to d.androidVersion,
            "readingDate" to d.readingDate, "cameraResolution" to d.cameraResolution, "qcRequired" to d.qcRequired,
            "preReadingUnit" to d.preReadingUnit, "dtc" to d.dtc, "feederName" to d.feederName,
            "consumerAddress" to d.consumerAddress, "consumerPhone" to d.consumerPhone, "villageName" to d.villageName,
            "Kvah_Reading" to d.Kvah_Reading, "Kvah_Image" to d.Kvah_Image, "isSpoof" to d.isSpoof,
            "eKwh_Image" to d.eKwh_Image, "ekwhManualReading" to d.ekwhManualReading, "ocrEKwhReading" to d.ocrEKwhReading,
            "eKvah_Image" to d.eKvah_Image, "eKvahManualReading" to d.eKvahManualReading, "ocrEKvahReading" to d.ocrEKvahReading,
            "manualKvah" to d.manualKvah, "calculatedKva" to d.calculatedKva, "calculatedKvah" to d.calculatedKvah,
        )
        val want = linkedMapOf<String, Any?>(
            "descom" to "NBPDCL", "zone" to "NORTH BIHAR IPDS", "circle" to "ARRAH", "division" to "ARRAH",
            "BA_PreviousReadingStatus" to "kvah-st", "BA_Bill_DATE" to "analog",
            "BA_Div" to "217", "BA_AgencyID" to "FLUENTGRID", "subDivision" to "KOILWAR",
            "subDivisionCode" to "1014", "section" to "21762", "mrUnit" to "1298",
            "areaCode" to "1298", "billingAgencyName" to "BCITS",
            "billingAgencyType" to "001", "mrId" to "123", "mrPhone" to "7001958679",
            "consumerAcNo" to "2151", "consumerName" to "TestSujanix", "tariffCategory" to "KJ",
            "meterNo" to "985145", "meterPhase" to "1", "preReading" to "250",
            "preMdReading" to "", "prevPfReading" to "kwh-abn", "prevReadingDate" to "20-08-2026",
            "latitude" to "12.9590664", "longitude" to "77.6471252", "presentMeterStatus" to "Ok",
            "abnormality" to "Everything is Ok", "mrRemark" to "rmk",
            "ocrKwhStatus" to "Failed", "ocrKwhReading" to "09759.4", "kwhManualReading" to "097594",
            "kwhOcrException" to "Incorrect Reading", "kwhImage" to "/k.jpg",
            "ocrMdStatus" to "Passed", "ocrMdReading" to "5.0", "mdManualReading" to "5.55",
            "mdOcrException" to "md-exc", "mdImage" to "/m.jpg",
            "ocrPfStatus" to "pf-st", "presentPf" to "0.9", "pfManualReading" to "0.91",
            "pfOcrException" to "pf-exc", "pfImage" to "/p.jpg",
            "modelVersion" to "${com.sujanix.truereadlink.BuildConfig.VERSION_NAME} NB", "phone_maker" to "XiaomiRedmi Note 9 Pro", "androidVersion" to "12",
            "readingDate" to "1793007595405", "cameraResolution" to "3.1", "qcRequired" to "Yes",
            "preReadingUnit" to "KVAH", "dtc" to "Ok", "feederName" to "kwh-rmk",
            "consumerAddress" to "kwh-ev", "consumerPhone" to "md-ev", "villageName" to "pf-ev",
            "Kvah_Reading" to "3827", "Kvah_Image" to "/v.jpg", "isSpoof" to true,
            "eKwh_Image" to "/e.jpg", "ekwhManualReading" to "e2", "ocrEKwhReading" to "e1",
            "eKvah_Image" to "/ev.jpg", "eKvahManualReading" to "e4", "ocrEKvahReading" to "e3",
            "manualKvah" to "3828", "calculatedKva" to "5.555555555555555", "calculatedKvah" to "ckvah",
        )
        want.forEach { (field, value) -> assertEquals(field, value, expected[field]) }
    }

    @Test
    fun versionFollowsTheBuildInTheSameFormat() {
        assertEquals("${com.sujanix.truereadlink.BuildConfig.VERSION_NAME} NB", build().modelVersion)
        assertTrue(!build().modelVersion.startsWith("7.2.13 ") || com.sujanix.truereadlink.BuildConfig.VERSION_NAME == "7.2.13")
    }

    @Test
    fun missingExtrasAndMetersFallBackAsBefore() {
        val d = build(extra = { null }, kwhMeter = null, mdMeter = null, pfMeter = null, kvahMeter = null)
        assertEquals("N/A", d.descom)
        assertEquals("KWH", d.preReadingUnit)
        assertEquals("", d.mrId)
        assertEquals("", d.BA_PreviousReadingStatus)
        assertEquals("", d.dtc)
        assertEquals(false, d.isSpoof)
        assertTrue(d.ocrKwhStatus.isEmpty() && d.ocrMdStatus.isEmpty() && d.ocrPfStatus.isEmpty())
        assertEquals("", d.readerName)
    }

    /**
     * 4 Dec 2026: the billing app sends "METER_READER_NAME " (trailing space); only the name is
     * matched with spaces trimmed. reader_code stays as before: exact key METER_READER_ID only.
     */
    @Test
    fun readerNameFromTheIntentEvenWithATrailingSpaceInTheKey() {
        val intent = mapOf("METER_READER_NAME " to "SUSHIL KUMAR", "METER_READER_ID " to "21004950", "BOARD_CODE" to "SBPDCL")
        val name = SummaryRecord.extraByTrimmedKey(intent.keys, "METER_READER_NAME") { intent[it] }.orEmpty()
        val d = build(extra = { intent[it] }, readerName = name)
        assertEquals("SUSHIL KUMAR", d.readerName)
        assertEquals("", d.mrId) // unchanged: "METER_READER_ID " is not METER_READER_ID
        assertEquals("SBPDCL", d.descom)
        assertEquals("123", build(readerName = name).mrId) // exact key, as before
        // The exact key wins when both are there.
        val both = mapOf("METER_READER_NAME" to "EXACT", "METER_READER_NAME " to "SPACED")
        assertEquals("EXACT", SummaryRecord.extraByTrimmedKey(both.keys, "METER_READER_NAME") { both[it] })
        assertEquals(null, SummaryRecord.extraByTrimmedKey(emptySet(), "METER_READER_NAME") { null })
    }
}
