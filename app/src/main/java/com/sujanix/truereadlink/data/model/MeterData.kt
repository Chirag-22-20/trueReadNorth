package com.sujanix.truereadlink.data.model

import android.util.Log
import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey
import com.sujanix.truereadlink.data.remote.request.MeterDataRemote
import com.sujanix.truereadlink.data.remote.request.S3Agency
import com.sujanix.truereadlink.data.remote.request.S3Office
import com.sujanix.truereadlink.data.remote.request.S3Reader
import com.sujanix.truereadlink.data.remote.request.S3Record
import com.sujanix.truereadlink.utils.toDateExit
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * Represents the data related to a meter in the database.
 *
 * This data class contains various attributes related to meter readings, consumer information,
 * and billing details. It is used to store and retrieve meter data in the local database.
 *
 * @property id The unique identifier for the meter data entry. Auto-generated.
 * @property isPushed Indicates whether the data has been pushed to a remote server.
 * @property descom The distribution company.
 * @property zone The zone where the meter is located.
 * @property circle The circle in the zone.
 * @property division The division in the zone.
 * @property subDivisionCode The code for the subdivision.
 * @property subDivision The name of the subdivision.
 * @property section The section where the meter is installed.
 * @property mrUnit The unit of measurement for the meter reading.
 * @property areaCode The code for the area.
 * @property billingAgencyType The type of billing agency.
 * @property billingAgencyName The name of the billing agency.
 * @property mrId The meter reader's identifier.
 * @property mrPhone The phone number of the meter reader.
 * @property consumerAcNo The consumer account number.
 * @property consumerName The name of the consumer.
 * @property consumerAddress The address of the consumer.
 * @property consumerPhone The phone number of the consumer.
 * @property villageName The name of the village.
 * @property feederName The name of the feeder.
 * @property dtc Indicates if the meter is an object meter.
 * @property tariffCategory The tariff category for the consumer.
 * @property meterNo The meter number.
 * @property meterPhase The phase of the meter.
 * @property meterMultiplicationFactor The multiplication factor of the meter.
 * @property decimalReading Indicates if decimal readings are included.
 * @property preReadingUnit The unit for the previous reading.
 * @property preReading The previous reading value.
 * @property preMdReading The previous MD reading.
 * @property prevPfReading The previous PF reading.
 * @property prevReadingDate The date of the previous reading.
 * @property prevReadingStatus The status of the previous reading.
 * @property billingMonth The billing month.
 * @property readingDate The date of the current reading.
 * @property latitude The latitude of the meter's location.
 * @property longitude The longitude of the meter's location.
 * @property presentMeterStatus The current status of the meter.
 * @property abnormality Any abnormalities detected.
 * @property mrRemark Any remarks from the meter reader.
 * @property ocrKwhStatus The OCR status for KWH.
 * @property ocrKwhReading The OCR reading for KWH.
 * @property kwhManualReading The manual reading for KWH.
 * @property kwhOcrException The OCR exception for KWH.
 * @property kwhImage The image path for KWH.
 * @property ocrMdStatus The OCR status for MD.
 * @property ocrMdReading The OCR reading for MD.
 * @property mdManualReading The manual reading for MD.
 * @property mdOcrException The OCR exception for MD.
 * @property mdImage The image path for MD.
 * @property ocrPfStatus The OCR status for PF.
 * @property presentPf The present PF reading.
 * @property pfManualReading The manual PF reading.
 * @property pfOcrException The OCR exception for PF.
 * @property pfImage The image path for PF.
 * @property modelVersion The version of the model used.
 * @property phoneMaker The manufacturer of the phone used.
 * @property cameraResolution The resolution of the camera used.
 * @property androidVersion The Android version of the device.
 * @property dataSyncDate The date when the data was last synchronized.
 * @property qcRequired Indicates if quality control is required.
 * @property BaConsumerID The billing application consumer ID.
 * @property BA_AccountID The billing application account ID.
 * @property BA_PresentReadingStatus The billing application present reading status.
 * @property BA_MRC The billing application MRC.
 * @property BA_MRU The billing application MRU.
 * @property BA_SubDiv The billing application subdivision.
 * @property BA_Div The billing application division.
 * @property BA_Latitude The billing application latitude.
 * @property BA_Longitude The billing application longitude.
 * @property BA_AgencyID The billing application agency ID.
 * @property BA_Bill_ID The billing application bill ID.
 * @property BA_Bill_DATE The billing application bill date.
 * @property BA_PreviousReadingStatus The billing application previous reading status.
 */
@Entity(tableName = "meter_table")
data class MeterData(
    @PrimaryKey(autoGenerate = true)
    val id: Int = 0,

    @ColumnInfo(name = "isPushed")
    var isPushed: Boolean = false,

    @ColumnInfo(name = "isS3Pushed", defaultValue = "0")
    var isS3Pushed: Boolean = false,

    @ColumnInfo(name = "descom")
    val descom: String = "",

    @ColumnInfo(name = "zone")
    val zone: String = "",

    @ColumnInfo(name = "circle")
    val circle: String = "",

//    @ColumnInfo(name = "division_code")
//    val divisionCode: String = "",

    @ColumnInfo(name = "division")
    val division: String = "",

    @ColumnInfo(name = "subdivision_code")
    val subDivisionCode: String = "",

    @ColumnInfo(name = "subdivision")
    val subDivision: String = "",

    @ColumnInfo(name = "section")
    val section: String = "",

    @ColumnInfo(name = "mr_unit")
    val mrUnit: String = "",

    @ColumnInfo(name = "area_code")
    val areaCode: String = "",

    @ColumnInfo(name = "billing_agency_type")
    val billingAgencyType: String = "",

    @ColumnInfo(name = "billing_agency_name")
    val billingAgencyName: String = "",

    @ColumnInfo(name = "mr_id")
    val mrId: String = "",

    @ColumnInfo(name = "mr_phone")
    val mrPhone: String = "",

    @ColumnInfo(name = "consumer_ac_no")
    val consumerAcNo: String = "",

    @ColumnInfo(name = "consumer_name")
    val consumerName: String = "",

    @ColumnInfo(name = "consumer_address")
    val consumerAddress: String = "",

    @ColumnInfo(name = "consumer_phone")
    val consumerPhone: String = "",

    @ColumnInfo(name = "village_name")
    val villageName: String = "",

    @ColumnInfo(name = "feeder_name")
    val feederName: String = "",

    @ColumnInfo(name = "dtc")
    val dtc: String = "",

    @ColumnInfo(name = "tariff_category")
    val tariffCategory: String = "",

    @ColumnInfo(name = "meter_no")
    val meterNo: String = "",

    @ColumnInfo(name = "meter_phase")
    val meterPhase: String = "",

    @ColumnInfo(name = "meter_multiplication_factor")
    val meterMultiplicationFactor: String = "",

    @ColumnInfo(name = "include_decimal_reading")
    val decimalReading: String = "No",

    @ColumnInfo(name = "pre_reading_unit")
    val preReadingUnit: String = "",

    @ColumnInfo(name = "pre_reading")
    val preReading: String = "",

    @ColumnInfo(name = "pre_md_unit")
    val preMdReading: String = "",

    @ColumnInfo(name = "prev_pf_reading")
    val prevPfReading: String = "",

    @ColumnInfo(name = "prev_reading_date")
    val prevReadingDate: String = "",

    @ColumnInfo(name = "prev_reading_status")
    val prevReadingStatus: String = "",

    //To Billing App
    @ColumnInfo(name = "billing_month")
    val billingMonth: String = "",

    @ColumnInfo(name = "reading_date")
    val readingDate: String = "",

    @ColumnInfo(name = "latitude")
    val latitude: String = "",

    @ColumnInfo(name = "longitude")
    val longitude: String = "",

    @ColumnInfo(name = "present_meter_status")
    var presentMeterStatus: String = "",

    @ColumnInfo(name = "abnormality")
    var abnormality: String = "",

    @ColumnInfo(name = "mr_remark")
    val mrRemark: String = "",

    @ColumnInfo(name = "ocr_kwh_status")
    var ocrKwhStatus: String = "",

    @ColumnInfo(name = "ocr_kwh_reading")
    val ocrKwhReading: String = "",

    @ColumnInfo(name = "ocrEKwhReading")
    val ocrEKwhReading: String = "",

    @ColumnInfo(name = "ocrEKvahReading")
    val ocrEKvahReading: String = "",

    //this one to be send to billing app
    @ColumnInfo(name = "kwh_manual_reading")
    val kwhManualReading: String = "",

    @ColumnInfo(name = "ekwhManualReading")
    val ekwhManualReading: String = "",

    @ColumnInfo(name = "eKvahManualReading")
    val eKvahManualReading: String = "",

    @ColumnInfo(name = "kwh_ocr_exception")
    var kwhOcrException: String = "",

    @ColumnInfo(name = "kwh_image")
    var kwhImage: String = "",

    @ColumnInfo(name = "ocr_md_status")
    var ocrMdStatus: String = "",

    @ColumnInfo(name = "ocr_md_reading")
    val ocrMdReading: String = "",

    //this one to be send to billing app
    @ColumnInfo(name = "md_manual_reading")
    val mdManualReading: String = "",

    @ColumnInfo(name = "md_ocr_exception")
    var mdOcrException: String = "",

    @ColumnInfo(name = "md_image")
    var mdImage: String = "",

    @ColumnInfo(name = "ocr_pf_status")
    var ocrPfStatus: String = "",

    @ColumnInfo(name = "present_pf")
    val presentPf: String = "",

    @ColumnInfo(name = "pf_manual_reading")
    val pfManualReading: String = "",

    @ColumnInfo(name = "pf_ocr_exception")
    var pfOcrException: String = "",

    @ColumnInfo(name = "pf_image")
    var pfImage: String = "",

    @ColumnInfo(name = "model_version")
    val modelVersion: String = "",

    @ColumnInfo(name = "phone_maker")
    val phone_maker: String = "",

    @ColumnInfo(name = "camera_resolution")
    val cameraResolution: String = "",

    @ColumnInfo(name = "android_version")
    val androidVersion: String = "",

    @ColumnInfo(name = "data_sync_data")
    val dataSyncDate: String = "",

    @ColumnInfo(name = "qc_required")
    val qcRequired: String = "Yes",

    @ColumnInfo(name = "BA_ConsumerID")
    val BaConsumerID: String = "",

    @ColumnInfo(name = "BA_AccountID")
    val BA_AccountID: String = "",

    @ColumnInfo(name = "BA_PresentReadingStatus")
    val BA_PresentReadingStatus: String = "",

    @ColumnInfo(name = "BA_MRC")
    val BA_MRC: String = "",

    @ColumnInfo(name = "BA_MRU")
    val BA_MRU: String = "",

    @ColumnInfo(name = "BA_SubDiv")
    val BA_SubDiv: String = "",

    @ColumnInfo(name = "BA_Div")
    val BA_Div: String = "",

    @ColumnInfo(name = "BA_Latitude")
    val BA_Latitude: String = "",

    @ColumnInfo(name = "BA_Longitude")
    val BA_Longitude: String = "",

    @ColumnInfo(name = "BA_AgencyID")
    val BA_AgencyID: String = "",

    @ColumnInfo(name = "BA_Bill_ID")
    val BA_Bill_ID: String = "",

    @ColumnInfo(name = "BA_Bill_DATE")
    val BA_Bill_DATE: String = "",

    @ColumnInfo(name = "BA_PreviousReadingStatus")
    val BA_PreviousReadingStatus: String = "",

    @ColumnInfo(name = "Kvah_Reading" , defaultValue = "")
    val Kvah_Reading: String = "",

    @ColumnInfo(name = "Kvah_Image" , defaultValue = "")
    var Kvah_Image: String = "",

    @ColumnInfo(name = "eKvah_Image" , defaultValue = "")
    var eKvah_Image: String = "",

    @ColumnInfo(name = "eKwh_Image" , defaultValue = "")
    var eKwh_Image: String = "",

    @ColumnInfo(name = "manualKvah" , defaultValue = "")
    var manualKvah: String = "",

    @ColumnInfo(name = "calculatedKva" , defaultValue = "")
    var calculatedKva: String = "",

    @ColumnInfo(name = "calculatedKvah" , defaultValue = "")
    var calculatedKvah: String = "",



    @ColumnInfo(defaultValue = "0")
    val isSpoof : Boolean = false,
)

/**
 * Converts a `MeterData` instance to a `MeterDataRemote` instance for remote communication.
 *
 * This extension function maps the local database representation of meter data to a remote data model,
 * adjusting or formatting values as necessary. It also handles splitting and parsing certain fields
 * to build the remote data representation.
 *
 * @return A `MeterDataRemote` instance populated with data from the current `MeterData` instance.
 */


fun String.toIsoDateTime(): String {
    return Instant.ofEpochMilli(this.toLong())
        .atZone(ZoneId.of("Asia/Kolkata"))
        .format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss.SSSXXX"))
}
fun MeterData.toMeterDataRemote(): MeterDataRemote {

    var parameterDetectedAll = ""
    var parameterDetected = ""
    if(consumerAddress != ""){
        val readingTypeExceptionsList = consumerAddress.split("@")
        if(readingTypeExceptionsList.size > 1) {
            parameterDetected = readingTypeExceptionsList[0]
            parameterDetectedAll = readingTypeExceptionsList[1]
        } else {
            parameterDetected = readingTypeExceptionsList[0]
        }
    }
    var prsntRdngOcrExcepOd = ""
    var rdngOcrStatusOdv = ""
    var prsntRdngOcrOdv = ""
    var rdngOcrStatusChangedBy = ""
    if (preMdReading != "") {
        // Expected "changedBy,ocrOdv,statusOdv,exceptionOd". Older builds stored other values
        // here (e.g. "digital"); indexing those crashed the upload and blocked every pending
        // reading behind this one. Anything else is ignored.
        val updateDetails = preMdReading.split(",")
        if (updateDetails.size >= 4) {
            rdngOcrStatusChangedBy = updateDetails[0]
            prsntRdngOcrOdv = updateDetails[1]
            rdngOcrStatusOdv = updateDetails[2]
            prsntRdngOcrExcepOd = updateDetails[3]
        } else {
            Log.w("MeterData", "Ignoring malformed status-change details '$preMdReading' for $consumerAcNo")
        }
    }

    return MeterDataRemote(
//        Remove this before production
        ofc_discom = descom,
        ofc_zone = zone,
        ofc_circle = circle,
        ofc_division = division,
        ofc_sub_div_code = subDivisionCode,
        ofc_subdivision = subDivision,
        ofc_section = section,
        mr_unit = mrUnit,
        bl_area_code = areaCode,
        bl_agnc_type = billingAgencyType,
        bl_agnc_name = billingAgencyName,
        mr_id = mrId,
        mr_ph_no = mrPhone,
        cons_ac_no = consumerAcNo,
        cons_name = consumerName,
        con_trf_cat = tariffCategory,
        con_mtr_sl_no = meterNo,
        con_mtr_phs = meterPhase,
        rdng_req_val = preReadingUnit,
        prev_rdng = preReading,
        prev_md = parameterDetectedAll,
        prev_pf_rdng = prevPfReading,
        prev_rdng_date = prevReadingDate,
        prev_bl_mnth = billingMonth,
        prev_rdng_status = prevReadingStatus,
        bl_mnth = readingDate,
        rdng_date = readingDate.toDateExit(),
        geo_lat = latitude,
        geo_long = longitude,
        prsnt_mtr_status = presentMeterStatus,
        abnormality = abnormality,
        mr_rmrk = mrRemark,
        rdng_ocr_status = ocrKwhStatus,
        prsnt_ocr_rdng = ocrKwhReading,
        prsnt_rdng = kwhManualReading,
        prsnt_rdng_ocr_excep = kwhOcrException,
        rdng_img = kwhImage,
        ocr_md_status = ocrMdStatus,
        prsnt_md_rdng_ocr = ocrMdReading,
        prsnt_md_rdng = mdManualReading,
        md_ocr_excep = mdOcrException,
        md_img = mdImage,
        ocr_pf_status = ocrPfStatus,
        ocr_pf_reading = presentPf,
        pf_manual_reading = pfManualReading,
        pf_ocr_exception = pfOcrException,
        pf_image = pfImage,
        ai_mdl_ver = modelVersion,
        ph_name = phone_maker,
        cmra_res = cameraResolution,
        andr_ver = androidVersion,
        data_sync_date = System.currentTimeMillis().toString().toDateExit(),
        qc_req = qcRequired,
        ba_cons_id = BaConsumerID,
        ba_ac_id = BA_AccountID,
        ba_prsnt_rdng_status = BA_PresentReadingStatus,
        ba_mrc = BA_MRC,
        ba_mru = BA_MRU,
        ba_subdiv = BA_SubDiv,
        ba_div = BA_Div,
        ba_agnc_id = BA_AgencyID,
        ba_bl_id = BA_Bill_ID,
        ba_bl_date = "",
        ba_prev_rdng_status = "",
        qc_done = "",
        qc_done_user_id = "",
        qc_date = "",
        qc_flag = "",
        qc_rmrk = "",
        ai_retrain = "",
        is_object_meter = dtc,
        mr_success_feedback = feederName,
        reading_parameter_type = parameterDetected,
        md_reading_parameter_type = consumerPhone,
        pf_reading_parameter_type = villageName,
        rdng_ocr_status_changed_by = rdngOcrStatusChangedBy,
        prsnt_rdng_ocr_odv = prsntRdngOcrOdv,
        rdng_ocr_status_odv = rdngOcrStatusOdv,
        prsnt_ocr_excep_old_values = prsntRdngOcrExcepOd,
        kvah_rdng = Kvah_Reading,
        kvah_img = Kvah_Image,
        is_spoofed = isSpoof,
        ekwh_img = eKwh_Image,
        ekwh_ocr_rdng = ocrEKwhReading,
        ekwh_manual_rdng = ekwhManualReading,
        ekvah_img = eKvah_Image,
        ekvah_ocr_rdng = ocrEKvahReading,
        ekvah_manual_rdng = eKvahManualReading,
        kvah_manual = manualKvah,
        calculatedkvah = calculatedKvah,
        calculatedkva = calculatedKva
    )
}

fun MeterData.toS3Record(): S3Record {

    return S3Record(

        consumer_account_no = consumerAcNo,

        section_code = section,

        read_at = readingDate.toIsoDateTime(),

        discom = descom,

        reader_code = mrId,

        agency_code = BA_AgencyID,

        billing_area_code = areaCode,

        consumer_name = consumerName,

        tariff_category = tariffCategory,

        meter_serial_no = meterNo,

        meter_type = BA_Bill_DATE,

        meter_phase_code = meterPhase,

        meter_multiplication_factor = 0,

        previous_read_date = prevReadingDate,

        previous_reading = preReading.toIntOrNull(),

        meter_status_code = presentMeterStatus,

        kwh_reading = kwhManualReading.toIntOrNull(),

        kwh_ocr_reading = ocrKwhReading.toIntOrNull(),

        kwh_ocr_status_code = ocrKwhStatus,

        kwh_ocr_exception_code =
            kwhOcrException,

        kwh_img_key =
            kwhImage,

        kwh_parameter_type = "",

        kwh_img_check_code = "",

        reader_remark =
            mrRemark,

        abnormality_code =
            abnormality,

        latitude = latitude.toDoubleOrNull(),

        longitude = longitude.toDoubleOrNull(),

        is_spoofed = isSpoof,

        change_type = 0,

        synced_at = dataSyncDate,

        md_reading =
            mdManualReading.toDoubleOrNull(),

        md_ocr_reading =
            ocrMdReading.toDoubleOrNull(),

        md_ocr_status =
            ocrMdStatus,

        md_img_key =
            mdImage,

        md_parameter_type = "",

        md_ocr_exception_code = mdOcrException,

        pf_reading =
            pfManualReading.toDoubleOrNull(),

        pf_ocr_reading =
            presentPf.toDoubleOrNull(),

        pf_ocr_status =
            ocrPfStatus,

        pf_img_key =
            pfImage,

        pf_parameter_type = "",

        pf_ocr_exception_code = pfOcrException,

        kvah_reading =
            manualKvah.toIntOrNull(),

        kvah_ocr_reading =
            Kvah_Reading.toIntOrNull(),

        kvah_ocr_status = BA_PreviousReadingStatus,

        kvah_img_key =
            Kvah_Image,

        kvah_parameter_type = "",

        kvah_ocr_exception_code = "",

        calculated_kvah = calculatedKvah.toIntOrNull(),

        calculated_kva = calculatedKva.toIntOrNull(),

        office = S3Office(
            zone_name = zone,
            circle_name = circle,
            division_name = division,
            subdivision_name = subDivision,
            subdivision_code = subDivisionCode
        ),

        agency = S3Agency(
            agency_name = billingAgencyName,
            agency_type = billingAgencyType
        ),

        reader = S3Reader(
            phone_no = mrPhone
        )
    )
}

