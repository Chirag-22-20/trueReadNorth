package com.sujanix.truereadlink.data.remote

import com.sujanix.truereadlink.data.local.entity.SectionData
import com.sujanix.truereadlink.data.model.LoginData
import com.sujanix.truereadlink.data.model.MrSubDivRequest
import com.sujanix.truereadlink.data.model.MrSubdivResponse
import com.sujanix.truereadlink.data.remote.request.MeterDataRemote
import com.sujanix.truereadlink.data.remote.request.MrId
import com.sujanix.truereadlink.data.remote.request.PastStatusRequest
import com.sujanix.truereadlink.data.remote.request.S3BatchPayload
import com.sujanix.truereadlink.data.remote.response.*
import okhttp3.MultipartBody
import okhttp3.RequestBody
import retrofit2.Response
import retrofit2.http.*

/**
 * Interface representing the User API for handling consumer and user-related operations.
 */
interface UserApi {

    /**
     * Adds a new consumer with the provided meter data.
     *
     * @param [MeterData] The data of the meter to be added.
     * @return [AddConsumerResponse] The response after adding the consumer.
     */
    @Multipart
    @POST("consumers/")//    @POST("api/index.php")
//    @POST("consumers_test_new/")//    @POST("api/index.php")
    suspend fun addConsumer(
        @Part ("ofc_discom") board: RequestBody,
        @Part("ofc_zone") zone: RequestBody,
        @Part("ofc_circle") circle:RequestBody,
        @Part("ofc_division") division: RequestBody,
        @Part("ofc_sub_div_code") subDivCode:RequestBody,
        @Part("ofc_subdivision") subDivision:RequestBody,
        @Part("ofc_section") section:RequestBody,
        @Part("mr_unit") mrU:RequestBody,
        @Part("bl_area_code") areaCode:RequestBody,
        @Part("bl_agnc_type") agencyId:RequestBody,
        @Part("bl_agnc_name") agencyName:RequestBody,
        @Part("mr_id") mrId:RequestBody,
        @Part("mr_ph_no") mrPhoneNo:RequestBody,
        @Part("cons_ac_no") consumerNo:RequestBody,
        @Part("cons_name") consumerName:RequestBody,
//        @Part("cons_address") consumerAddress:RequestBody
//        @Part("cons_ph_no") consumerPhoneNo:RequestBody
//        @Part("cons_vill_name") villageName:RequestBody
//        @Part("cons_fdr_name") feederCode:RequestBody
//        @Part("con_dtc") dtc:RequestBody
        @Part("con_trf_cat") trafficCategory:RequestBody,
        @Part("con_mtr_sl_no") meterNo:RequestBody,
        @Part("con_mtr_phs") phase:RequestBody,
//        @Part("rdng_inc_deci") readingDecimal:RequestBody
        @Part("rdng_req_val") readingRequiredValue:RequestBody,
        @Part("prev_rdng") prevReading:RequestBody,
        @Part("prev_md") prevMdReading:RequestBody,
        @Part("prev_pf_rdng") prevPfReading:RequestBody,
        @Part("prev_rdng_date") prevReadingDate:RequestBody,
        @Part("prev_bl_mnth") prevBillMonth:RequestBody,
        @Part("prev_rdng_status") prevReadingStatus:RequestBody,
        @Part("bl_mnth") billMonth:RequestBody,
        @Part("rdng_date") readingDate:RequestBody,
        @Part("geo_lat") latitude:RequestBody,
        @Part("geo_long") longitude:RequestBody,
        @Part("prsnt_mtr_status") meterStatus:RequestBody,
        @Part("abnormality") abnormality:RequestBody,
        @Part("mr_rmrk") mrRemark:RequestBody,
//        @Part("mtr_excep_img") meterException:RequestBody
        @Part("rdng_ocr_status") OcrStatus:RequestBody,
        @Part("prsnt_ocr_rdng") kwhStatus:RequestBody,
        @Part("prsnt_rdng") kwhReading:RequestBody,
        @Part("prsnt_rdng_ocr_excep") kwhException:RequestBody,

        @Part("rdng_img") kwhImage:RequestBody,

        @Part("ocr_md_status") MdStatus:RequestBody,
        @Part("prsnt_md_rdng_ocr") mdReading:RequestBody,
        @Part("prsnt_md_rdng") mdManualReading:RequestBody,
        @Part("md_ocr_excep") mdException:RequestBody,

        @Part("md_img") mdImage:RequestBody,

        @Part("ocr_pf_status") PfStatus:RequestBody,
        @Part("ocr_pf_reading") pfReading:RequestBody,
        @Part("pf_manual_reading") pfManualReading:RequestBody,
        @Part("pf_ocr_exception") pfException:RequestBody,

        @Part("pf_image") pfImage:RequestBody,

        @Part("ai_mdl_ver") OCRModelVersion:RequestBody,
        @Part("ph_name") phoneName:RequestBody,
        @Part("cmra_res") camResolution:RequestBody,
        @Part("andr_ver") androidVersion:RequestBody,
        @Part("data_sync_date") syncDate:RequestBody,
        @Part("qc_req") qcReq:RequestBody,
        @Part("ba_cons_id") baConsumerId:RequestBody,
        @Part("ba_ac_id") baAccId:RequestBody,
        @Part("ba_prsnt_rdng_status") baPresentReadingStatus:RequestBody,
        @Part("ba_mrc") baMrc:RequestBody,
        @Part("ba_mru") baMru:RequestBody,
        @Part("ba_subdiv") baSubDiv:RequestBody,
        @Part("ba_div") baDiv:RequestBody,
        @Part("ba_agnc_id") baAgencyId:RequestBody,
        @Part("ba_bl_id") baBillId:RequestBody,
        @Part("ba_bl_date") baBillDate:RequestBody,
        @Part("ba_prev_rdng_status") baPrevReadingStatus:RequestBody,
        @Part("qc_done") qcDone:RequestBody,
        @Part("qc_done_user_id") qcDoneUserId:RequestBody,
        @Part("qc_date") qcDate:RequestBody,
        @Part("qc_flag") qcFlag:RequestBody,
        @Part("qc_rmrk") qcRemark:RequestBody,
        @Part("ai_retrain") aiRetain:RequestBody,
        @Part("is_object_meter") isMeter: RequestBody,
        @Part("mr_success_feedback") mrSuccessFeedback: RequestBody,
        @Part("reading_parameter_type") readingTypeException: RequestBody,
        @Part("md_reading_parameter_type") mdReadingTypeException: RequestBody,
        @Part("pf_reading_parameter_type") pfReadingTypeException: RequestBody,
        @Part("rdng_ocr_status_changed_by") rdngOcrStatusChangedBy: RequestBody,
        @Part("prsnt_rdng_ocr_odv") prsntRdngOcrOdv: RequestBody,
        @Part("rdng_ocr_status_odv") rdngOcrStatusOdv: RequestBody,
        @Part("prsnt_ocr_excep_old_values") prsntRdngOcrExcepOd: RequestBody

    ): AddConsumerResponse

    /**
     * Uploads a bulk list of consumers.
     *
     * @param bulkConsumer A list of [MeterDataRemote] representing the consumers to be added.
     * @return [AddConsumerResponse] The response after uploading the consumers.
     */
    @POST("consumers_bulk/")
    suspend fun uploadBulkConsumer(
        @Body bulkConsumer: List<MeterDataRemote>
    ): AddConsumerResponse
//
//    @POST("consumers_batch/")
//    suspend fun uploadBulkS3Consumer(
//        @Body bulkConsumer: List<S3BatchPayload>
//    ): AddConsumerResponse

    /**
     * Registers a new user with the provided registration data.
     *
     * @param register The registration data.
     * @return [ApiResponse] The response of the registration, containing no data on success.
     */
    @POST("register/")
    suspend fun registerUser(
        @Body register: RegisterData
    ) : ApiResponse<Nothing>

    /**
     * Logs in a user with the provided login data.
     *
     * @param loginData The data for logging in the user.
     * @return [LoginResponse] The response containing user authentication details.
     */
    @POST("login/")
    suspend fun loginUser(
        @Body loginData: LoginData
    ) : LoginResponse

    /**
     * Retrieves section data.
     *
     * @return A list of [SectionData] representing the sections.
     */
    @GET("getofficedatalist")
    suspend fun getSectionData(): List<SectionData>

    /**
     * Checks if the provided image is a spoof.
     *
     * @param image The image to be checked.
     * @return [SpoofResponse] The response indicating if the image is a spoof.
     */
    @Multipart
    @POST("spoof/")
    suspend fun isImageSpoof(
        @Part image: MultipartBody.Part
    ): SpoofResponse

    /**
     * Checks the past status of a consumer based on the provided consumer number.
     *
     * @param consumerNo The consumer number for checking past status.
     * @return [PastStatusResponse] The response containing the past status information.
     */
    @POST("cons_prev_status_check/")
    suspend fun checkPastStatus(
        @Body consumerNo: PastStatusRequest
    ): PastStatusResponse

    /**
     * Triggers a spoof image check.
     *
     * @return [TriggerResponse] The response from triggering the spoof check.
     */
    @GET("spoofimagecheck/")
    suspend fun spoofTrigger(): TriggerResponse

    /**
     * Triggers the original image process based on the provided meter reader ID.
     *
     * @param mrId The meter reader ID for triggering the original image process.
     * @return [TriggerResponse] The response from triggering the original image process.
     */
    @POST("originalimageApi/")
    suspend fun originalImageTrigger(
        @Body mrId: MrId
    ): TriggerResponse

    @POST("consumers_bulk_logs/")
    suspend fun uploadLogs(
        @Body logs: List<LogsRequest>
    ): LogsResponse

    @POST("get_mr_subdiv/")
    suspend fun getMrSubdiv(
        @Body request: MrSubDivRequest
    ): Response<MrSubdivResponse>
}