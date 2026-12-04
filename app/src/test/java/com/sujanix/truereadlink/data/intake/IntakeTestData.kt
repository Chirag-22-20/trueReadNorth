package com.sujanix.truereadlink.data.intake

import com.sujanix.truereadlink.data.model.MeterData
import java.time.ZonedDateTime

/** Saved readings (as the Summary screen saves them) used by the intake tests. */
object IntakeTestData {

    fun millis(iso: String) = ZonedDateTime.parse(iso).toInstant().toEpochMilli()

    /** A digital kWh + KW + PF + kVAh reading, not edited. */
    fun digital() = MeterData(
        id = 7, descom = "NBPDCL", zone = "Patna", circle = "Patna East", division = "Kankarbagh",
        subDivision = "Kankarbagh 1", subDivisionCode = "5301", section = "5301", areaCode = "A1",
        billingAgencyName = "Sujanix", billingAgencyType = "MR", mrId = "MR123", mrPhone = "9876543210",
        consumerAcNo = "12523", consumerName = "Test Consumer", tariffCategory = "DS-II", meterNo = "MTR0001",
        meterPhase = "1", preReading = "6000", prevReadingDate = "20-08-2026",
        readingDate = millis("2026-10-23T13:02:30+05:30").toString(),
        latitude = "25.594095", longitude = "85.137566", presentMeterStatus = "Ok", abnormality = "Everything is Ok",
        mrRemark = "", feederName = "Local Reading", dtc = "YES", modelVersion = "7.2.17 NB",
        ocrKwhStatus = "Passed", ocrKwhReading = "6350", kwhManualReading = "6350", kwhOcrException = "No Exception Found",
        kwhImage = "https://sujanix.s3.amazonaws.com/meter-images/October-2026/5301/kwh.jpg",
        ocrMdStatus = "Passed", ocrMdReading = "7.04", mdManualReading = "7.41", mdReaderReading = "7.04",
        mdImage = "https://sujanix.s3.amazonaws.com/meter-images/October-2026/5301/md.jpg",
        ocrPfStatus = "Passed", presentPf = "0.95", pfManualReading = "0.95",
        pfImage = "https://sujanix.s3.amazonaws.com/meter-images/October-2026/5301/pf.jpg",
        BA_AgencyID = "AG01", BA_Bill_DATE = "digital", BA_PreviousReadingStatus = "Passed",
        Kvah_Reading = "3827", manualKvah = "3827",
        Kvah_Image = "https://sujanix.s3.amazonaws.com/meter-images/October-2026/5301/kvah.jpg",
        calculatedKva = "7.41", calculatedKvah = "", isSpoof = false,
        kwhParameterType = "kwh", mdParameterType = "md", pfParameterType = "pf",
    )

    /** When the backend's sample was sent (its synced_at). */
    val sampleSentAt = millis("2026-11-04T09:30:17+05:30")

    /**
     * The reading behind the backend's sample 06_ONE_item_all_fields_filled_main.json: OCR read
     * kWh 13001, the reader typed 13007; MD OCR 1.41, the reader confirmed 1.47; with kVAh and export.
     */
    fun backendSampleReading() = MeterData(
        id = 11, descom = "SBPDCL", zone = "SOUTH BIHAR RURAL", circle = "AURANGABAD", division = "AURANGABAD",
        subDivision = "AURANGABAD", subDivisionCode = "2301", section = "23013", areaCode = "0191",
        billingAgencyName = "Data Ingenious", billingAgencyType = "004", BA_AgencyID = "DATA INGENIOUS",
        mrId = "21067044", mrPhone = "9876543210",
        consumerAcNo = "230109144441", consumerName = "RAMESH KUMAR", tariffCategory = "DS-II (D)", meterNo = "A3785973",
        meterPhase = "1", preReading = "12821", prevReadingDate = "07-10-2026",
        readingDate = millis("2026-11-04T09:01:54+05:30").toString(),
        // The phone gives 7 decimals; 6 are sent (cut).
        latitude = "24.7530189", longitude = "84.4012725",
        presentMeterStatus = "Ok", abnormality = "Everything is Ok",
        mrRemark = "", feederName = "API Reading", dtc = "YES", modelVersion = "7.2.17 NB",
        ocrKwhReading = "13001", kwhManualReading = "13007", ocrKwhStatus = "Failed", kwhOcrException = "Incorrect Reading",
        kwhImage = "https://s3.amazonaws.com/sujanix/meter-images/November-2026/23013/upload_kwh2026-11-04-09-01-54-564.jpg",
        ocrMdReading = "1.41", mdReaderReading = "1.47", mdManualReading = "1.58", ocrMdStatus = "Failed",
        mdOcrException = "Incorrect Reading",
        mdImage = "https://s3.amazonaws.com/sujanix/meter-images/November-2026/23013/upload_md2026-11-04-09-01-54-651.jpg",
        presentPf = "0.93", pfManualReading = "0.93", ocrPfStatus = "Passed", pfOcrException = "No Exception Found",
        pfImage = "https://s3.amazonaws.com/sujanix/meter-images/November-2026/23013/upload_pf2026-11-04-09-01-54-770.jpg",
        Kvah_Reading = "13990", manualKvah = "13990", BA_Bill_DATE = "Static", BA_PreviousReadingStatus = "Passed",
        Kvah_Image = "https://s3.amazonaws.com/sujanix/meter-images/November-2026/23013/upload_kvah2026-11-04-09-01-54-706.jpg",
        calculatedKvah = "13985.5", calculatedKva = "1.58",
        ocrEKwhReading = "245", ekwhManualReading = "245",
        eKwh_Image = "https://s3.amazonaws.com/sujanix/meter-images/November-2026/23013/upload_ekwh2026-11-04-09-01-54-812.jpg",
        ocrEKvahReading = "262", eKvahManualReading = "262",
        eKvah_Image = "https://s3.amazonaws.com/sujanix/meter-images/November-2026/23013/upload_ekvah2026-11-04-09-01-54-857.jpg",
        isSpoof = false,
        kwhParameterType = "kwh", mdParameterType = "md", pfParameterType = "pf",
    )
}
