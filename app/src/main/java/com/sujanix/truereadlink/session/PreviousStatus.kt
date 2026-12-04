package com.sujanix.truereadlink.session

import com.sujanix.truereadlink.data.intake.ConsumerOcrStatusReader
import com.sujanix.truereadlink.utils.AppLog as Log
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Inject

/**
 * Previous kWh status of a consumer (asked 2 Dec 2026): only the consumer-ocr-status API
 * (ConsumerOCRStatus; reading_ocr_status 1 = Passed, 0 = Failed). This phone's saved readings
 * are no longer looked at. Only a clear "Failed" from the API is Failed; no answer, a timeout,
 * a null / unknown status or an error is Passed.
 */
fun interface PreviousStatusLookup {
    /** "Passed" / "Failed" from the API, or null when it gave no usable status. */
    suspend fun latestKwhStatus(consumerNo: String): String?
}

object PreviousStatusRules {
    const val PASSED = "Passed"
    const val FAILED = "Failed"

    /** Only "Failed" is Failed; anything else (nothing yet, no answer, unknown) is Passed. */
    fun resolve(latestKwhStatus: String?): String =
        if (latestKwhStatus?.trim().equals(FAILED, ignoreCase = true)) FAILED else PASSED
}

class ApiPreviousStatusLookup @Inject constructor(
    private val remote: ConsumerOcrStatusReader
) : PreviousStatusLookup {
    override suspend fun latestKwhStatus(consumerNo: String): String? {
        // Logs only (tag PREV_STATUS, debug builds).
        Log.i(TAG, "consumer=$consumerNo consumer-ocr-status API ($TABLE_NAME), no local lookup")
        val fromApi = remote.kwhStatus(consumerNo)
        Log.i(TAG, "consumer=$consumerNo API: ${fromApi?.let { "FOUND '$it'" } ?: "no status / no answer -> Passed"}")
        return fromApi
    }

    companion object {
        const val TAG = "PREV_STATUS"
        private const val TABLE_NAME = ConsumerOcrStatusReader.TABLE
    }
}

@Module
@InstallIn(SingletonComponent::class)
abstract class PreviousStatusModule {
    @Binds
    abstract fun bindPreviousStatusLookup(impl: ApiPreviousStatusLookup): PreviousStatusLookup
}
