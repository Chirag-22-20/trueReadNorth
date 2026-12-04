package com.sujanix.truereadlink.data.repository

import androidx.lifecycle.LiveData
import com.sujanix.truereadlink.data.local.entity.Meter
import com.sujanix.truereadlink.data.local.dao.MeterDao
import com.sujanix.truereadlink.data.model.MeterData
import javax.inject.Inject


/**
 * Repository for managing meter-related data.
 * Provides methods for interacting with the [MeterDao] to perform CRUD operations on meter data.
 *
 * @property meterDao The DAO interface for accessing meter data from the database.
 */
class MeterRepository @Inject constructor(
    private val meterDao: MeterDao
) {

    /**
     * Inserts a [MeterData] entry into the database.
     *
     * @param meterData The [MeterData] object to be inserted.
     */
    suspend fun insert(meterData: MeterData) {
        meterDao.insertMeterData(meterData)
    }

    /**
     * Retrieves all meter data from the database.
     *
     * @return A list of [MeterData] objects.
     */
    suspend fun getMeterData() = meterDao.getMeterData()

    /**
     * Deletes a specific [MeterData] entry from the database.
     *
     * @param meterData The [MeterData] object to be deleted.
     */
    suspend fun delete(meterData: MeterData) {
        meterDao.deleteMeterData(meterData)
    }

    /**
     * Updates billing-related data for a specific consumer.
     *
     * @param baConsumerId The consumer's ID.
     * @param baAccId The account ID.
     * @param baPresentReadingStatus The status of the present reading.
     * @param baMrc The meter reading code.
     * @param baMru The meter reading unit.
     * @param baSubDiv The subdivision.
     * @param baDiv The division.
     * @param baLat The latitude.
     * @param baLong The longitude.
     * @param baAgencyId The agency ID.
     * @param baBillId The bill ID.
     * @param baBillDate The bill date.
     * @param bdPrevReadingStatus The status of the previous reading.
     */

    suspend fun updateBillingData(
        baConsumerId: String,
        baAccId: String,
        baPresentReadingStatus: String,
        baMrc: String,
        baMru: String,
        baSubDiv: String,
        baDiv: String,
        baLat: String,
        baLong: String,
        baAgencyId: String,
        baBillId: String,
        baBillDate: String,
        bdPrevReadingStatus: String
    ) {
        meterDao.updateBillingData(
            baConsumerId, baAccId, baPresentReadingStatus, baMrc, baMru, baSubDiv, baDiv, baLat, baLong, baAgencyId, baBillId, baBillDate, bdPrevReadingStatus
        )
    }

    /**
     * Deletes all meter data from the database.
     */
    suspend fun deleteAll() = meterDao.deleteAll()

    /**
     * Inserts temporary [Meter] data into the database.
     *
     * @param meter The [Meter] object to be inserted.
     */
    suspend fun insertTempData(meter: Meter) {
        meterDao.insertTempData(meter)
    }

    /**
     * Retrieves temporary meter data from the database.
     *
     * @return A [LiveData] object containing the temporary meter data.
     */
    val tempGetMeter = meterDao.tempGetMeter()

    fun getOfflineData(cons: String): LiveData<Boolean?> {
        return meterDao.getOflineData(cons)
    }

    /**
     * Deletes all temporary meter data from the database.
     */
    suspend fun tempDeleteAll(cons:String) = meterDao.tempDeleteAll(cons)

    /** Deletes one temporary reading of this consumer. */
    suspend fun tempDelete(cons: String, key: String) = meterDao.tempDelete(cons, key)

    /**
     * Inserts meter status data into the database.
     *
     * @param consumerNo The consumer's number.
     * @param meterStatus The status of the meter.
     * @param abnormalities Any abnormalities reported.
     * @param remark Additional remarks.
     * @param image An image associated with the status.
     */
    suspend fun insertMeterStatus(
        consumerNo: String,
        meterStatus: String,
        abnormalities: String,
        remark: String,
        image: String
    ) {
        meterDao.insertMeterStatus(
            consumerNo, meterStatus, abnormalities, remark, image
        )
    }

}
