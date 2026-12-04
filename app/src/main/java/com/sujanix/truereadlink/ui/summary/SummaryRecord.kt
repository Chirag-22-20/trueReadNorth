package com.sujanix.truereadlink.ui.summary

import android.os.Build
import com.sujanix.truereadlink.data.local.entity.Meter
import com.sujanix.truereadlink.data.local.entity.SectionData
import com.sujanix.truereadlink.data.model.MeterData

/**
 * The reading saved at Submit (meter_table row, later sent to DynamoDB). Moved out of
 * SummaryScreen unchanged, field for field, so the mapping is locked by SummaryRecordTest.
 *
 * Some fields carry values that are not what their names say (dtc = kWh meter status,
 * feederName = kWh remark, BA_Bill_DATE = meter type, ...): the billing app and the intake
 * record rely on that, so they stay as they are.
 */
internal object SummaryRecord {

    /**
     * The extra under [key]; if there is none, the extra whose key is [key] with spaces around it
     * (the billing app sends "METER_READER_NAME " with a trailing space). Used for the reader
     * name only; all other extras are read with their exact key as before.
     */
    fun extraByTrimmedKey(keys: Set<String>, key: String, get: (String) -> String?): String? =
        get(key) ?: keys.firstOrNull { it != key && it.trim() == key }?.let(get)

    /** [extra] reads the billing app's intent extras (BOARD_CODE, AGENCY_ID, ...). */
    fun meterData(
        extra: (key: String) -> String?,
        section: SectionData?,
        sectionCode: String,
        mrPhone: String,
        meterType: String,
        consumerNo: String,
        consumerName: String,
        meterNo: String,
        prevReading: String,
        latitude: String,
        longitude: String,
        status: String,
        abnormality: String,
        remarks: String,
        kwhMeter: Meter?,
        mdMeter: Meter?,
        pfMeter: Meter?,
        kvahMeter: Meter?,
        kwhReading: String,
        kwhManualReading: String,
        kwhImage: String,
        mdReading: String,
        kvaManual: String,
        mdImage: String,
        pfReading: String,
        pfManualReading: String,
        pfImage: String,
        kvahReading: String,
        kvahImage: String,
        eKwhReading: String,
        eKwhManualReading: String,
        eKwhImage: String,
        eKvahReading: String,
        eKvahManualReading: String,
        eKvahImage: String,
        kvahManual: String,
        calculatedKva: String,
        calculatedKvah: String,
        readingDate: String,
        /** METER_READER_NAME from the billing app; sent as reader_name (4 Dec 2026). */
        readerName: String = "",
        phoneMaker: String = Build.MANUFACTURER + Build.MODEL,
        androidVersion: String = Build.VERSION.RELEASE.orEmpty(),
    ): MeterData = MeterData(
        descom = extra("BOARD_CODE") ?: "N/A",
        zone = section?.zone.orEmpty(),
        circle = section?.circleName.orEmpty(),
        division = section?.divisionName.orEmpty(),
        BA_PreviousReadingStatus = kvahMeter?.kwhStatus.orEmpty(),
        BA_Bill_DATE = meterType,
        BA_Div = section?.divisionCode.orEmpty(),
        BA_AgencyID = extra("AGENCY_ID").orEmpty(),
        subDivision = section?.subDivOrTown.orEmpty(),
        subDivisionCode = extra("SUB_DIVISION_CODE").orEmpty(),
        section = sectionCode,
        mrUnit = extra("AREA_CODE").orEmpty(),
        areaCode = extra("AREA_CODE").orEmpty(),
        billingAgencyName = section?.agencyName.orEmpty(),
        billingAgencyType = section?.agencyCode.orEmpty(),
        mrId = extra("METER_READER_ID").orEmpty(),
        mrPhone = mrPhone,
        consumerAcNo = consumerNo,
        consumerName = consumerName,
        tariffCategory = extra("CATEGORY").orEmpty(),
        meterNo = meterNo,
        meterPhase = extra("PHASE").orEmpty(),
        preReading = prevReading,
        preMdReading = "",
        prevPfReading = kwhMeter?.abnormalities.orEmpty(),
        prevReadingDate = extra("PREV_READING_DATE").orEmpty(),
        latitude = latitude,
        longitude = longitude,
        presentMeterStatus = status,
        abnormality = abnormality,
        mrRemark = remarks,
        ocrKwhStatus = kwhMeter?.kwhStatus.orEmpty(),
        ocrKwhReading = kwhReading,
        kwhManualReading = kwhManualReading,
        kwhOcrException = kwhMeter?.exceptions.orEmpty(),
        kwhImage = kwhImage,
        ocrMdStatus = mdMeter?.kwhStatus.orEmpty(),
        ocrMdReading = mdReading,
        mdManualReading = kvaManual,
        mdOcrException = mdMeter?.exceptions.orEmpty(),
        mdImage = mdImage,
        ocrPfStatus = pfMeter?.kwhStatus.orEmpty(),
        presentPf = pfReading,
        pfManualReading = pfManualReading,
        pfOcrException = pfMeter?.exceptions.orEmpty(),
        pfImage = pfImage,
        // Same "<version> NB" format as before; the version now follows the build (was fixed at 7.2.13).
        modelVersion = "${com.sujanix.truereadlink.BuildConfig.VERSION_NAME} NB",
        phone_maker = phoneMaker,
        androidVersion = androidVersion,
        readingDate = readingDate,
        cameraResolution = "3.1",
        qcRequired = "Yes",
        preReadingUnit = extra("SCAN_TYPE") ?: "KWH",
        dtc = kwhMeter?.meterStatus.orEmpty(),
        feederName = kwhMeter?.remark.orEmpty(),
        consumerAddress = kwhMeter?.evOk.orEmpty(),
        consumerPhone = mdMeter?.evOk.orEmpty(),
        villageName = pfMeter?.evOk.orEmpty(),
        kwhParameterType = kwhMeter?.readingType.orEmpty(),
        mdParameterType = mdMeter?.readingType.orEmpty(),
        pfParameterType = pfMeter?.readingType.orEmpty(),
        Kvah_Reading = kvahReading,
        Kvah_Image = kvahImage,
        isSpoof = kwhMeter?.isSpoof ?: false,
        eKwh_Image = eKwhImage,
        ekwhManualReading = eKwhManualReading,
        ocrEKwhReading = eKwhReading,
        eKvah_Image = eKvahImage,
        eKvahManualReading = eKvahManualReading,
        ocrEKvahReading = eKvahReading,
        // kvah_reading in DynamoDB: the calculated case keeps its value as before; otherwise the kVAh
        // value the reader confirmed (was left empty, so a photographed kVAh was never sent). 2 Nov 2026.
        manualKvah = kvahManual.ifBlank { kvahMeter?.manual.orEmpty() },
        calculatedKva = calculatedKva,
        calculatedKvah = calculatedKvah,
        // The MD the reader confirmed (the intake API's md_reading, 8 Nov 2026).
        mdReaderReading = mdMeter?.manual.orEmpty(),
        // Sent as reader_name in the intake JSON (4 Dec 2026).
        readerName = readerName.trim(),
    )
}
