package com.sujanix.truereadlink.ui.summary

import com.sujanix.truereadlink.utils.AppLog as Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

/**
 * Runs the summary Submit: photos in the background, then the upload record, then back to the
 * billing app. One submit at a time (a second tap is ignored until the first one ends).
 *
 * The steps and their order are the same as the old SummaryScreen.sendDataBack(); what changed:
 * - photo copy / stamp / resize runs on a background thread (it ran on the main thread, so the
 *   screen froze on Submit);
 * - a second tap no longer starts a second submit (it used to redo the calculations while the
 *   first submit was still saving);
 * - a failure shows a message instead of crashing (photo step) or failing silently (save step).
 */
@HiltViewModel
class SummaryViewModel @Inject constructor() : ViewModel() {

    private val _isSubmitting = MutableStateFlow(false)
    val isSubmitting: StateFlow<Boolean> = _isSubmitting.asStateFlow()

    /** Called before the calculations; false while a submit is already running. */
    fun tryStartSubmit(): Boolean {
        if (_isSubmitting.value) return false
        _isSubmitting.value = true
        return true
    }

    fun submit(
        preparer: SummaryImagePreparer,
        kwhImage: String,
        kvahImage: String,
        mdImage: String,
        pfImage: String,
        latitude: String,
        longitude: String,
        onImageMissing: () -> Unit,
        onImagesReady: (PreparedImages) -> Unit,
        buildAndSave: suspend () -> Unit,
        onDone: () -> Unit,
        onError: () -> Unit,
    ) {
        viewModelScope.launch {
            var finished = false
            try {
                val prepared = withContext(Dispatchers.IO) {
                    preparer.prepare(kwhImage, kvahImage, mdImage, pfImage, latitude, longitude)
                }
                if (prepared == null) {
                    onImageMissing()
                    return@launch
                }
                onImagesReady(prepared)
                withContext(Dispatchers.IO) { buildAndSave() }
                finished = true
                onDone()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Failed to save or sync summary", e)
                onError()
            } finally {
                // Success leaves the screen (and keeps the button disabled until it closes).
                if (!finished) _isSubmitting.value = false
            }
        }
    }

    private companion object {
        const val TAG = "SUMMARY_SUBMIT"
    }
}
