package com.sujanix.truereadlink.ui.location

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Location
import android.net.Uri
import android.provider.Settings
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.google.android.gms.common.api.ResolvableApiException
import com.google.android.gms.location.CurrentLocationRequest
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.LocationSettingsRequest
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource

/**
 * Billing is not allowed without the meter reader's location.
 *
 * Checked EVERY time: whenever the Status screen is shown and whenever the app comes back to the
 * front, it checks the permission and that location is switched on, and takes a fresh fix. Until
 * that passes, a dialog that cannot be dismissed covers the screen:
 *   1. location permission  -> asks for it (or opens the app's settings if it was denied for good)
 *   2. location switched off -> the system "Turn on location" popup; if refused, Open Settings
 *   3. waiting for a fix     -> "Getting your location..." (GPS works without internet too)
 * If location is switched off later, the screen is blocked again at the next check.
 * [onLocation] gets each new fix; [onLost] is called whenever billing must wait for a location;
 * [onExit] leaves billing (back to the billing app).
 */
@Composable
fun LocationGate(
    onLocation: (latitude: String, longitude: String) -> Unit,
    onLost: () -> Unit,
    onExit: () -> Unit,
) {
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    val fused = remember(context) { LocationServices.getFusedLocationProviderClient(context) }
    val settingsClient = remember(context) { LocationServices.getSettingsClient(context) }
    val currentOnLocation by rememberUpdatedState(onLocation)
    val currentOnLost by rememberUpdatedState(onLost)

    var state by remember { mutableStateOf(GateState.CHECKING) }
    /** A system dialog (permission / turn on location) is open: ignore resume events meanwhile. */
    var systemDialogOpen by remember { mutableStateOf(false) }
    var permissionAsked by remember { mutableStateOf(false) }
    var turnOnPopupShown by remember { mutableStateOf(false) }

    LaunchedEffect(state) {
        Log.d(TAG, "state=$state")
        if (state != GateState.READY) currentOnLost()
    }

    fun hasPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

    /** [quiet]: already have a fix; refresh it without blocking, keep the old one if no new fix comes. */
    @SuppressLint("MissingPermission")
    fun fetchFix(quiet: Boolean) {
        if (!hasPermission()) { state = GateState.NO_PERMISSION; return }
        if (!quiet) state = GateState.FETCHING
        val request = CurrentLocationRequest.Builder()
            .setPriority(Priority.PRIORITY_HIGH_ACCURACY)
            .setMaxUpdateAgeMillis(MAX_FIX_AGE_MS)
            .setDurationMillis(FIX_TIMEOUT_MS)
            .build()
        fused.getCurrentLocation(request, CancellationTokenSource().token)
            .addOnSuccessListener { location: Location? ->
                if (location != null) {
                    accept(location, "current", currentOnLocation) { state = GateState.READY }
                } else {
                    // No new fix in time: accept the last known one only if it is recent.
                    fused.lastLocation.addOnSuccessListener { last: Location? ->
                        val fresh = last != null && System.currentTimeMillis() - last.time <= MAX_FIX_AGE_MS
                        when {
                            fresh -> accept(last!!, "last", currentOnLocation) { state = GateState.READY }
                            quiet -> Log.w(TAG, "No new fix on refresh; keeping the current one")
                            else -> { Log.w(TAG, "No location fix yet"); state = GateState.NO_FIX }
                        }
                    }.addOnFailureListener { if (!quiet) state = GateState.NO_FIX }
                }
            }
            .addOnFailureListener {
                Log.e(TAG, "Location request failed", it)
                if (!quiet) state = GateState.NO_FIX
            }
    }

    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        systemDialogOpen = false
        val granted = result[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            result[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        state = when {
            granted -> GateState.CHECKING
            activity != null && !ActivityCompat.shouldShowRequestPermissionRationale(activity, Manifest.permission.ACCESS_FINE_LOCATION) ->
                GateState.PERMISSION_BLOCKED
            else -> GateState.NO_PERMISSION
        }
    }

    val turnOnLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
        systemDialogOpen = false
        if (result.resultCode == Activity.RESULT_OK) {
            Log.i(TAG, "Location turned on from the system popup")
            fetchFix(quiet = false)
        } else {
            Log.w(TAG, "Reader declined to turn location on")
            state = GateState.LOCATION_OFF
        }
    }

    fun askPermission() {
        permissionAsked = true
        systemDialogOpen = true
        permissionLauncher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
    }

    /** The full check: permission -> location switched on -> fresh fix. */
    fun check(reason: String) {
        if (systemDialogOpen) return
        Log.d(TAG, "check ($reason), state=$state")
        if (!hasPermission()) {
            when {
                state == GateState.PERMISSION_BLOCKED -> Unit // waits for the reader to allow it in Settings
                !permissionAsked -> { state = GateState.NO_PERMISSION; askPermission() }
                else -> state = GateState.NO_PERMISSION
            }
            return
        }
        val hadFix = state == GateState.READY
        val settingsRequest = LocationSettingsRequest.Builder()
            .addLocationRequest(LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 1_000).build())
            .setAlwaysShow(true)
            .build()
        settingsClient.checkLocationSettings(settingsRequest)
            .addOnSuccessListener { fetchFix(quiet = hadFix) }
            .addOnFailureListener { e ->
                Log.w(TAG, "Location is switched off")
                state = GateState.LOCATION_OFF
                // The system popup once per check cycle; after a refusal, Open Settings is offered.
                if (e is ResolvableApiException && !turnOnPopupShown) {
                    turnOnPopupShown = true
                    systemDialogOpen = true
                    runCatching { turnOnLauncher.launch(IntentSenderRequest.Builder(e.resolution).build()) }
                        .onFailure { systemDialogOpen = false }
                }
            }
    }

    // Every time the screen is shown and every time the app comes back to the front
    // (the observer also receives ON_RESUME right away when the screen opens).
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) check("resume")
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    // After the permission is granted the check continues from here.
    LaunchedEffect(state) {
        if (state == GateState.CHECKING && hasPermission() && !systemDialogOpen) check("permission granted")
    }

    if (state == GateState.READY) return

    val (title, message) = when (state) {
        GateState.NO_PERMISSION -> "Location permission needed" to
            "TrueRead Link needs your location to bill this consumer. Please allow location access."
        GateState.PERMISSION_BLOCKED -> "Location permission is off" to
            "Location access was denied. Open the app settings, tap Permissions > Location and choose Allow."
        GateState.LOCATION_OFF -> "Location required" to
            "Please turn ON your location to continue. Billing is not allowed without location."
        GateState.NO_FIX -> "Location not found yet" to
            "Your location is on but no GPS fix was found. Move to an open area or near a window and try again."
        else -> "Getting your location..." to "Please wait. This can take a few seconds."
    }

    AlertDialog(
        onDismissRequest = { /* cannot be dismissed: billing needs location */ },
        properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false),
        title = { Text(title) },
        text = {
            if (state == GateState.CHECKING || state == GateState.FETCHING) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(modifier = Modifier_size24)
                    Text(message)
                }
            } else {
                Text(message)
            }
        },
        confirmButton = {
            when (state) {
                GateState.NO_PERMISSION -> TextButton(onClick = { askPermission() }) { Text("Allow") }
                GateState.PERMISSION_BLOCKED -> TextButton(onClick = {
                    context.startActivity(
                        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    )
                }) { Text("Open Settings") }
                GateState.LOCATION_OFF -> TextButton(onClick = {
                    context.startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }) { Text("Open Settings") }
                GateState.NO_FIX -> TextButton(onClick = { turnOnPopupShown = false; state = GateState.FETCHING; check("try again") }) { Text("Try again") }
                else -> Unit
            }
        },
        dismissButton = {
            TextButton(onClick = onExit) { Text("Exit") }
        },
    )
}

private enum class GateState { CHECKING, NO_PERMISSION, PERMISSION_BLOCKED, LOCATION_OFF, FETCHING, NO_FIX, READY }

private const val TAG = "LOCATION_GATE"
private const val FIX_TIMEOUT_MS = 30_000L
/** A fix older than this is not accepted as the reading's location. */
private const val MAX_FIX_AGE_MS = 2 * 60 * 1000L

private val Modifier_size24 = androidx.compose.ui.Modifier.size(24.dp)

private fun accept(location: Location, source: String, onLocation: (String, String) -> Unit, done: () -> Unit) {
    Log.i(TAG, "Location fix ($source): ${location.latitude}, ${location.longitude} accuracy=${location.accuracy}m")
    onLocation(location.latitude.toString(), location.longitude.toString())
    done()
}

private fun Context.findActivity(): Activity? {
    var c: Context? = this
    while (c is ContextWrapper) {
        if (c is Activity) return c
        c = c.baseContext
    }
    return null
}
