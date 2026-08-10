package com.sujanix.truereadlink.data.model

/**
 * Represents billing information for a consumer.
 *
 * This data class is used to hold various details related to the billing of a consumer,
 * including identifiers, readings, bill amounts, and other related information.
 *
 * @property baConsumerId The unique identifier for the consumer.
 * @property baAccId The account ID associated with the billing.
 * @property baPresentReadingStatus The status of the present meter reading.
 * @property baMrc The meter reading code.
 * @property baMru The meter reading unit.
 * @property baSubDiv The sub-division code or name related to the billing.
 * @property baDiv The division code or name related to the billing.
 * @property baLat The latitude where the meter reading was taken.
 * @property baLong The longitude where the meter reading was taken.
 * @property baAgencyId The ID of the agency responsible for the billing.
 * @property baBillId The unique identifier for the bill.
 * @property baBillAmount The total amount of the bill. Defaults to an empty string if not provided.
 * @property baBillDate The date the bill was issued.
 * @property baBillTime The time the bill was issued. Defaults to an empty string if not provided.
 * @property baBillUnits The units billed. Defaults to an empty string if not provided.
 * @property baLastPaidDate The date when the last payment was made. Defaults to an empty string if not provided.
 * @property baLastPaidAmount The amount paid in the last payment. Defaults to an empty string if not provided.
 * @property bdPrevReadingStatus The status of the previous meter reading.
 * @property baArrears The amount of arrears, if any. Defaults to an empty string if not provided.
 */
data class BillingData(
    val baConsumerId: String,
    val baAccId: String,
    val baPresentReadingStatus: String,
    val baMrc: String,
    val baMru: String,
    val baSubDiv: String,
    val baDiv: String,
    val baLat: String,
    val baLong: String,
    val baAgencyId: String,
    val baBillId: String,
    val baBillAmount: String = "",
    val baBillDate: String,
    val baBillTime: String = "",
    val baBillUnits: String = "",
    val baLastPaidDate: String = "",
    val baLastPaidAmount: String = "",
    val bdPrevReadingStatus: String,
    val baArrears: String = ""
)

