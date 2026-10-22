package com.sujanix.truereadlink.data.model

import android.net.Uri

data class kwhUiState(
    val imageUri: Uri? = null,
    val imageFilePath: String = "",

    val reading: String = "",
    var manualReading: String = "",

    var isLoading: Boolean = false,

    val isMeterFound: Boolean? = null,
    val meterStatus: String = "",

    val exception: String = "",
    val exceptionTemp: String = "",

    val readingTypeException: String = "",
    val mrRemark: String = "",

    val contractedLoad: String = "",

    val pastReadingStatus: Boolean? = null,

    val spoofDetected: Boolean = false,

    val isOfflineMode: Boolean = false,

    val updatedBy: String = "",

    val attempts: Int = 0,

    val isNextEnabled: Boolean = false,

    val isCameraOpen: Boolean = false,

    val isApiReading: Boolean = false,
    val isEngineReading: Boolean = false,

    val isOcrAccepted: Boolean = true,
    val meterType: String = "",
    val previousStatus: String = "",
    val paramValue: String = "",
    val ocrConfidence: Float? = null

)

data class KwhOcrResult(
    val reading: String,
    val meterType: String,
    val parameter: String,
    val spoof: Boolean
)

data class StatusUiState(


    // Status
    val status: String = "Ok",
    val isSpecialStatus: Boolean = false,
    val previousStatus: String = "",
    val isEverythingOk: Boolean = true,

    // Status image
    val imageUri: Uri? = null,
    val isCameraOpen: Boolean = false,

    // Abnormality
    val abnormalities: String = "",
    val selectedAbnormalityId: Int? = null,
    val showAbnormalities: Boolean = false,
    val showAbnormalityDialog: Boolean = false,

    // Remark
    val remark: String = "",

    // Data presence
    val isDataPresent: Boolean = false,

    // Reading completion
    val hasKwh: Boolean = false,
    val hasMd: Boolean = false,
    val hasPf: Boolean = false,
    val hasKvah: Boolean = false,
    val hasEkwh: Boolean = false,
    val hasEkvah: Boolean = false,

    // Reading visibility / requirement
    val showMd: Boolean = false,
    val showPf: Boolean = false,
    val showKvah: Boolean = false,
    val showEkwh: Boolean = false,
    val showEkvah: Boolean = false,

    // Mode
    val isOfflineMode: Boolean = false,
    val showSaveForLater: Boolean = false,

    // Click state
    val isClickable: Boolean = true,
    val isClick: Boolean = false,

    // Location
    val latitude: String = "",
    val longitude: String = "",
    val isLocationFetched: Boolean = false,

    // Consumer / MR
    val consumerNo: String = "",
    val mrPhone: String = "",

    // Screen state
    val isLoading: Boolean = false,

    // Special DISCOM
    val isNBPDCL: Boolean = false
)


data class StatusAbnormality(
    val category: String,
    val title: String,
    val postContent: String,
    val id: Int
)

data class Abnormality(
    val category: String,
    val name: String,
    val value: String,
    val id: Int
)



data class MdUiState(

    // Screen
    val title: String = "Maximum Demand",

    // Consumer / category information
    val consumerNo: String = "",
    val category: String = "",
    val contractedLoad: String = "",
    val allowManual: Boolean = false,

    // Parameter
    val parameter: String = "",
    val parameterLoading: Boolean = false,

    // Camera / image
    val imageUri: Uri? = null,
    val imageFilePath: String = "",
    val isCameraOpen: Boolean = false,

    // Reading
    val reading: String = "",
    var manualReading: String = "",

    // OCR
    val isOcrAccepted: Boolean = true,
    val isApiReading: Boolean = false,
    val isEngineReading: Boolean = false,

    // Meter / exception
    val meterStatus: String = "",
    val exception: String = "",
    val readingTypeException: String = "Parameters Unavailable",
    val meterType: String = "",
    val spoofDetected: Boolean? = null,
    val ocrConfidence: Float? = null,

    // Engine
    val engineReading: String? = null,
    val engineResult: String = "",
    val isEngineProcessing: Boolean = false,

    // UI
    var isLoading: Boolean = false,
    val isNextEnabled: Boolean = false,
    val attempts: Int = 0,

    // Existing temporary data
    val hasTempMd: Boolean = false,

    // Offline
    val isOfflineMode: Boolean = false,

    // Existing flow values
    val kwValue: Boolean = false,
    val kvaValue: Boolean = false,
    val showKVADialog: Boolean = false,
    val meterKva: String = "",
    val previousStatus: String = "",
    val paramValue: String = "",
    val selectedKvaIndex: Int = -1

)

data class PfUiState(

    // Screen
    val title: String = "Maximum Demand",

    // Consumer / category information
    val consumerNo: String = "",
    val category: String = "",
    val contractedLoad: String = "",
    val allowManual: Boolean = false,

    // Parameter
    val parameter: String = "",
    val parameterLoading: Boolean = false,

    // Camera / image
    val imageUri: Uri? = null,
    val imageFilePath: String = "",
    val isCameraOpen: Boolean = false,

    // Reading
    val reading: String = "",
    var manualReading: String = "",

    // OCR
    val isOcrAccepted: Boolean = true,
    val isApiReading: Boolean = false,
    val isEngineReading: Boolean = false,

    // Meter / exception
    val meterStatus: String = "",
    val exception: String = "",
    val readingTypeException: String = "Parameters Unavailable",
    val meterType: String = "",
    val spoofDetected: Boolean? = null,
    val ocrConfidence: Float? = null,

    // Engine
    val engineReading: String? = null,
    val engineResult: String = "",
    val isEngineProcessing: Boolean = false,

    // UI
    var isLoading: Boolean = false,
    val isNextEnabled: Boolean = false,
    val attempts: Int = 0,

    // Existing temporary data
    val hasTempMd: Boolean = false,

    // Offline
    val isOfflineMode: Boolean = false,

    // Existing flow values
    val kwValue: Boolean = false,
    val kvaValue: Boolean = false,
    val showKVADialog: Boolean = false,
    val meterKva: String = "",
    val previousStatus: String = "",
    val paramValue: String = "",
    val selectedKvaIndex: Int = -1

)


val statusAbnormalities = listOf(

    Abnormality(
        category = "Meter",
        name = "Inside the Premises",
        value = "Meter Shifting to Doorbell Loc",
        id = 2
    ),

    Abnormality(
        category = "Meter",
        name = "On Height",
        value = "Meter On Height",
        id = 3
    ),

    Abnormality(
        category = "Meter",
        name = "Dirty",
        value = "Dirty Meter",
        id = 4
    ),

    Abnormality(
        category = "Meter",
        name = "Broken",
        value = "Meter Broken/Seal",
        id = 5
    ),

    Abnormality(
        category = "Meter",
        name = "Broken Seal",
        value = "Meter Broken/Seal",
        id = 6
    ),

    Abnormality(
        category = "Meter",
        name = "No Meter",
        value = "No Meter",
        id = 7
    ),

    Abnormality(
        category = "Meter",
        name = "Bypass",
        value = "Meter Bypass",
        id = 8
    ),

    Abnormality(
        category = "Meter",
        name = "Electro-Mechanical",
        value = "Electro-Mechanical Meter",
        id = 8
    ),

    Abnormality(
        category = "Meter",
        name = "Serial Mismatch",
        value = "Meter Number Mismatch",
        id = 9
    ),

    Abnormality(
        category = "Meter",
        name = "Digits Mismatch",
        value = "Mtr. Digit Mismatch",
        id = 10
    ),

    Abnormality(
        category = "Suspected",
        name = "Theft",
        value = "Theft",
        id = 11
    ),

    Abnormality(
        category = "Suspected",
        name = "Faulty",
        value = "Suspected Faulty",
        id = 12
    ),

    Abnormality(
        category = "Consumer",
        name = "Refused Reading",
        value = "Reading Refused by Consumer",
        id = 13
    ),

    Abnormality(
        category = "Consumer",
        name = "Untraceable",
        value = "Consumer Not Traceable",
        id = 14
    ),

    Abnormality(
        category = "Consumer",
        name = "Category Mismatch",
        value = "Category Mismatch",
        id = 15
    )
)

data class KvahUiState(
    val title: String = "KVAH Reading",
    val consumerNo: String = "",

    val imageUri: Uri? = null,
    val imageFilePath: String = "",

    val reading: String = "",
    var manualReading: String = "",

    val isOcrAccepted: Boolean = true,

    val exception: String = "",
    val readingTypeException: String = "Parameters Unavailable",
    val spoofDetected: Boolean? = null,

    val meterStatus: String = "",
    val isApiReading: Boolean = false,
    val isEngineReading: Boolean = false,

    val isOfflineMode: Boolean = false,
    val isCameraOpen: Boolean = false,
    var isLoading: Boolean = false,
    val isNextEnabled: Boolean = false,

    val attempts: Int = 0,

    val showKvahDialog: Boolean = false,
    val selectedKvahIndex: Int = -1,
    val previousStatus: String = "",
    val meterType: String = "",
    val paramValue: String = "",
    val ocrConfidence: Float? = null,
    val isMeterFound: Boolean? = null,
    val kvahValue: Boolean = false,
    val contractedLoad: String = "",
    val category: String = "",
    val reqReadingValues: List<String> = emptyList(),
)

data class SummarySlideData(
    val title: String,
    val imagePath: String?,
    val reading: String,
    val status: String,
    val exception: String
)
