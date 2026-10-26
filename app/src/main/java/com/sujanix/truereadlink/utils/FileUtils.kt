package com.sujanix.truereadlink.utils

import com.sujanix.truereadlink.BuildConfig
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.exifinterface.media.ExifInterface
import com.amazonaws.auth.BasicAWSCredentials
import com.amazonaws.internal.StaticCredentialsProvider
import com.amazonaws.mobile.config.AWSConfiguration
import com.amazonaws.mobileconnectors.s3.transferutility.TransferListener
import com.amazonaws.mobileconnectors.s3.transferutility.TransferState
import com.amazonaws.mobileconnectors.s3.transferutility.TransferUtility
import com.amazonaws.regions.Region
import com.amazonaws.regions.Regions
import com.amazonaws.services.s3.AmazonS3Client
import com.sujanix.truereadlink.data.model.BillingData
import com.sujanix.truereadlink.data.model.MeterData
import java.io.File
import java.io.FileOutputStream
import java.io.FileWriter
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder


fun File.addCustomMetaData(json: String, orientation: String) {

    ExifInterface(this).apply {
        setAttribute(ExifInterface.TAG_USER_COMMENT, json)
        setAttribute(ExifInterface.TAG_ORIENTATION, orientation)
        saveAttributes()
    }
}

fun File.copyImage(file: File){
    if (!this.exists()) {
        Log.d("FATAL", "copyImage: file not exists")
        return
    }

//    val source: FileChannel? = FileInputStream(this).channel
//    val destination: FileChannel? = FileOutputStream(this).channel
//    if (destination != null && source != null) {
//        destination.transferFrom(source, 0, source.size())
//    }
//    source?.close()
//    destination?.close()

    this.copyTo(file, true)
}

fun Activity.exportCsv(list: List<MeterData>){
    val csvData = StringBuilder()
    csvData.append("id,isPushed,descom,zone,circle,division,subdivision_code,subdivision,section,mr_unit,area_code,billing_agency_type,billing_agency_name,mr_id,mr_phone,consumer_ac_no,consumer_name,consumer_address,consumer_phone,village_name,feeder_name,dtc,tariff_category,meter_no,meter_phase,meter_multiplication_factor,include_decimal_reading,pre_reading_unit,pre_reading,pre_md_unit,prev_pf_reading,prev_reading_date,prev_reading_status,billing_month,reading_date,latitude,longitude,present_meter_status,abnormality,mr_remark,ocr_kwh_status,ocr_kwh_reading,kwh_manual_reading,kwh_ocr_exception,kwh_image,ocr_md_status,ocr_md_reading,md_manual_reading,md_ocr_exception,md_image,ocr_pf_status,present_pf,pf_manual_reading,pf_ocr_exception,pf_image,model_version,phone_maker,camera_resolution,android_version,data_sync_data,qc_required,BA_ConsumerID,BA_AccountID,BA_PresentReadingStatus,BA_MRC,BA_MRU,BA_SubDiv,BA_Div,BA_Latitude,BA_Longitude,BA_AgencyID,BA_Bill_ID,BA_Bill_DATE,BA_PreviousReadingStatus\n") // CSV header

    for (meterData in list) {
        csvData.append(meterData.id).append(",")
            .append(meterData.isPushed).append(",")
            .append(meterData.descom).append(",")
            .append(meterData.zone).append(",")
            .append(meterData.circle).append(",")
            .append(meterData.division).append(",")
            .append(meterData.subDivisionCode).append(",")
            .append(meterData.subDivision).append(",")
            .append(meterData.section).append(",")
            .append(meterData.mrUnit).append(",")
            .append(meterData.areaCode).append(",")
            .append(meterData.billingAgencyType).append(",")
            .append(meterData.billingAgencyName).append(",")
            .append(meterData.mrId).append(",")
            .append(meterData.mrPhone).append(",")
            .append(meterData.consumerAcNo).append(",")
            .append(meterData.consumerName).append(",")
            .append(meterData.consumerAddress).append(",")
            .append(meterData.consumerPhone).append(",")
            .append(meterData.villageName).append(",")
            .append(meterData.feederName).append(",")
            .append(meterData.dtc).append(",")
            .append(meterData.tariffCategory).append(",")
            .append(meterData.meterNo).append(",")
            .append(meterData.meterPhase).append(",")
            .append(meterData.meterMultiplicationFactor).append(",")
            .append(meterData.decimalReading).append(",")
            .append(meterData.preReadingUnit).append(",")
            .append(meterData.preReading).append(",")
            .append(meterData.preMdReading).append(",")
            .append(meterData.prevPfReading).append(",")
            .append(meterData.prevReadingDate).append(",")
            .append(meterData.prevReadingStatus).append(",")
            .append(meterData.readingDate.toDateExit()).append(",")
            .append(meterData.readingDate.toDateExit()).append(",")
            .append(meterData.latitude).append(",")
            .append(meterData.longitude).append(",")
            .append(meterData.presentMeterStatus).append(",")
            .append(meterData.abnormality).append(",")
            .append(meterData.mrRemark).append(",")
            .append(meterData.ocrKwhStatus).append(",")
            .append(meterData.ocrKwhReading).append(",")
            .append(meterData.kwhManualReading).append(",")
            .append(meterData.kwhOcrException).append(",")
            .append(meterData.kwhImage).append(",")
            .append(meterData.ocrMdStatus).append(",")
            .append(meterData.ocrMdReading).append(",")
            .append(meterData.mdManualReading).append(",")
            .append(meterData.mdOcrException).append(",")
            .append(meterData.mdImage).append(",")
            .append(meterData.ocrPfStatus).append(",")
            .append(meterData.presentPf).append(",")
            .append(meterData.pfManualReading).append(",")
            .append(meterData.pfOcrException).append(",")
            .append(meterData.pfImage).append(",")
            .append(meterData.modelVersion).append(",")
            .append(meterData.phone_maker).append(",")
            .append(meterData.cameraResolution).append(",")
            .append(meterData.androidVersion).append(",")
            .append(meterData.dataSyncDate).append(",")
            .append(meterData.qcRequired).append(",")
            .append(meterData.BaConsumerID).append(",")
            .append(meterData.BA_AccountID).append(",")
            .append(meterData.BA_PresentReadingStatus).append(",")
            .append(meterData.BA_MRC).append(",")
            .append(meterData.BA_MRU).append(",")
            .append(meterData.BA_SubDiv).append(",")
            .append(meterData.BA_Div).append(",")
            .append(meterData.BA_Latitude).append(",")
            .append(meterData.BA_Longitude).append(",")
            .append(meterData.BA_AgencyID).append(",")
            .append(meterData.BA_Bill_ID).append(",")
            .append(meterData.BA_Bill_DATE).append(",")
            .append(meterData.BA_PreviousReadingStatus).append("\n")
    }

// Step 3: Write the data to a file

// Step 3: Write the data to a file
    val filePath = File(externalMediaDirs.first(), "${list.last().mrId}_meterData.csv")

    try {
        FileWriter(filePath).use { writer -> writer.write(csvData.toString()) }
//            Log.d("FATAL", "exportCsv: $filePath")
//            Toast.makeText(requireContext(), "saved: $filePath", Toast.LENGTH_SHORT).show()
    } catch (e: IOException) {
        e.printStackTrace()
    }

    try {
        this.uploadToS3(filePath)
    }catch (e: Exception){
        Log.d("FATAL", "S3Error: ${e.message}")
    }
}

fun Activity.exportBillingCsv(list: List<BillingData>){
    val csvData = StringBuilder()
    csvData.append("BA_ConsumerID,BA_AccountID,BA_PresentReadingStatus,BA_MRC,BA_MRU,BA_SubDiv,BA_Div,BA_Latitude,BA_Longitude,BA_AgencyID,BA_Bill_ID,BA_Bill_Amount,BA_Bill_DATE,BA_Bill_Time,BA_Bill_Units,BA_LastPaidDate,BA_LastPaid_Amount,BA_PreviousReadingStatus,baArrears\n") // CSV header
    var count = 0
    for (meterData in list) {
        csvData.append(meterData.baConsumerId).append(",")
            .append(meterData.baAccId).append(",")
            .append(meterData.baPresentReadingStatus).append(",")
            .append(meterData.baMrc).append(",")
            .append(meterData.baMru).append(",")
            .append(meterData.baSubDiv).append(",")
            .append(meterData.baDiv).append(",")
            .append(meterData.baLat).append(",")
            .append(meterData.baLong).append(",")
            .append(meterData.baAgencyId).append(",")
            .append(meterData.baBillId).append(",")
            .append(meterData.baBillAmount).append(",")
            .append(meterData.baBillDate).append(",")
            .append(meterData.baBillTime).append(",")
            .append(meterData.baBillUnits).append(",")
            .append(meterData.baLastPaidDate).append(",")
            .append(meterData.baLastPaidAmount).append(",")
            .append(meterData.bdPrevReadingStatus).append(",")
            .append(meterData.baArrears).append("\n")
    }

// Step 3: Write the data to a file

// Step 3: Write the data to a file
    val filePath = File(externalMediaDirs.first(), "${list.last().baMrc}_billData.csv")

    try {
        FileWriter(filePath).use { writer -> writer.write(csvData.toString()) }
//            Log.d("FATAL", "exportCsv: $filePath")
//            Toast.makeText(requireContext(), "saved: $filePath", Toast.LENGTH_SHORT).show()
    } catch (e: IOException) {
        e.printStackTrace()
    }

    try {
        uploadToS3(filePath)
    } catch (e: Exception) {
        Log.d("FATAL", "S3Error: ${e.message}")
    }
}





fun Activity.uploadToS3(file: File){
    val region = Region.getRegion(Regions.US_EAST_1)
    val credentials =
        // Export keys come from local.properties (aws.exportAccessKey / aws.exportSecretKey), never from source.
        BasicAWSCredentials(BuildConfig.AWS_EXPORT_ACCESS_KEY, BuildConfig.AWS_EXPORT_SECRET_KEY)
    val provider = StaticCredentialsProvider(credentials)
    val s3Client = AmazonS3Client(provider, region)
    val transferUtility = TransferUtility.builder()
        .context(this)
        .s3Client(AmazonS3Client(provider, region))
        .awsConfiguration(AWSConfiguration(this))
        .build()

    val listener = object : TransferListener {
        override fun onStateChanged(id: Int, state: TransferState?) {
            when (state) {
                TransferState.COMPLETED -> {
                    Toast.makeText(this@uploadToS3, "Data exported successfully", Toast.LENGTH_SHORT).show()
                }
                TransferState.FAILED -> { /* handle err */

                }
                else -> { /* handle cases... */
                }
            }
        }

        override fun onProgressChanged(id: Int, bytesCurrent: Long, bytesTotal: Long) {

        }

        override fun onError(id: Int, ex: java.lang.Exception?) {

        }
    }

    transferUtility.upload("truereadlink-bucket/ExportMeterData",
        file.name,
        file)
        .setTransferListener(listener)
}

fun Activity.exportDoorLockCsv(list: List<MeterData>){
    val csvData = StringBuilder()
//    csvData.append("id,isPushed,descom,zone,circle,division,subdivision_code,subdivision,section,mr_unit,area_code,billing_agency_type,billing_agency_name,mr_id,mr_phone,consumer_ac_no,consumer_name,consumer_address,consumer_phone,village_name,feeder_name,dtc,tariff_category,meter_no,meter_phase,meter_multiplication_factor,include_decimal_reading,pre_reading_unit,pre_reading,pre_md_unit,prev_pf_reading,prev_reading_date,prev_reading_status,billing_month,reading_date,latitude,longitude,present_meter_status,abnormality,mr_remark,ocr_kwh_status,ocr_kwh_reading,kwh_manual_reading,kwh_ocr_exception,kwh_image,ocr_md_status,ocr_md_reading,md_manual_reading,md_ocr_exception,md_image,ocr_pf_status,present_pf,pf_manual_reading,pf_ocr_exception,pf_image,model_version,phone_maker,camera_resolution,android_version,data_sync_data,qc_required,BA_ConsumerID,BA_AccountID,BA_PresentReadingStatus,BA_MRC,BA_MRU,BA_SubDiv,BA_Div,BA_Latitude,BA_Longitude,BA_AgencyID,BA_Bill_ID,BA_Bill_DATE,BA_PreviousReadingStatus\n") // CSV header
    csvData.append("descom,zone,circle,division,subdivision_code,subdivision," +
            "section,mr_unit,area_code,billing_agency_type,billing_agency_name,mr_id," +
            "mr_phone,consumer_ac_no,consumer_name,consumer_address,consumer_phone,village_name," +
            "feeder_name,dtc,tariff_category,meter_no,meter_phase,meter_multiplication_factor," +
            "include_decimal_reading,pre_reading_unit,pre_reading,pre_md_unit,prev_pf_reading," +
            "prev_reading_date,prev_reading_status,billing_month,reading_date,latitude,longitude," +
            "present_meter_status,abnormality,mr_remark\n") // CSV header

    for (meterData in list) {
//        csvData.append(meterData.id).append(",")
//            .append(meterData.isPushed).append(",")
            csvData.append(meterData.descom).append(",")
            .append(meterData.zone).append(",")
            .append(meterData.circle).append(",")
            .append(meterData.division).append(",")
            .append(meterData.subDivisionCode).append(",")
            .append(meterData.subDivision).append(",")
            .append(meterData.section).append(",")
            .append(meterData.mrUnit).append(",")
            .append(meterData.areaCode).append(",")
            .append(meterData.billingAgencyType).append(",")
            .append(meterData.billingAgencyName).append(",")
            .append(meterData.mrId).append(",")
            .append(meterData.mrPhone).append(",")
            .append(meterData.consumerAcNo).append(",")
            .append(meterData.consumerName).append(",")
            .append(meterData.consumerAddress).append(",")
            .append(meterData.consumerPhone).append(",")
            .append(meterData.villageName).append(",")
            .append(meterData.feederName).append(",")
            .append(meterData.dtc).append(",")
            .append(meterData.tariffCategory).append(",")
            .append(meterData.meterNo).append(",")
            .append(meterData.meterPhase).append(",")
            .append(meterData.meterMultiplicationFactor).append(",")
            .append(meterData.decimalReading).append(",")
            .append(meterData.preReadingUnit).append(",")
            .append(meterData.preReading).append(",")
            .append(meterData.preMdReading).append(",")
            .append(meterData.prevPfReading).append(",")
            .append(meterData.prevReadingDate).append(",")
            .append(meterData.prevReadingStatus).append(",")
            .append(meterData.readingDate.toDateExit()).append(",")
            .append(meterData.readingDate.toDateExit()).append(",")
            .append(meterData.latitude).append(",")
            .append(meterData.longitude).append(",")
            .append(meterData.presentMeterStatus).append(",")
            .append(meterData.abnormality).append(",")
            .append(meterData.mrRemark).append(",")
//            .append(meterData.ocrKwhStatus).append(",")
//            .append(meterData.ocrKwhReading).append(",")
//            .append(meterData.kwhManualReading).append(",")
//            .append(meterData.kwhOcrException).append(",")
//            .append(meterData.kwhImage).append(",")
//            .append(meterData.ocrMdStatus).append(",")
//            .append(meterData.ocrMdReading).append(",")
//            .append(meterData.mdManualReading).append(",")
//            .append(meterData.mdOcrException).append(",")
//            .append(meterData.mdImage).append(",")
//            .append(meterData.ocrPfStatus).append(",")
//            .append(meterData.presentPf).append(",")
//            .append(meterData.pfManualReading).append(",")
//            .append(meterData.pfOcrException).append(",")
//            .append(meterData.pfImage).append(",")
//            .append(meterData.modelVersion).append(",")
//            .append(meterData.phone_maker).append(",")
//            .append(meterData.cameraResolution).append(",")
//            .append(meterData.androidVersion).append(",")
//            .append(meterData.dataSyncDate).append(",")
//            .append(meterData.qcRequired).append(",")
//            .append(meterData.BaConsumerID).append(",")
//            .append(meterData.BA_AccountID).append(",")
//            .append(meterData.BA_PresentReadingStatus).append(",")
//            .append(meterData.BA_MRC).append(",")
//            .append(meterData.BA_MRU).append(",")
//            .append(meterData.BA_SubDiv).append(",")
//            .append(meterData.BA_Div).append(",")
//            .append(meterData.BA_Latitude).append(",")
//            .append(meterData.BA_Longitude).append(",")
//            .append(meterData.BA_AgencyID).append(",")
//            .append(meterData.BA_Bill_ID).append(",")
//            .append(meterData.BA_Bill_DATE).append(",")
//            .append(meterData.BA_PreviousReadingStatus)
                .append("\n")
    }
    try {
        val filePath = File(externalMediaDirs.first(), "${list.last().mrId}_DoorLocked_consumerData.csv")
        FileWriter(filePath).use { writer -> writer.write(csvData.toString()) }
        Log.d("FATAL", "exportDoorLockCsv: CSV saved at $filePath")
        val fileUri = FileProvider.getUriForFile(this, "com.sujanix.truereadlink.fileprovider", filePath)
        val intent = Intent(Intent.ACTION_VIEW)
        intent.setDataAndType(fileUri, "application/vnd.ms-excel")
        intent.flags = Intent.FLAG_GRANT_WRITE_URI_PERMISSION or Intent.FLAG_GRANT_READ_URI_PERMISSION
        startActivity(intent)
    } catch (e: IOException) {
        e.printStackTrace()
    }

}

