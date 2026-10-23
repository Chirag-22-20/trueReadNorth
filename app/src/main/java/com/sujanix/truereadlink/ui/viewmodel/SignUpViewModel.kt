package com.sujanix.truereadlink.ui.viewmodel

import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sujanix.truereadlink.data.local.entity.SectionData
import com.sujanix.truereadlink.data.remote.Resource
import com.sujanix.truereadlink.data.repository.UserRepository
import com.sujanix.truereadlink.data.remote.response.ApiResponse
import com.sujanix.truereadlink.data.remote.response.RegisterData
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.launch
import java.io.File
import javax.inject.Inject

@HiltViewModel
class SignUpViewModel @Inject constructor(
    private val repository: UserRepository,
) : ViewModel() {

    private val _signUpResponse: MutableLiveData<Resource<ApiResponse<Nothing>>> =
        MutableLiveData()

    val signUpResponse: LiveData<Resource<ApiResponse<Nothing>>>
        get() = _signUpResponse

    fun signUp(
        registerUser: RegisterData
    ) = viewModelScope.launch {
        _signUpResponse.value = Resource.Loading
        _signUpResponse.value = repository.registerUser(registerUser)
    }

    /**
     * Uploads the reader's photo and registers only after S3 confirms it, so an account is
     * never created with a photo link that points nowhere.
     */
    fun registerWithPhoto(photo: File, buildRequest: (photoUrl: String) -> RegisterData) =
        viewModelScope.launch {
            _signUpResponse.value = Resource.Loading
            val photoUrl = try {
                repository.uploadReaderPhoto(photo)
            } catch (e: Exception) {
                _signUpResponse.value = Resource.Failure(
                    isNetworkError = true,
                    errorCode = null,
                    message = "Photo upload failed. Check your internet connection and try again.",
                    errorBody = null
                )
                return@launch
            }
            _signUpResponse.value = repository.registerUser(buildRequest(photoUrl))
        }


    // Section data
    private val _sectionData: MutableLiveData<List<SectionData>> =
        MutableLiveData()

    val sectionData: LiveData<List<SectionData>>
        get() = _sectionData

    fun getSectionData() {
        viewModelScope.launch {
            try {
                val sections = repository.getSectionData()
                _sectionData.postValue(sections)
            } catch (e: Exception) {
                _sectionData.postValue(emptyList())
            }
        }
    }
}