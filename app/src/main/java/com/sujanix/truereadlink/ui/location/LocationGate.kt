package com.sujanix.truereadlink.ui.location

import com.sujanix.truereadlink.ui.i18n.tr

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import com.sujanix.truereadlink.utils.AppLog as Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.AlertDialog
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.window.DialogProperties
import androidx.core.app.ActivityCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.google.android.gms.common.api.ResolvableApiException
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.LocationSettingsRequest
import com.google.android.gms.location.Priority

/**
 * Billing needs location switched ON.
 *
 * Checked every time the Status screen is shown and every time the app comes back to the front.
 * Only two things block the screen (with a dialog that cannot be dismissed):
 *   1. no location permission -> asks for it (or opens the app's settings if denied for good)
 *   2. location switched off  -> the system "Turn on location" popup; if refused, Open Settings
 * Once location is on, the reader can bill straight away: the GPS fix is looked for in the
 * background by [LocationTracker] (it can take long without internet) and Submit uses it when found.
 *
 * [onReady] / [onBlocked] tell the screen whether billing may continue. [onExit] leaves billing.
 */
@Composable
fun LocationGate(
    consumerNo: String,
    onReady: () -> Unit,
    onBlocked: () -> Unit,
    onExit: () -> Unit,
) {
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    val settingsClient = remember(context) { LocationServices.getSettingsClient(context) }
    val currentOnReady by rememberUpdatedState(onReady)
    val currentOnBlocked by rememberUpdatedState(onBlocked)

    var state by remember { mutableStateOf(GateState.CHECKING) }
    /** A system dialog (permission / turn on location) is open: ignore resume events meanwhile. */
    var systemDialogOpen by remember { mutableStateOf(false) }
    var permissionAsked by remember { mutableStateOf(false) }
    var turnOnPopupShown by remember { mutableStateOf(false) }

    LaunchedEffect(state) {
        Log.d(TAG, "state=$state consumer=$consumerNo")
        if (state == GateState.READY) {
            turnOnPopupShown = false // if location is switched off later, the popup is offered again
            LocationTracker.start(context, consumerNo)
            currentOnReady()
        } else {
            currentOnBlocked()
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
            state = GateState.READY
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

    /** Permission, then location switched on. Works offline (no fix is needed here). */
    fun check(reason: String) {
        if (systemDialogOpen) return
        Log.d(TAG, "check ($reason), state=$state")
        if (!LocationTracker.hasPermission(context)) {
            when {
                state == GateState.PERMISSION_BLOCKED -> Unit // waits for the reader to allow it in Settings
                !permissionAsked -> { state = GateState.NO_PERMISSION; askPermission() }
                else -> state = GateState.NO_PERMISSION
            }
            return
        }
        val settingsRequest = LocationSettingsRequest.Builder()
            .addLocationRequest(LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 1_000).build())
            .setAlwaysShow(true)
            .build()
        settingsClient.checkLocationSettings(settingsRequest)
            .addOnSuccessListener { state = GateState.READY }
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
        if (state == GateState.CHECKING && LocationTracker.hasPermission(context) && !systemDialogOpen) check("permission granted")
    }

    if (state == GateState.READY || state == GateState.CHECKING) return

    val (title, message) = when (state) {
        GateState.NO_PERMISSION -> "Location permission needed" to
            "TrueRead Link needs your location to bill this consumer. Please allow location access."
        GateState.PERMISSION_BLOCKED -> "Location permission is off" to
            "Location access was denied. Open the app settings, tap Permissions > Location and choose Allow."
        else -> "Location required" to
            "Please turn ON your location to continue. Billing is not allowed without location."
    }

    AlertDialog(
        onDismissRequest = { /* cannot be dismissed: billing needs location */ },
        properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false),
        title = { Text(tr(title)) },
        text = { Text(tr(message)) },
        confirmButton = {
            when (state) {
                GateState.NO_PERMISSION -> TextButton(onClick = { askPermission() }) { Text(tr("Allow")) }
                GateState.PERMISSION_BLOCKED -> TextButton(onClick = {
                    context.startActivity(
                        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    )
                }) { Text(tr("Open Settings")) }
                else -> TextButton(onClick = {
                    context.startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }) { Text(tr("Open Settings")) }
            }
        },
        dismissButton = {
            TextButton(onClick = onExit) { Text(tr("Exit")) }
        },
    )
}

private enum class GateState { CHECKING, NO_PERMISSION, PERMISSION_BLOCKED, LOCATION_OFF, READY }

private const val TAG = "LOCATION_GATE"

private fun Context.findActivity(): Activity? {
    var c: Context? = this
    while (c is ContextWrapper) {
        if (c is Activity) return c
        c = c.baseContext
    }
    return null
}
