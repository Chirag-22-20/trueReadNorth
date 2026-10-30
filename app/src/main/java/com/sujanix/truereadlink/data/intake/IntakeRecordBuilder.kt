package com.sujanix.truereadlink.data.intake

import com.sujanix.truereadlink.data.model.MeterData
import java.math.RoundingMode
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.ResolverStyle

/**
 * Builds the T3 contract record (what goes into TrueReadIntakeSouth) from a saved reading.
 *
 * Values are copied from [MeterData] exactly as the reading screens and SummaryCalculator saved
 * them; normalisation only changes how a value is written, never what it means:
 *  - text is trimmed, and a null sentinel ("", "Not Found", "N/A", ...) becomes NULL;
 *  - times are ISO 8601 in Asia/Kolkata (+05:30) whatever the phone's own time zone;
 *  - dates become YYYY-MM-DD; is_spoofed is a real boolean; image keys lose surrounding quotes.
 * A value that still breaks a rule is left as it is so the validator can report it.
 *
 * Every contract field is present in the result (NULL when there is no value), in contract order.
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
        rawRecord: Map<String, Any?>?,
        nowMillis: Long,
    ): LinkedHashMap<String, Any?> {
        val readAtMillis = data.readingDate.trim().toLongOrNull()
        val readAt = readAtMillis?.let(::isoTimestamp)
        val billingMonth = readAtMillis?.let(::billingMonth)
        val discom = text(data.descom)?.uppercase()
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
        v["source"] = SOURCE
        v["attempts"] = 0
        v["status_discom"] = discom?.let { "PENDING#$it" }
        v["received_at"] = isoTimestamp(captured?.savedAtMillis ?: nowMillis)
        v["raw_record"] = rawRecord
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
        v["meter_status_code"] = text(data.presentMeterStatus)
        v["meter_phase_code"] = text(data.meterPhase)
        v["abnormality_code"] = text(data.abnormality)
        v["kwh_ocr_status_code"] = text(data.ocrKwhStatus)
        v["kwh_ocr_exception_code"] = text(data.kwhOcrException)
        v["md_ocr_exception_code"] = text(data.mdOcrException)
        v["pf_ocr_exception_code"] = text(data.pfOcrException)
        v["kwh_img_check_code"] = kwhImgCheckCode(data.presentMeterStatus) // asked 30 Oct 2026 (was NULL)
        v["overridden_ocr_status_code"] = null     // decided: NULL for now
        v["overridden_ocr_exception_code"] = null
        v["billing_area_code"] = text(data.areaCode)
        v["consumer_name"] = text(data.consumerName)
        v["tariff_category"] = text(data.tariffCategory)
        v["meter_serial_no"] = text(data.meterNo)
        v["meter_type"] = meterType
        v["meter_multiplication_factor"] = null    // decided: NULL
        v["previous_read_date"] = date(data.prevReadingDate)
        v["previous_reading"] = text(data.preReading)
        v["kwh_reading"] = text(data.kwhManualReading)
        v["kwh_ocr_reading"] = text(data.ocrKwhReading)
        v["kwh_img_key"] = imageKey(data.kwhImage)
        v["kwh_parameter_type"] = text(data.kwhParameterType) // from the Engine (local or API); null if none
        v["reader_remark"] = text(data.mrRemark)
        v["latitude"] = coordinate(data.latitude)
        v["longitude"] = coordinate(data.longitude)
        v["is_spoofed"] = data.isSpoof
        v["change_type"] = null                    // decided: NULL
        // When the app sends this reading to DynamoDB (each attempt; asked 30 Oct 2026, was NULL).
        v["synced_at"] = isoTimestamp(nowMillis)
        // Decided: md_reading and md_ocr_reading both carry the MD OCR reading; the calculated KVA
        // goes in calculated_kva.
        v["md_reading"] = text(data.ocrMdReading)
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
        v["overridden_ocr_reading"] = null         // decided: NULL
        v["changed_by"] = null                     // decided: NULL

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
     * Latitude / longitude cut to 6 decimals (numeric(9,6)), e.g. 25.59409512345 -> 25.594095.
     * Cut, not rounded. Text that is not a number is kept for the validator to report.
     */
    fun coordinate(value: String?): String? {
        val t = text(value) ?: return null
        val number = t.toBigDecimalOrNull() ?: return t
        return number.setScale(6, RoundingMode.DOWN).toPlainString()
    }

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
