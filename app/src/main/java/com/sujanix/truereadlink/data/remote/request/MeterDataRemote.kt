package com.sujanix.truereadlink.data.remote.request

/**
 * Represents data for a meter reading to be sent to a remote service.
 *
 * This data class is used to encapsulate various details related to meter readings,
 * including metadata, readings, and configuration parameters.
 *
 * @property abnormality Describes any abnormalities detected during the meter reading process.
 * @property ai_mdl_ver The version of the AI model used for the reading.
 * @property ai_retrain Indicates whether AI model retraining is required.
 * @property andr_ver The version of the Android operating system on the device.
 * @property ba_ac_id Billing account ID associated with the meter.
 * @property ba_agnc_id Billing agency ID associated with the meter.
 * @property ba_bl_date Date of the billing.
 * @property ba_bl_id Billing ID for the meter.
 * @property ba_cons_id Consumer ID for the billing account.
 * @property ba_div Division code for the billing.
 * @property ba_mrc Meter reading code for billing.
 * @property ba_mru Meter reading unit code for billing.
 * @property ba_prev_rdng_status Status of the previous reading for billing.
 * @property ba_prsnt_rdng_status Status of the current reading for billing.
 * @property ba_subdiv Subdivision code for billing.
 * @property bl_agnc_name Name of the billing agency.
 * @property bl_agnc_type Type of the billing agency.
 * @property bl_area_code Area code for billing.
 * @property bl_mnth Billing month.
 * @property cmra_res Camera resolution used for capturing meter images.
 * @property con_mtr_phs Phase of the meter.
 * @property con_mtr_sl_no Serial number of the meter.
 * @property con_trf_cat Tariff category for the consumer.
 * @property cons_ac_no Consumer account number.
 * @property cons_name Name of the consumer.
 * @property data_sync_date Date when the data was last synchronized.
 * @property geo_lat Latitude of the meter location.
 * @property geo_long Longitude of the meter location.
 * @property is_object_meter Indicates whether the meter is an object meter.
 * @property md_img Image associated with the maximum demand reading.
 * @property md_ocr_excep OCR exceptions related to the maximum demand reading.
 * @property md_reading_parameter_type Parameter type for the maximum demand reading.
 * @property mr_id Meter reading ID.
 * @property mr_ph_no Phone number of the meter reader.
 * @property mr_rmrk Remark associated with the meter reading.
 * @property mr_success_feedback Feedback on the success of the meter reading.
 * @property mr_unit Unit of measurement for the meter reading.
 * @property ocr_md_status OCR status for the maximum demand reading.
 * @property ocr_pf_reading OCR reading for the power factor.
 * @property ocr_pf_status OCR status for the power factor.
 * @property ofc_circle Circle code of the office.
 * @property ofc_discom Discom code of the office.
 * @property ofc_division Division code of the office.
 * @property ofc_section Section code of the office.
 * @property ofc_sub_div_code Sub-division code of the office.
 * @property ofc_subdivision Sub-division name of the office.
 * @property ofc_zone Zone code of the office.
 * @property pf_image Image associated with the power factor reading.
 * @property pf_manual_reading Manual reading of the power factor.
 * @property pf_ocr_exception OCR exceptions related to the power factor reading.
 * @property pf_reading_parameter_type Parameter type for the power factor reading.
 * @property ph_name Phone maker of the device used for reading.
 * @property prev_bl_mnth Previous billing month.
 * @property prev_md Previous maximum demand reading.
 * @property prev_pf_rdng Previous power factor reading.
 * @property prev_rdng Previous meter reading.
 * @property prev_rdng_date Date of the previous meter reading.
 * @property prev_rdng_status Status of the previous meter reading.
 * @property prsnt_md_rdng Present maximum demand reading.
 * @property prsnt_md_rdng_ocr OCR reading for the present maximum demand.
 * @property prsnt_mtr_status Status of the present meter.
 * @property prsnt_ocr_excep_old_values Previous OCR exceptions.
 * @property prsnt_ocr_rdng Present OCR reading.
 * @property prsnt_rdng Present meter reading.
 * @property prsnt_rdng_ocr_excep OCR exceptions related to the present meter reading.
 * @property prsnt_rdng_ocr_odv OCR reading deviations for the present meter reading.
 * @property qc_date Date when quality control was performed.
 * @property qc_done Indicates whether quality control was done.
 * @property qc_done_user_id ID of the user who performed the quality control.
 * @property qc_flag Flag indicating the status of quality control.
 * @property qc_req Indicates whether quality control is required.
 * @property qc_rmrk Remark associated with the quality control.
 * @property rdng_date Date when the reading was taken.
 * @property rdng_img Image associated with the reading.
 * @property rdng_ocr_status OCR status of the reading.
 * @property rdng_ocr_status_changed_by Person or system that changed the OCR status.
 * @property rdng_ocr_status_odv OCR status deviations.
 * @property rdng_req_val Requested reading value.
 * @property reading_parameter_type Type of the reading parameter.
 */
data class MeterDataRemote(
//    Remove this before production

    val abnormality: String = "",
    val ai_mdl_ver: String = "",
    val ai_retrain: String = "",
    val andr_ver: String = "",
    val ba_ac_id: String = "",
    val ba_agnc_id: String = "",
    val ba_bl_date: String = "",
    val ba_bl_id: String = "",
    val ba_cons_id: String = "",
    val ba_div: String = "",
    val ba_mrc: String = "",
    val ba_mru: String = "",
    val ba_prev_rdng_status: String = "",
    val ba_prsnt_rdng_status: String = "",
    val ba_subdiv: String = "",
    val bl_agnc_name: String = "",
    val bl_agnc_type: String = "",
    val bl_area_code: String = "",
    val bl_mnth: String = "",
    val cmra_res: String = "",
    val con_mtr_phs: String = "",
    val con_mtr_sl_no: String = "",
    val con_trf_cat: String = "",
    val cons_ac_no: String = "",
    val cons_name: String = "",
    val data_sync_date: String = "",
    val geo_lat: String = "",
    val geo_long: String = "",
    val is_object_meter: String = "",
    val md_img: String = "",
    val md_ocr_excep: String = "",
    val md_reading_parameter_type: String = "",
    val mr_id: String = "",
    val mr_ph_no: String = "",
    val mr_rmrk: String = "",
    val mr_success_feedback: String = "",
    val mr_unit: String = "",
    val ocr_md_status: String = "",
    val ocr_pf_reading: String = "",
    val ocr_pf_status: String = "",
    val ofc_circle: String = "",
    val ofc_discom: String = "",
    val ofc_division: String = "",
    val ofc_section: String = "",
    val ofc_sub_div_code: String = "",
    val ofc_subdivision: String = "",
    val ofc_zone: String = "",
    val pf_image: String = "",
    val pf_manual_reading: String = "",
    val pf_ocr_exception: String = "",
    val pf_reading_parameter_type: String = "",
    val ph_name: String = "",
    val prev_bl_mnth: String = "",
    val prev_md: String = "",
    val prev_pf_rdng: String = "",
    val prev_rdng: String = "",
    val prev_rdng_date: String = "",
    val prev_rdng_status: String = "",
    val prsnt_md_rdng: String = "",
    val prsnt_md_rdng_ocr: String = "",
    val prsnt_mtr_status: String = "",
    val prsnt_ocr_excep_old_values: String = "",
    val prsnt_ocr_rdng: String = "",
    val prsnt_rdng: String = "",
    val prsnt_rdng_ocr_excep: String = "",
    val prsnt_rdng_ocr_odv: String = "",
    val qc_date: String = "",
    val qc_done: String = "",
    val qc_done_user_id: String = "",
    val qc_flag: String = "",
    val qc_req: String = "",
    val qc_rmrk: String = "",
    val rdng_date: String = "",
    val rdng_img: String = "",
    val rdng_ocr_status: String = "",
    val rdng_ocr_status_changed_by: String = "",
    val rdng_ocr_status_odv: String = "",
    val rdng_req_val: String = "",
    val reading_parameter_type: String = "",
    val kvah_rdng:String = "",
    val kvah_img:String = "",
    val is_spoofed : Boolean = false,
    val ekwh_img : String = "",
    val ekwh_ocr_rdng : String = "",
    val ekwh_manual_rdng : String = "",
    val ekvah_img : String = "",
    val ekvah_ocr_rdng : String = "",
    val ekvah_manual_rdng : String = "",
//    val office_local : String = "",
    val kvah_manual : String = "",
    val calculatedkvah : String = "",
    val calculatedkva : String = ""
)

data class S3BatchPayload(
    val batch_id: String,
    val device_id: String,
    val app_version: String,
    val uploaded_at: String,
    val record_count: Int,
    val records: List<S3Record>
)

data class S3Record(
    val consumer_account_no: String,
    val section_code: String,
    val read_at: String,
    val discom: String,

    val reader_code: String,
    val agency_code: String?,
    val billing_area_code: String,

    val consumer_name: String,
    val tariff_category: String,
    val meter_serial_no: String,
    val meter_type: String,
    val meter_phase_code : String,
    val meter_multiplication_factor : Int,

    val previous_read_date: String?,
    val previous_reading: Int?,

    val meter_status_code: String?,

    val kwh_reading: Int?,
    val kwh_ocr_reading: Int?,
    val kwh_ocr_status_code: String?,
    val kwh_ocr_exception_code: String?,
    val kwh_img_key: String?,
    val kwh_parameter_type: String?,
    val kwh_img_check_code: String?,

    val reader_remark: String?,
    val abnormality_code: String?,
    val latitude: Double?,
    val longitude: Double?,
    val is_spoofed: Boolean,
    val change_type: Int?,
    val synced_at: String?,

    val md_reading: Double?,
    val md_ocr_reading: Double?,
    val md_ocr_status: String?,
    val md_img_key: String?,
    val md_parameter_type: String?,
    val md_ocr_exception_code : String?,

    val pf_reading: Double?,
    val pf_ocr_reading: Double?,
    val pf_ocr_status: String?,
    val pf_img_key: String?,
    val pf_parameter_type: String?,
    val pf_ocr_exception_code : String?,

    val kvah_reading: Int?,
    val kvah_ocr_reading: Int?,
    val kvah_ocr_status: String?,
    val kvah_img_key: String?,
    val kvah_parameter_type : String,
    val kvah_ocr_exception_code : String?,
    val calculated_kvah: Int?,
    val calculated_kva: Int?,

    val office: S3Office,
    val agency: S3Agency,
    val reader: S3Reader
)

data class S3Office(
    val zone_name: String,
    val circle_name: String,
    val division_name: String,
    val subdivision_name: String,
    val subdivision_code: String
)

data class S3Agency(
    val agency_name: String,
    val agency_type: String
)

data class S3Reader(
    val phone_no: String
)