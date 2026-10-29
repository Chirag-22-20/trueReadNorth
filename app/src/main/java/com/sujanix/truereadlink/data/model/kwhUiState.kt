package com.sujanix.truereadlink.data.model

import android.net.Uri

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
    /** Offline status lock ("Ok", "Door Locked", "Meter Defective"), kept for the rest of the visit. */
    val lockedStatus: String? = null,
    /** Online with a kWh confirmed offline: NEXT waits until kWh is confirmed again. */
    val kwhNeedsReverify: Boolean = false,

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

data class SummarySlideData(
    val title: String,
    val imagePath: String?,
    val reading: String,
    val status: String,
    val exception: String
)
