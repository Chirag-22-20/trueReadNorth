package com.sujanix.truereadlink.session

import android.content.Context
import com.sujanix.truereadlink.utils.AppLog as Log
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Everything about the consumer being read that the screens share: meter type, the
 * "KVA / PF / kVAh available?" answers, the confirmed kWh reading and the previous billing
 * status. Every screen reads and writes these here instead of its own copy.
 *
 * Storage is unchanged: the same "app_prefs" keys and values as before (meter_type, meter_kva,
 * meter_kva_cal, meter_pf, meter_kvah, KWH_Reading), so nothing saved on phones changes meaning.
 * The previous status lives in memory (it comes from the server for each visit).
 *
 * Choices belong to one consumer: they are cleared when a different consumer opens and after the
 * summary is saved. (The old Fragment screens cleared them after each submit; the Compose screens
 * had lost that, which let "KVA not available" leak into the next consumers.)
 */
@Singleton
class ConsumerSession @Inject constructor(
    @ApplicationContext context: Context,
) {
    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private val previousStatuses = MutableStateFlow<Map<String, String>>(emptyMap())
    private val locations = MutableStateFlow<Map<String, Pair<String, String>>>(emptyMap())

    // ---------------------------------------------------------------- consumer lifecycle

    /**
     * The billing app opened [consumerNo]. A different consumer starts clean; the same consumer
     * (reopened before submitting) keeps its choices.
     */
    fun begin(consumerNo: String) {
        locations.value = emptyMap() // every visit needs its own fresh GPS fix
        com.sujanix.truereadlink.ui.location.LocationTracker.forget() // ...so search again (see forget)
        if (consumerNo.isBlank()) return
        val previous = prefs.getString(KEY_CONSUMER, null)
        if (previous == consumerNo) return
        clearChoices(reason = "new consumer (previous=$previous)")
        prefs.edit().putString(KEY_CONSUMER, consumerNo).apply()
    }

    /** The consumer's summary was saved. */
    fun finish(consumerNo: String) {
        locations.update { it - consumerNo }
        com.sujanix.truereadlink.ui.location.LocationTracker.forget()
        clearChoices(reason = "summary saved for $consumerNo")
        prefs.edit().remove(KEY_CONSUMER).apply()
    }

    private fun clearChoices(reason: String) {
        val editor = prefs.edit()
        CONSUMER_KEYS.forEach { editor.remove(it) }
        editor.commit() // read synchronously by the screens that open next
        Log.i(TAG, "Cleared per-consumer choices: $reason")
    }

    // ---------------------------------------------------------------- meter type

    /** "analog" / "digital" / "unknown" from the Engine, or "" before the first reading. */
    val meterType: String get() = prefs.getString(KEY_METER_TYPE, "").orEmpty()

    fun saveMeterType(type: String) {
        prefs.edit().putString(KEY_METER_TYPE, type).apply()
    }

    // ---------------------------------------------------------------- availability choices

    /**
     * Raw stored answer for [key] (KEY_KVA, KEY_PF, KEY_KVAH), read exactly as before with
     * getString(key, "").
     */
    fun choice(key: String): String? = prefs.getString(key, "")

    fun saveChoice(key: String, value: String) {
        prefs.edit().putString(key, value).apply()
    }

    /** The answer is taken back: the question is open again. */
    fun clearChoice(key: String) {
        val editor = prefs.edit().remove(key)
        if (key == KEY_KVA) editor.remove(KEY_KVA_CAL)
        editor.commit() // read synchronously by the screens
    }

    /**
     * Readings filled because the kWh meter is analog ("KVAH", "MD", "PF"). Kept apart from the
     * reader's own "not available" answers, which the reader may take back.
     */
    val analogFilled: Set<String>
        get() = prefs.getString(KEY_ANALOG_FILLED, "").orEmpty().split(',').filter { it.isNotBlank() }.toSet()

    fun saveAnalogFilled(keys: Set<String>) {
        prefs.edit().putString(KEY_ANALOG_FILLED, keys.joinToString(",")).commit()
    }

    val isKvaCalculated: Boolean get() = choice(KEY_KVA) == KVA_NOT_AVAILABLE
    val isPfCalculated: Boolean get() = choice(KEY_PF) == PF_NOT_AVAILABLE
    val isKvahCalculated: Boolean get() = choice(KEY_KVAH) == KVAH_NOT_AVAILABLE

    /** Analog meter: the parameters the kWh screen fills with defaults are not captured. */
    fun markKvahNotAvailable() = saveChoice(KEY_KVAH, KVAH_NOT_AVAILABLE)

    fun markKvaNotAvailable() {
        prefs.edit().putString(KEY_KVA_CAL, KVA_NOT_AVAILABLE).putString(KEY_KVA, KVA_NOT_AVAILABLE).apply()
    }

    fun markPfNotAvailable() = saveChoice(KEY_PF, PF_NOT_AVAILABLE)

    // ---------------------------------------------------------------- confirmed kWh reading

    /** The kWh reading confirmed on the kWh screen (kVAh "not available" uses it). */
    val kwhReading: String get() = prefs.getString(KEY_KWH_READING, "").orEmpty()

    fun saveKwhReading(value: String) {
        prefs.edit().putString(KEY_KWH_READING, value).commit() // read synchronously by kVAh
    }

    // ---------------------------------------------------------------- location
    /**
     * The meter reader's GPS fix for this visit, found in the background after the Status screen
     * (LocationTracker). Kept in memory; Submit uses it when the billing app sends no LAT / LONG.
     */
    fun saveLocation(consumerNo: String, latitude: String, longitude: String) {
        if (consumerNo.isBlank() || latitude.isBlank() || longitude.isBlank()) return
        locations.update { it + (consumerNo to (latitude to longitude)) }
    }

    fun location(consumerNo: String): Pair<String, String>? = locations.value[consumerNo]

    /** Emits the latest fix (or null) so a fix that arrives late still reaches the Summary screen. */
    fun observeLocation(consumerNo: String): Flow<Pair<String, String>?> =
        locations.map { it[consumerNo] }.distinctUntilChanged()

    // ---------------------------------------------------------------- previous billing status

    /**
     * "Passed" / "Failed" from this phone's meter_table (see PreviousStatus.kt). Screens that
     * are already open pick it up through [observePreviousStatus].
     */
    fun publishPreviousStatus(consumerNo: String, status: String) {
        if (consumerNo.isBlank() || status.isBlank()) return
        previousStatuses.update { it + (consumerNo to status) }
    }

    fun previousStatus(consumerNo: String): String = previousStatuses.value[consumerNo].orEmpty()

    fun observePreviousStatus(consumerNo: String): Flow<String> =
        previousStatuses.map { it[consumerNo].orEmpty() }.filter { it.isNotBlank() }.distinctUntilChanged()

    companion object {
        private const val TAG = "ConsumerSession"
        private const val PREFS = "app_prefs"
        private const val KEY_CONSUMER = "session_consumer_no"

        const val KEY_METER_TYPE = "meter_type"
        const val KEY_KVA = "meter_kva"
        const val KEY_KVA_CAL = "meter_kva_cal"
        const val KEY_PF = "meter_pf"
        const val KEY_KVAH = "meter_kvah"
        const val KEY_KWH_READING = "KWH_Reading"
        private const val KEY_ANALOG_FILLED = "analog_filled"

        const val KVA_NOT_AVAILABLE = "KVANOT"
        const val PF_NOT_AVAILABLE = "PFNOT"
        const val KVAH_NOT_AVAILABLE = "KVAHNOT"

        private val CONSUMER_KEYS = listOf(
            KEY_KVA, KEY_KVA_CAL, KEY_PF, KEY_KVAH, KEY_METER_TYPE, KEY_KWH_READING, KEY_ANALOG_FILLED
        )
    }
}

@EntryPoint
@InstallIn(SingletonComponent::class)
interface ConsumerSessionEntryPoint {
    fun consumerSession(): ConsumerSession
}

/** For places Hilt does not inject into (composables, activities). */
fun Context.consumerSession(): ConsumerSession =
    EntryPointAccessors.fromApplication(applicationContext, ConsumerSessionEntryPoint::class.java)
        .consumerSession()
