package com.sujanix.truereadlink.session

import com.sujanix.truereadlink.data.local.dao.MeterDao
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Inject

/**
 * Previous kWh status of a consumer, read from this phone's meter_table instead of the
 * cons_prev_status_check API. A fallback source can be added later behind [PreviousStatusLookup].
 */
fun interface PreviousStatusLookup {
    /** ocr_kwh_status of the consumer's latest saved reading, or null if none on this phone. */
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
    private val meterDao: MeterDao
) : PreviousStatusLookup {
    override suspend fun latestKwhStatus(consumerNo: String): String? =
        meterDao.latestKwhStatus(consumerNo)
}

@Module
@InstallIn(SingletonComponent::class)
abstract class PreviousStatusModule {
    @Binds
    abstract fun bindPreviousStatusLookup(impl: LocalPreviousStatusLookup): PreviousStatusLookup
}
