package com.sujanix.truereadlink.ui.viewmodel

import android.net.Uri
import androidx.lifecycle.ViewModel
import com.sujanix.truereadlink.data.model.StatusAbnormality
import com.sujanix.truereadlink.data.model.StatusUiState
import com.sujanix.truereadlink.session.ConsumerSession
import com.sujanix.truereadlink.session.PreviousStatusLookup
import com.sujanix.truereadlink.session.PreviousStatusRules
import com.sujanix.truereadlink.session.LocalPreviousStatusLookup.Companion.TAG as PREV_STATUS_TAG
import com.sujanix.truereadlink.utils.AppLog as Log
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.launch
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import javax.inject.Inject

@HiltViewModel
class StatusViewModel @Inject constructor(
    private val session: ConsumerSession,
    private val previousStatusLookup: PreviousStatusLookup,
) : ViewModel() {

    private val _uiState = MutableStateFlow(StatusUiState())
    val uiState: StateFlow<StatusUiState> = _uiState.asStateFlow()

    /**
     * Previous kWh status from this phone's saved readings (no API call). Consumer not found,
     * or the lookup fails, gives "Failed".
     */
    fun loadPreviousStatus(consumerNo: String) {
        viewModelScope.launch {
            Log.i(PREV_STATUS_TAG, "consumer=$consumerNo lookup started")
            val lookup = runCatching { previousStatusLookup.latestKwhStatus(consumerNo) }
            lookup.exceptionOrNull()?.let { Log.w(PREV_STATUS_TAG, "lookup error: ${it.javaClass.simpleName} -> Failed") }
            val latest = lookup.getOrNull()
            val resolved = PreviousStatusRules.resolve(latest)
            Log.i(
                PREV_STATUS_TAG,
                "consumer=$consumerNo RESULT=$resolved (found='${latest ?: "nothing"}'; Passed stays Passed, anything else = Failed)"
            )
            setPreviousStatus(consumerNo, resolved)
        }
    }


    fun setPreviousStatus(status: String) {
        _uiState.update {
            it.copy(previousStatus = status)
        }
    }

    /** Also shares it with reading screens that are already open (see [ConsumerSession]). */
    fun setPreviousStatus(consumerNo: String, status: String) {
        setPreviousStatus(status)
        session.publishPreviousStatus(consumerNo, status)
    }
    fun setStatus(value: String) {
        _uiState.update {
            it.copy(
                status = value,
                isSpecialStatus = value == "Door Locked" ||
                        value == "Meter Defective",
                isEverythingOk = value == "Ok",
                showAbnormalities = value != "Ok"
            )
        }
    }

    fun setImageUri(value: Uri?) {
        _uiState.update {
            it.copy(imageUri = value)
        }
    }

    fun setCameraOpen(value: Boolean) {
        _uiState.update {
            it.copy(isCameraOpen = value)
        }
    }

    fun setAbnormalities(value: String) {
        _uiState.update {
            it.copy(
                abnormalities = value,
                isEverythingOk = value.isBlank()
            )
        }
    }

    fun setAbnormalityDialog(value: Boolean) {
        _uiState.update {
            it.copy(
                showAbnormalityDialog = value
            )
        }
    }

    fun setShowAbnormalities(value: Boolean) {
        _uiState.update {
            it.copy(showAbnormalities = value)
        }
    }

    fun setRemark(value: String) {
        _uiState.update {
            it.copy(remark = value)
        }
    }

    fun setEverythingOk(value: Boolean) {
        _uiState.update {
            it.copy(
                isEverythingOk = value,
                status = if (value) "Ok" else "Abnormal",
                isSpecialStatus = false,
                showAbnormalities = !value,
                abnormalities = if (value) "" else it.abnormalities,
                selectedAbnormalityId =
                    if (value) null else it.selectedAbnormalityId
            )
        }
    }

    fun setDataPresent(value: Boolean) {
        _uiState.update {
            it.copy(isDataPresent = value)
        }
    }

    fun setHasKwh(value: Boolean) {
        _uiState.update {
            it.copy(hasKwh = value)
        }
    }

    fun setHasMd(value: Boolean) {
        _uiState.update {
            it.copy(hasMd = value)
        }
    }

    fun setHasPf(value: Boolean) {
        _uiState.update {
            it.copy(hasPf = value)
        }
    }

    fun setHasKvah(value: Boolean) {
        _uiState.update {
            it.copy(hasKvah = value)
        }
    }

    fun setHasEkwh(value: Boolean) {
        _uiState.update {
            it.copy(hasEkwh = value)
        }
    }

    fun setHasEkvah(value: Boolean) {
        _uiState.update {
            it.copy(hasEkvah = value)
        }
    }

    fun setShowMd(value: Boolean) {
        _uiState.update {
            it.copy(showMd = value)
        }
    }

    fun setShowPf(value: Boolean) {
        _uiState.update {
            it.copy(showPf = value)
        }
    }

    fun setShowKvah(value: Boolean) {
        _uiState.update {
            it.copy(showKvah = value)
        }
    }

    fun setShowEkwh(value: Boolean) {
        _uiState.update {
            it.copy(showEkwh = value)
        }
    }

    fun setShowEkvah(value: Boolean) {
        _uiState.update {
            it.copy(showEkvah = value)
        }
    }

    fun setOfflineMode(value: Boolean) {
        _uiState.update {
            it.copy(
                isOfflineMode = value,
                showSaveForLater = value
            )
        }
    }

    /**
     * Offline status lock (see StatusRules.statusLock): set once and kept for the rest of the
     * visit, also if the internet comes back. There is no undo.
     */
    fun lockStatus(value: String) {
        _uiState.update {
            if (it.lockedStatus != null) it else it.copy(lockedStatus = value)
        }
    }

    fun setKwhNeedsReverify(value: Boolean) {
        _uiState.update {
            it.copy(kwhNeedsReverify = value)
        }
    }

    fun setShowSaveForLater(value: Boolean) {
        _uiState.update {
            it.copy(showSaveForLater = value)
        }
    }

    fun setClickable(value: Boolean) {
        _uiState.update {
            it.copy(isClickable = value)
        }
    }

    fun setClick(value: Boolean) {
        _uiState.update {
            it.copy(isClick = value)
        }
    }

    fun setLocation(latitude: String, longitude: String) {
        _uiState.update {
            it.copy(
                latitude = latitude,
                longitude = longitude,
                isLocationFetched = true
            )
        }
    }

    fun setLocationFetched(value: Boolean) {
        _uiState.update {
            it.copy(isLocationFetched = value)
        }
    }

    fun setConsumerNo(value: String) {
        _uiState.update {
            it.copy(consumerNo = value)
        }
    }

    fun setMrPhone(value: String) {
        _uiState.update {
            it.copy(mrPhone = value)
        }
    }

    fun setLoading(value: Boolean) {
        _uiState.update {
            it.copy(isLoading = value)
        }
    }

    fun setNBPDCL(value: Boolean) {
        _uiState.update {
            it.copy(isNBPDCL = value)
        }
    }

    fun reset() {
        _uiState.value = StatusUiState()
    }

    fun getAbnormalities(): List<StatusAbnormality> {
        return listOf(
            StatusAbnormality(
                "Meter",
                "Inside the Premises",
                "Meter Shifting to Doorbell Loc",
                2
            ),
            StatusAbnormality(
                "Meter",
                "On Height",
                "Meter On Height",
                3
            ),
            StatusAbnormality(
                "Meter",
                "Dirty",
                "Dirty Meter",
                4
            ),
            StatusAbnormality(
                "Meter",
                "Broken",
                "Meter Broken/Seal",
                5
            ),
            StatusAbnormality(
                "Meter",
                "Broken Seal",
                "Meter Broken/Seal",
                6
            ),
            StatusAbnormality(
                "Meter",
                "No Meter",
                "No Meter",
                7
            ),
            StatusAbnormality(
                "Meter",
                "Bypass",
                "Meter Bypass",
                8
            ),
            StatusAbnormality(
                "Meter",
                "Electro-Mechanical",
                "Electro-Mechanical Meter",
                8
            ),
            StatusAbnormality(
                "Meter",
                "Serial Mismatch",
                "Meter Number Mismatch",
                9
            ),
            StatusAbnormality(
                "Meter",
                "Digits Mismatch",
                "Mtr. Digit Mismatch",
                10
            ),
            StatusAbnormality(
                "Suspected",
                "Theft",
                "Theft",
                11
            ),
            StatusAbnormality(
                "Suspected",
                "Faulty",
                "Suspected Faulty",
                12
            ),
            StatusAbnormality(
                "Consumer",
                "Refused Reading",
                "Reading Refused by Consumer",
                13
            ),
            StatusAbnormality(
                "Consumer",
                "Untraceable",
                "Consumer Not Traceable",
                14
            ),
            StatusAbnormality(
                "Consumer",
                "Category Mismatch",
                "Category Mismatch",
                15
            )
        )
    }


    fun selectAbnormality(
        id: Int,
        value: String
    ) {
        _uiState.update {
            it.copy(
                selectedAbnormalityId = id,
                abnormalities = value
            )
        }
    }
}