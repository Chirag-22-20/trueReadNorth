package com.sujanix.truereadlink.ui.viewmodel

import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sujanix.truereadlink.data.remote.Resource
import com.sujanix.truereadlink.data.repository.UserRepository
import com.sujanix.truereadlink.data.remote.response.ApiResponse
import com.sujanix.truereadlink.data.remote.response.RegisterData
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.launch
import javax.inject.Inject


/**
 * ViewModel for handling user sign-up operations.
 * Manages sign-up process and provides the result through LiveData.
 *
 * @property repository The repository used for user-related operations, such as sign-up.
 */
@HiltViewModel
class SignUpViewModel @Inject constructor(
    private val repository: UserRepository,
) : ViewModel() {

    /**
     * LiveData object that holds the sign-up response, which can be of type [Resource].
     * It represents the status of the sign-up operation (e.g., success, loading, error).
     */
    private val _signUpResponse: MutableLiveData<Resource<ApiResponse<Nothing>>> = MutableLiveData()
    val signUpResponse: LiveData<Resource<ApiResponse<Nothing>>>
        get() = _signUpResponse

    /**
     * Initiates the sign-up process for a user.
     * Updates the [_signUpResponse] LiveData with the status of the sign-up operation.
     *
     * @param registerUser The data required for user registration.
     */
    fun signUp(
        registerUser: RegisterData
    ) = viewModelScope.launch {
        _signUpResponse.value = Resource.Loading
        _signUpResponse.value = repository.registerUser(registerUser)
    }
}
