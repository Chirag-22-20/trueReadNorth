package com.sujanix.truereadlink.ui.location

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.os.Looper
import com.sujanix.truereadlink.utils.AppLog as Log
import androidx.core.content.ContextCompat
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.sujanix.truereadlink.session.consumerSession

/**
 * Keeps looking for the meter reader's location in the background for the consumer being billed,
 * so reading the meter never waits for GPS (without internet the first fix can take minutes).
 *
 * Every fix goes to ConsumerSession; Submit uses the latest one. It keeps improving the fix and
 * stops once one is accurate to [GOOD_ACCURACY_M], or when another consumer starts.
 */
object LocationTracker {

    private const val TAG = "LOCATION_GATE"
    private const val GOOD_ACCURACY_M = 50f
    /** A last-known position older than this is not used. */
    private const val MAX_FIX_AGE_MS = 2 * 60 * 1000L

    private var appContext: Context? = null
    private var consumerNo: String? = null
    private var callback: LocationCallback? = null
    private var bestAccuracy = Float.MAX_VALUE

    fun hasPermission(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

    /** Starts (or keeps) looking for [consumer]'s location. Safe to call on every check. */
    @SuppressLint("MissingPermission")
    fun start(context: Context, consumer: String) {
        val app = context.applicationContext
        if (!hasPermission(app) || consumer.isBlank()) return
        if (keepCurrentSearch(consumerNo, consumer, callback != null, bestAccuracy)) return
        stop()
        appContext = app
        consumerNo = consumer
        bestAccuracy = Float.MAX_VALUE
        val fused = LocationServices.getFusedLocationProviderClient(app)

        // A recent last-known position is usable straight away.
        fused.lastLocation.addOnSuccessListener { last: Location? ->
            if (last != null && System.currentTimeMillis() - last.time <= MAX_FIX_AGE_MS) offer(app, consumer, last, "last")
        }

        val cb = object : LocationCallback() {
            override fun onLocationResult(result: LocationResult) {
                result.lastLocation?.let { offer(app, consumer, it, "gps") }
            }
        }
        callback = cb
        val request = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 5_000)
            .setMinUpdateIntervalMillis(2_000)
            .build()
        runCatching { fused.requestLocationUpdates(request, cb, Looper.getMainLooper()) }
            .onSuccess { Log.i(TAG, "Looking for location in the background for $consumer") }
            .onFailure { Log.e(TAG, "Could not start location updates", it); callback = null }
    }

    /**
     * Forgets the fix found for the current consumer, so the next [start] looks again. Called when a
     * visit starts or ends (ConsumerSession): the session's fix is cleared then, and keeping the old
     * "good fix" here meant no new search, so the reading was saved with no latitude/longitude
     * (same consumer opened again, or the billing screen reopened). Fixed 2 Nov 2026.
     */
    fun forget() {
        stop()
        consumerNo = null
        bestAccuracy = Float.MAX_VALUE
    }

    /** True while [consumer] is already being searched for, or already has a good fix. */
    internal fun keepCurrentSearch(tracked: String?, consumer: String, searching: Boolean, best: Float): Boolean =
        tracked == consumer && (searching || best <= GOOD_ACCURACY_M)

    internal val trackedConsumer: String? get() = consumerNo

    fun stop() {
        val cb = callback ?: return
        callback = null
        consumerNo?.let { Log.i(TAG, "Stopped looking for location for $it") }
        appContext?.let { LocationServices.getFusedLocationProviderClient(it).removeLocationUpdates(cb) }
    }

    private fun offer(app: Context, consumer: String, location: Location, source: String) {
        if (consumer != consumerNo) return
        if (location.accuracy > bestAccuracy) return // keep the better fix we already have
        bestAccuracy = location.accuracy
        app.consumerSession().saveLocation(consumer, location.latitude.toString(), location.longitude.toString())
        Log.i(TAG, "Location fix ($source) for $consumer: ${location.latitude}, ${location.longitude} accuracy=${location.accuracy}m")
        if (location.accuracy <= GOOD_ACCURACY_M) stop()
    }
}
