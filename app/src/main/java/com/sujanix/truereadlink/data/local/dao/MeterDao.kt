package com.sujanix.truereadlink.data.local.dao

import androidx.lifecycle.LiveData
import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.sujanix.truereadlink.data.local.entity.SectionData
import com.sujanix.truereadlink.data.local.entity.Meter
import com.sujanix.truereadlink.data.model.MeterData

/**
 * Data Access Object (DAO) for interacting with the `meter_table` and other related tables in the database.
 *
 * Provides methods for performing CRUD operations on `MeterData`, `Meter`, `SectionData`, and temporary meter data.
 * Includes methods for querying and updating meter data, managing image paths, and handling billing information.
 * This DAO uses Room persistence library to abstract away raw SQL queries and provide a type-safe interface
 * for accessing and manipulating data.
 */
@Dao
interface MeterDao {

    /**
     * Inserts a new `MeterData` entry or replaces an existing entry if a conflict occurs.
     *
     * @param meterData The meter data to insert or update.
     */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMeterData(meterData: MeterData)

    /**
     * Updates an existing `MeterData` entry.
     *
     * @param meterData The meter data to update.
     */
    @Update
    suspend fun updateMeterData(meterData: MeterData)

    /**
     * Retrieves all `MeterData` entries from the meter table.
     *
     * @return A list of `MeterData` entries.
     */
    @Query("SELECT * FROM meter_table")
    suspend fun getMeterData(): List<MeterData>

    /**
     * Retrieves all `MeterData` entries as a `LiveData` object for observing changes.
     *
     * @return A `LiveData` object containing a list of `MeterData` entries.
     */
    @Query("SELECT * FROM meter_table")
    fun getMeterDataLive(): LiveData<List<MeterData>>

    /**
     * Retrieves the consumer ID for a given account number.
     *
     * @param consumerNo The consumer account number.
     * @return The consumer ID.
     */
    @Query("SELECT id FROM meter_table WHERE consumer_ac_no = :consumerNo")
    fun getConsumerIdByAcNo(consumerNo: String): Int

    /**
     * kWh OCR status ("Passed" / "Failed") of this consumer's latest saved reading that has one.
     * Visits without a kWh status (Door Locked, Meter Defective) are skipped. Null if none.
     */
    @Query(
        "SELECT ocr_kwh_status FROM meter_table " +
            "WHERE consumer_ac_no = :consumerNo AND ocr_kwh_status != '' " +
            "ORDER BY CAST(reading_date AS INTEGER) DESC, id DESC LIMIT 1"
    )
    suspend fun latestKwhStatus(consumerNo: String): String?

    /**
     * Updates billing-related information for a specific consumer.
     *
     * @param baConsumerId The consumer account number.
     * @param baAccId The billing account ID.
     * @param baPresentReadingStatus The present reading status.
     * @param baMrc The MRC value.
     * @param baMru The MRU value.
     * @param baSubDiv The subdivision.
     * @param baDiv The division.
     * @param baLat The latitude.
     * @param baLong The longitude.
     * @param baAgencyId The agency ID.
     * @param baBillId The bill ID.
     * @param baBillDate The bill date.
     * @param bdPrevReadingStatus The previous reading status.
     */
    @Query("UPDATE meter_table SET BA_ConsumerID = :baConsumerId, BA_AccountID = :baAccId, BA_PresentReadingStatus= :baPresentReadingStatus, BA_MRC = :baMrc, BA_MRU = :baMru, BA_SubDiv = :baSubDiv, BA_Div = :baDiv, BA_LATITUDE = :baLat, BA_LONGITUDE = :baLong, BA_AgencyID = :baAgencyId, BA_Bill_ID = :baBillId, BA_BILL_DATE = :baBillDate,  BA_PreviousReadingStatus = :bdPrevReadingStatus WHERE consumer_ac_no = :baConsumerId")
    suspend fun updateBillingData(
        baConsumerId: String,
        baAccId: String,
        baPresentReadingStatus: String,
        baMrc: String, baMru: String,
        baSubDiv: String, baDiv: String,
        baLat: String, baLong: String,
        baAgencyId: String, baBillId: String,
        baBillDate: String,
        bdPrevReadingStatus: String
    )

    /**
     * Marks a meter data entry as pushed or not pushed.
     *
     * @param isPushed Indicates if the data is pushed.
     * @param consumerNo The consumer account number.
     */
    @Query("UPDATE meter_table SET isPushed = :isPushed WHERE consumer_ac_no = :consumerNo")
    suspend fun dataPushed(isPushed: Boolean, consumerNo: String)

    /**
     * Updates the KWH image path for a specific consumer.
     *
     * @param path The path to the KWH image.
     * @param consumerNo The consumer account number.
     */
    @Query("UPDATE meter_table SET kwh_image = :path WHERE consumer_ac_no = :consumerNo")
    suspend fun updateKwhImagePath(path: String, consumerNo: String)

    @Query("""
    UPDATE meter_table
    SET isS3Pushed = :isUploaded
    WHERE consumer_ac_no = :consumerAcNo
""")
    suspend fun dataS3Uploaded(
        isUploaded: Boolean,
        consumerAcNo: String
    )

    /**
     * Updates the MD image path for a specific consumer.
     *
     * @param path The path to the MD image.
     * @param consumerNo The consumer account number.
     */
    @Query("UPDATE meter_table SET md_image = :path WHERE consumer_ac_no = :consumerNo")
    suspend fun updateMdImagePath(path: String, consumerNo: String)

    /**
     * Updates the PF image path for a specific consumer.
     *
     * @param path The path to the PF image.
     * @param consumerNo The consumer account number.
     */
    @Query("UPDATE meter_table SET pf_image = :path WHERE consumer_ac_no = :consumerNo")
    suspend fun updatePfImagePath(path: String, consumerNo: String)

    /**
     * Deletes a specific `MeterData` entry.
     *
     * @param meterData The meter data to delete.
     */
    @Delete
    suspend fun deleteMeterData(meterData: MeterData)

    /**
     * Deletes all entries from the `meter_table`.
     */
    @Query("DELETE FROM meter_table")
    suspend fun deleteAll()

    /**
     * Inserts a new `Meter` entry into the temporary meter table.
     *
     * @param meter The meter data to insert.
     */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTempData(meter: Meter)

    /**
     * Retrieves all `Meter` entries from the temporary meter table as a `LiveData` object.
     *
     * @return A `LiveData` object containing a list of `Meter` entries.
     */
    @Query("SELECT * FROM temp_meter_table")
    fun tempGetMeter(): LiveData<List<Meter>>

    @Query("SELECT isOflineMode FROM temp_meter_table WHERE consumerNo = :cons LIMIT 1")
    fun getOflineData(cons: String): LiveData<Boolean?>

    /**
     * Deletes all entries from the temporary meter table.
     */
    @Query("DELETE FROM temp_meter_table WHERE consumerNo = :cons")
    suspend fun tempDeleteAll(cons: String)

    /**
     * Inserts a list of `SectionData` entries into the section data table.
     *
     * @param sectionList The list of section data to insert.
     */
    @Insert(entity = SectionData::class, onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSectionData(sectionList: List<SectionData>)

    /**
     * Retrieves all `SectionData` entries from the section data table.
     *
     * @return A list of `SectionData` entries.
     */
    @Query("SELECT * FROM section_data")
    suspend fun getSectionData(): List<SectionData>

    /**
     * Deletes all entries from the section data table.
     */
    @Query("DELETE FROM section_data")
    suspend fun sectionDataDeleteAll()

    /** Replaces the whole section list in one transaction: readers never see it empty half-way. */
    @Transaction
    suspend fun replaceSectionData(sectionList: List<SectionData>) {
        sectionDataDeleteAll()
        insertSectionData(sectionList)
    }

    @Query("SELECT mr_id FROM meter_table ")
    suspend fun getMrID(): String

    @Query("SELECT section FROM meter_table ")
    suspend fun getSection(): String

    /**
     * Updates the status and details of a specific meter.
     *
     * @param consumerNo The consumer account number.
     * @param meterStatus The meter status.
     * @param abnormalities Any abnormalities reported.
     * @param remark Additional remarks.
     * @param image The image path associated with the meter.
     */
    @Query("UPDATE meter_table SET present_meter_status = :meterStatus, kwh_image= :image, mr_remark= :remark, abnormality= :abnormalities WHERE consumer_ac_no= :consumerNo")
    suspend fun insertMeterStatus(
        consumerNo: String,
        meterStatus: String,
        abnormalities: String,
        remark: String,
        image: String
    )

    /**
     * Updates reading data for a specific meter.
     *
     * @param consumerNo The consumer account number.
     * @param ocrKwhStatus The OCR KWH status.
     * @param kwhImage The path to the KWH image.
     * @param ocrKwhReading The OCR KWH reading.
     * @param kwhManualReading The manual KWH reading.
     * @param ocrKwhException The OCR KWH exception.
     * @param parameterException Any parameter exceptions.
     * @param isObjectMeter Indicates if the meter is an object meter.
     * @param mrSuccessRemark Success remarks.
     */
    @Query("UPDATE meter_table SET ocr_kwh_status = :ocrKwhStatus, kwh_image= :kwhImage, ocr_kwh_reading= :ocrKwhReading, kwh_manual_reading= :kwhManualReading, kwh_ocr_exception= :ocrKwhException, consumer_address= :parameterException, dtc= :isObjectMeter, feeder_name= :mrSuccessRemark WHERE consumer_ac_no= :consumerNo")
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
    )

    /**
     * Updates MD data for a specific meter.
     *
     * @param consumerNo The consumer account number.
     * @param ocrMdStatus The OCR MD status.
     * @param mdImage The path to the MD image.
     * @param ocrMdReading The OCR MD reading.
     * @param mdManualReading The manual MD reading.
     * @param ocrMdException The OCR MD exception.
     * @param parameterException Any parameter exceptions.
     */
    @Query("UPDATE meter_table SET ocr_md_status = :ocrMdStatus, md_image= :mdImage, ocr_md_reading= :ocrMdReading, md_manual_reading= :mdManualReading, md_ocr_exception= :ocrMdException, consumer_phone= :parameterException WHERE consumer_ac_no= :consumerNo")
    suspend fun insertMdData(
        consumerNo: String,
        ocrMdStatus: String,
        mdImage: String,
        ocrMdReading: String,
        mdManualReading: String,
        ocrMdException: String,
        parameterException: String
    )

    /**
     * Updates PF data for a specific meter.
     *
     * @param consumerNo The consumer account number.
     * @param ocrPfStatus The OCR PF status.
     * @param pfImage The path to the PF image.
     * @param ocrPfReading The OCR PF reading.
     * @param pfManualReading The manual PF reading.
     * @param ocrPfException The OCR PF exception.
     * @param parameterException Any parameter exceptions.
     */
    @Query("UPDATE meter_table SET ocr_pf_status = :ocrPfStatus, pf_image= :pfImage, present_pf= :ocrPfReading, pf_manual_reading= :pfManualReading, pf_ocr_exception= :ocrPfException, village_name= :parameterException WHERE consumer_ac_no= :consumerNo")
    suspend fun insertPfData(
        consumerNo: String,
        ocrPfStatus: String,
        pfImage: String,
        ocrPfReading: String,
        pfManualReading: String,
        ocrPfException: String,
        parameterException: String
    )

    @Query("SELECT * FROM meter_table WHERE reading_date < :cutoffTimestamp")
    suspend fun getOldData(cutoffTimestamp: Long): List<MeterData>

    /** Old records that the server already has; only these are safe to delete. */
    @Query("SELECT * FROM meter_table WHERE reading_date < :cutoffTimestamp AND isPushed = 1")
    suspend fun getOldPushedData(cutoffTimestamp: Long): List<MeterData>

}
