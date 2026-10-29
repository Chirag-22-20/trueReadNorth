package com.sujanix.truereadlink.session

import com.sujanix.truereadlink.data.intake.ConsumerOcrStatusReader
import com.sujanix.truereadlink.data.local.dao.MeterDao
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Inject

/**
 * Previous kWh status of a consumer (no cons_prev_status_check API):
 *  1. this phone's meter_table: ocr_kwh_status of the latest reading that has one;
 *  2. not on this phone: DynamoDB ConsumerOCRStatus (reading_ocr_status 1 = Passed, 0 = Failed);
 *  3. in neither (or offline / lookup failed): Failed.
 */
fun interface PreviousStatusLookup {
    /** "Passed" / "Failed" from the first source that knows the consumer, or null if none does. */
    suspend fun latestKwhStatus(consumerNo: String): String?
}

object PreviousStatusRules {
    const val PASSED = "Passed"
    const val FAILED = "Failed"

    /** Same mapping as the API had: "Passed" stays Passed; anything else, or nothing found, is Failed. */
    fun resolve(latestKwhStatus: String?): String =
        if (latestKwhStatus?.trim() == PASSED) PASSED else FAILED
}

class LocalPreviousStatusLookup @Inject constructor(
    private val meterDao: MeterDao,
    private val remote: ConsumerOcrStatusReader
) : PreviousStatusLookup {
    override suspend fun latestKwhStatus(consumerNo: String): String? =
        meterDao.latestKwhStatus(consumerNo) ?: remote.kwhStatus(consumerNo)
}

@Module
@InstallIn(SingletonComponent::class)
abstract class PreviousStatusModule {
    @Binds
    abstract fun bindPreviousStatusLookup(impl: LocalPreviousStatusLookup): PreviousStatusLookup
}
