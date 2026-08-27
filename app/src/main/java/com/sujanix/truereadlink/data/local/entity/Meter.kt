package com.sujanix.truereadlink.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Data class representing an entry in the `temp_meter_table` for temporary storage of meter-related data.
 *
 * This class is used to model the data structure for meter readings and related information stored in the
 * `temp_meter_table`. It includes details such as meter status, readings, images, and additional attributes
 * necessary for processing and displaying meter data.
 *
 * @property meterStatus The status of the meter reading.
 * @property evOk Indicates whether the electric vehicle (EV) reading is okay.
 * @property abnormalities Describes any abnormalities detected during the reading.
 * @property remark Additional remarks associated with the meter reading.
 * @property imageKwhOrMd Path or URI of the image related to kWh or MD (Maximum Demand).
 * @property readingKwh The actual kWh reading from the meter.
 * @property readingType The type of reading, e.g., initial or final.
 * @property kwhStatus Status of the kWh reading process.
 * @property exceptions Any exceptions encountered during the reading process.
 * @property manual The manual reading value, if applicable.
 * @property isKwhOrMD Indicates whether the reading is for kWh or MD.
 * @property id A unique identifier for the meter entry, automatically generated.
 */
@Entity(tableName = "temp_meter_table", indices = [Index(value = ["consumerNo", "isKwhOrMD"], unique = true)])
data class Meter(
    @ColumnInfo
    val meterStatus: String = "",

    @ColumnInfo
    val evOk: String = "",

    @ColumnInfo
    val abnormalities: String = "",

    @ColumnInfo
    val remark: String = "",

    @ColumnInfo
    val imageKwhOrMd: String = "",

    @ColumnInfo
    val readingKwh: String = "",

    @ColumnInfo
    val readingType: String = "",

    @ColumnInfo
    val kwhStatus: String = "",

    @ColumnInfo
    val exceptions: String = "",

    @ColumnInfo
    val manual: String = "",

    @ColumnInfo
    val isKwhOrMD: String = "",

    @ColumnInfo(name = "consumerNo", defaultValue = "")
    val consumerNo: String = "",

    @ColumnInfo(defaultValue = "0")
    val isSpoof : Boolean = false,

    @ColumnInfo(defaultValue = "0")
    val isOflineMode : Boolean = false,

    @PrimaryKey(autoGenerate = true)
    val id: Int = 0
)

data class S3UploadResult(
    var success: Boolean,
    var reason: String? = null
)

