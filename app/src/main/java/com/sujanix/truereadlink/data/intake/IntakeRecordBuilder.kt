package com.sujanix.truereadlink.data.intake

import com.sujanix.truereadlink.data.model.MeterData
import com.sujanix.truereadlink.service.MeterDirtyRule
import java.math.RoundingMode
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.ResolverStyle

/**
 * Builds the T3 contract v2 record (what the app POSTs to the intake API) from a saved reading.
 *
 * Values are copied from [MeterData] exactly as the reading screens and SummaryCalculator saved
 * them; normalisation only changes how a value is written, never what it means:
 *  - text is trimmed, and a null sentinel ("", "Not Found", "N/A", ...) becomes NULL;
 *  - times are ISO 8601 in Asia/Kolkata (+05:30) whatever the phone's own time zone;
 *  - dates become YYYY-MM-DD; is_spoofed is a real boolean; image keys lose surrounding quotes.
 * A value that still breaks a rule is left as it is so the validator can report it.
 *
 * Every contract field is present in the result (NULL when there is no value), in contract order.
 * Numbers stay text here (validated as text, like the backend's script); [ApiJson] sends them as
 * JSON numbers rounded to their column.
 */
class IntakeRecordBuilder(private val rules: ContractRules) {

    /**
     * Values captured at Submit that the billing merge later overwrites in meter_table
     * (meter type lives in BA_Bill_DATE and the kVAh OCR status in BA_PreviousReadingStatus).
     */
    data class Captured(val meterType: String?, val kvahOcrStatus: String?, val savedAtMillis: Long?)

    fun build(
        data: MeterData,
        captured: Captured?,
        nowMillis: Long,
    ): LinkedHashMap<String, Any?> {
        val readAtMillis = data.readingDate.trim().toLongOrNull()
        val readAt = readAtMillis?.let(::isoTimestamp)
        val billingMonth = readAtMillis?.let(::billingMonth)
        val discom = "NBPDCL"
        val consumer = text(data.consumerAcNo)
        val section = text(data.section)

        // Billing data overwrites these two columns; without a Submit snapshot only trust them
        // while the reading has no bill merged yet.
        val billMerged = data.BA_Bill_ID.isNotBlank()
        val meterType = captured?.let { text(it.meterType) } ?: if (billMerged) null else text(data.BA_Bill_DATE)
        val kvahStatus = captured?.let { text(it.kvahOcrStatus) } ?: if (billMerged) null else text(data.BA_PreviousReadingStatus)

        val v = HashMap<String, Any?>()
        v["record_id"] = recordId(discom, consumer, section, billingMonth)
        v["status"] = "PENDING"
        v["pending_at"] = readAt
        v["reading_date"] = readAt?.take(10)
        v["discom"] = discom
        v["section_code"] = section
        v["consumer_account_no"] = consumer
        v["read_at"] = readAt
        v["billing_month"] = billingMonth
        v["office"] = nested(
            "zone_name" to data.zone,
            "circle_name" to data.circle,
            "division_name" to data.division,
            "subdivision_name" to data.subDivision,
            "subdivision_code" to data.subDivisionCode,
        )
        v["reader"] = nested("phone_no" to data.mrPhone)
        v["agency"] = nested("agency_name" to data.billingAgencyName, "agency_type" to data.billingAgencyType)
        v["agency_code"] = text(data.BA_AgencyID)
        v["reader_code"] = text(data.mrId)
        // METER_READER_NAME from the billing app (4 Dec 2026); cut to varchar(100) so it never rejects a reading.
        v["reader_name"] = text(data.readerName)?.take(READER_NAME_MAX)?.trim()
        v["meter_status_code"] = text(data.presentMeterStatus)
        v["meter_phase_code"] = text(data.meterPhase)
        v["abnormality_code"] = text(data.abnormality)
        v["kwh_ocr_status_code"] = text(data.ocrKwhStatus)
        // "No Exception Found" goes out empty (2 Dec 2026); blank leaves the exception id NULL.
        v["kwh_ocr_exception_code"] = text(MeterDirtyRule.forBackend(data.kwhOcrException))
        v["md_ocr_exception_code"] = text(MeterDirtyRule.forBackend(data.mdOcrException))
        v["pf_ocr_exception_code"] = text(MeterDirtyRule.forBackend(data.pfOcrException))
        v["kwh_img_check_code"] = imgCheckCode(data)
        v["billing_area_code"] = text(data.areaCode)
        v["consumer_name"] = text(data.consumerName)
        v["tariff_category"] = text(data.tariffCategory)
        v["meter_serial_no"] = text(data.meterNo)
        v["meter_type"] = meterType
        v["meter_multiplication_factor"] = "1"      // backend 8 Nov 2026: always 1
        v["previous_read_date"] = date(data.prevReadingDate)
        v["previous_reading"] = text(data.preReading)
        v["kwh_reading"] = text(data.kwhManualReading)
        v["kwh_ocr_reading"] = text(data.ocrKwhReading)
        v["kwh_img_key"] = imageKey(data.kwhImage)
        v["kwh_parameter_type"] = text(data.kwhParameterType) // from the Engine (local or API); null if none
        v["reader_remark"] = readerRemark(data)
        v["latitude"] = coordinate(data.latitude)
        v["longitude"] = coordinate(data.longitude)
        v["is_spoofed"] = data.isSpoof
        v["ai_model_version"] = text(data.modelVersion)
        // When the app sends this reading to DynamoDB (each attempt; asked 30 Oct 2026, was NULL).
        v["synced_at"] = isoTimestamp(nowMillis)
        // The MD the reader confirmed (backend 8 Nov 2026; was the OCR MD). Readings saved before
        // this build have no reader MD column value: they keep the OCR MD as before.
        v["md_reading"] = text(data.mdReaderReading) ?: text(data.ocrMdReading)
        v["md_ocr_reading"] = text(data.ocrMdReading)
        v["md_ocr_status"] = text(data.ocrMdStatus)
        v["md_img_key"] = imageKey(data.mdImage)
        v["md_parameter_type"] = text(data.mdParameterType)
        v["pf_reading"] = text(data.pfManualReading)
        v["pf_ocr_reading"] = text(data.presentPf)
        v["pf_ocr_status"] = text(data.ocrPfStatus)
        v["pf_img_key"] = imageKey(data.pfImage)
        v["pf_parameter_type"] = text(data.pfParameterType)
        v["kvah_reading"] = text(data.manualKvah)
        v["kvah_ocr_reading"] = text(data.Kvah_Reading)
        v["kvah_ocr_status"] = kvahStatus
        v["kvah_img_key"] = imageKey(data.Kvah_Image)
        v["calculated_kvah"] = text(data.calculatedKvah)
        v["calculated_kva"] = text(data.calculatedKva)
        v["ekwh_reading"] = text(data.ekwhManualReading)
        v["ekwh_ocr_reading"] = text(data.ocrEKwhReading)
        v["ekwh_img_key"] = imageKey(data.eKwh_Image)
        v["ekvah_reading"] = text(data.eKvahManualReading)
        v["ekvah_ocr_reading"] = text(data.ocrEKvahReading)
        v["ekvah_img_key"] = imageKey(data.eKvah_Image)
        // The reader changed the kWh value OCR read (backend 8 Nov 2026, option A): what OCR said
        // before the edit, who changed it, change_type 1. Not changed: all null.
        val edited = kwhEdited(data)
        v["change_type"] = if (edited) CHANGE_TYPE_KWH_EDITED else null
        v["overridden_ocr_reading"] = if (edited) text(data.ocrKwhReading) else null
        v["overridden_ocr_status_code"] = if (edited) STATUS_BEFORE_EDIT else null
        v["overridden_ocr_exception_code"] = if (edited) exceptionBeforeEdit(data) else null
        v["changed_by"] = if (edited) text(data.mrId) else null

        // Contract order, every contract field present. A field added to the contract later
        // appears as NULL until it is mapped here.
        val record = LinkedHashMap<String, Any?>()
        for (name in rules.fields.keys) record[name] = v[name]
        return record
    }

    /** The record_id [build] gives this reading (used to find its outbox row before building). */
    fun recordIdFor(data: MeterData): String = recordId(
        text(data.descom)?.uppercase(),
        text(data.consumerAcNo),
        text(data.section),
        data.readingDate.trim().toLongOrNull()?.let(::billingMonth),
    )

    // ------------------------------------------------------------------ normalisation

    /** Trim; a null sentinel (compared lower-case) becomes NULL. */
    fun text(value: String?): String? {
        val t = value?.trim() ?: return null
        return if (t.lowercase() in rules.nullSentinels) null else t
    }

    /**
     * Latitude / longitude cut to 6 decimals (numeric(9,6), confirmed 8 Nov 2026), e.g. 25.59409512345 -> 25.594095.
     * Cut, not rounded. Text that is not a number is kept for the validator to report.
     */
    fun coordinate(value: String?): String? {
        val t = text(value) ?: return null
        val number = t.toBigDecimalOrNull() ?: return t
        return number.setScale(6, RoundingMode.DOWN).toPlainString()
    }

    /**
     * True when the reader changed the kWh value OCR read (both present and different as numbers,
     * e.g. OCR 13001 -> 13007; "06350" and "6350" are the same value).
     */
    fun kwhEdited(data: MeterData): Boolean {
        val ocr = text(data.ocrKwhReading) ?: return false
        val manual = text(data.kwhManualReading) ?: return false
        val a = ocr.toBigDecimalOrNull()
        val b = manual.toBigDecimalOrNull()
        return if (a != null && b != null) a.compareTo(b) != 0 else ocr != manual
    }

    /**
     * The kWh screen exception before the edit: a spoofed photo was "Image Spoofed", anything
     * else no exception, sent empty (was "No Exception Found" until 2 Dec 2026; an edit is only
     * possible when a reading was found, so never "Meter Dirty"). The edit itself turns it into
     * "Incorrect Reading".
     */
    private fun exceptionBeforeEdit(data: MeterData): String? =
        if (data.isSpoof) "Image Spoofed" else text("")

    /**
     * "KWH API Reading" / "KWH Local Reading" (which path read the kWh photo, saved by the kWh
     * screen), then the reader's own remark if there is one. Null when there is neither.
     */
    fun readerRemark(data: MeterData): String? {
        val source = text(data.feederName)?.let { "KWH $it" }
        return listOfNotNull(source, text(data.mrRemark)).joinToString(", ").ifBlank { null }
    }

    /**
     * YES / NO from the kWh screen (kWh photo with a meter found or not, raw is_object_meter
     * before); without a kWh screen value, from the visit status (Door Locked / Meter Defective -> NO).
     */
    fun imgCheckCode(data: MeterData): String? =
        text(data.dtc)?.uppercase()?.takeIf { it == "YES" || it == "NO" } ?: kwhImgCheckCode(data.presentMeterStatus)

    fun imageKey(value: String?): String? {
        var t = value?.trim() ?: return null
        while (t.length >= 2 && t.startsWith("\"") && t.endsWith("\"")) t = t.substring(1, t.length - 1).trim()
        return text(t)
    }

    /** YYYY-MM-DD from the formats the billing app and the old validator used; unparseable text is kept for the validator to report. */
    fun date(value: String?): String? {
        val t = text(value) ?: return null
        if (ISO_DATE.matches(t)) return t
        for (f in DATE_FORMATS) {
            val parsed = runCatching { LocalDate.parse(t, f) }.getOrNull()
            if (parsed != null) return parsed.toString()
        }
        return t
    }

    private fun nested(vararg pairs: Pair<String, String?>): Map<String, Any?> =
        LinkedHashMap<String, Any?>().apply { pairs.forEach { (k, v) -> put(k, text(v)) } }

    companion object {
        const val SOURCE = "android-app"
        const val CHANGE_TYPE_KWH_EDITED = "1"
        /** reader_name is varchar(100) (contract varchar_limits). */
        const val READER_NAME_MAX = 100
        /** A kWh reading is Passed until the reader edits it (the edit makes it Failed). */
        const val STATUS_BEFORE_EDIT = "Passed"
        val IST: ZoneId = ZoneId.of("Asia/Kolkata")
        private val ISO_TS_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ssXXX")
        private val ISO_DATE = Regex("""\d{4}-\d{2}-\d{2}""")
        private val DATE_FORMATS = listOf("dd-MM-uuuu", "dd/MM/uuuu", "dd.MM.uuuu", "uuuu/MM/dd", "d-M-uuuu", "d/M/uuuu")
            .map { DateTimeFormatter.ofPattern(it).withResolverStyle(ResolverStyle.STRICT) }

        /**
         * kwh_img_check_code from the visit status: OK -> "YES" (kWh photo taken), Door Locked /
         * Meter Defective -> "NO". Any other status -> NULL.
         */
        fun kwhImgCheckCode(meterStatus: String?): String? = when (meterStatus?.trim()?.lowercase()) {
            "ok" -> "YES"
            "door locked", "meter defective" -> "NO"
            else -> null
        }

        fun isoTimestamp(millis: Long): String = Instant.ofEpochMilli(millis).atZone(IST).format(ISO_TS_FORMAT)

        fun billingMonth(millis: Long): String =
            Instant.ofEpochMilli(millis).atZone(IST).toLocalDate().withDayOfMonth(1).toString()

        /** discom#consumer_account_no#section_code#billing_month: the same reading always gets the same id. */
        fun recordId(discom: String?, consumer: String?, section: String?, billingMonth: String?): String =
            listOf(discom, consumer, section, billingMonth).joinToString("#") { it.orEmpty() }
    }
}
