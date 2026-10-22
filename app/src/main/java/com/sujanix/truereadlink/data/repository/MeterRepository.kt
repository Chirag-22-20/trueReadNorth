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

    /**
     * Inserts reading data into the database.
     *
     * @param consumerNo The consumer's number.
     * @param ocrKwhStatus The OCR status for kWh readings.
     * @param kwhImage The image associated with kWh readings.
     * @param ocrKwhReading The OCR kWh reading value.
     * @param kwhManualReading The manual kWh reading value.
     * @param ocrKwhException Any exceptions related to OCR kWh readings.
     * @param parameterException Any parameter exceptions.
     * @param isObjectMeter Indicates if the meter is an object meter.
     * @param mrSuccessRemark Remark about the success of the measurement.
     */
    suspend fun insertReadingData(
        consumerNo: String,
        ocrKwhStatus: String,
        kwhImage: String,
        ocrKwhReading: String,
        kwhManualReading: String,
        ocrKwhException: String,
        parameterException: String,
        isObjectMeter: String,
        mrSuccessRemark: String
    ) {
        meterDao.insertReadingData(
            consumerNo, ocrKwhStatus, kwhImage, ocrKwhReading, kwhManualReading, ocrKwhException, parameterException, isObjectMeter, mrSuccessRemark
        )
    }

    /**
     * Inserts MD (Meter Data) into the database.
     *
     * @param consumerNo The consumer's number.
     * @param ocrMdStatus The OCR status for MD readings.
     * @param mdImage The image associated with MD readings.
     * @param ocrMdReading The OCR MD reading value.
     * @param mdManualReading The manual MD reading value.
     * @param ocrMdException Any exceptions related to OCR MD readings.
     * @param parameterException Any parameter exceptions.
     */
    suspend fun insertMdData(
        consumerNo: String,
        ocrMdStatus: String,
        mdImage: String,
        ocrMdReading: String,
        mdManualReading: String,
        ocrMdException: String,
        parameterException: String
    ) {
        meterDao.insertMdData(
            consumerNo, ocrMdStatus, mdImage, ocrMdReading, mdManualReading, ocrMdException, parameterException
        )
    }

    /**
     * Inserts PF (Power Factor) data into the database.
     *
     * @param consumerNo The consumer's number.
     * @param ocrPfStatus The OCR status for PF readings.
     * @param pfImage The image associated with PF readings.
     * @param ocrPfReading The OCR PF reading value.
     * @param pfManualReading The manual PF reading value.
     * @param ocrPfException Any exceptions related to OCR PF readings.
     * @param parameterException Any parameter exceptions.
     */
    suspend fun insertPfData(
        consumerNo: String,
        ocrPfStatus: String,
        pfImage: String,
        ocrPfReading: String,
        pfManualReading: String,
        ocrPfException: String,
        parameterException: String
    ) {
        meterDao.insertPfData(
            consumerNo, ocrPfStatus, pfImage, ocrPfReading, pfManualReading, ocrPfException, parameterException
        )
    }
}
