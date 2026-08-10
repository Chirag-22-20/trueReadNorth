package com.sujanix.truereadlink.data.remote.response

/**
 * A data class representing the data related to a registered meter reader.
 *
 * @property mrId The unique identifier for the meter reader.
 * @property mrName The name of the meter reader.
 * @property mrPhone The phone number of the meter reader.
 * @property mrPhoto The URL or path to the photo of the meter reader.
 * @property androidToken The Android token used for authentication or push notifications.
 * @property discom The distribution company associated with the meter reader.
 * @property zone The zone assigned to the meter reader.
 * @property circle The circle assigned to the meter reader.
 * @property division The division assigned to the meter reader.
 * @property subdivision The subdivision assigned to the meter reader.
 * @property section The section assigned to the meter reader.
 * @property sectioncode The code of the section assigned to the meter reader.
 */
data class RegisterData(
    val mrId: String = "",
    val mrName: String = "",
    val mrPhone: String = "",
    val mrPhoto: String = "",
    val androidToken: String = "",
    val discom: String = "",
    val zone: String = "",
    val circle: String = "",
    val division: String = "",
    val subdivision: String = "",
    val section: String = "",
    val sectioncode: String = ""
)
