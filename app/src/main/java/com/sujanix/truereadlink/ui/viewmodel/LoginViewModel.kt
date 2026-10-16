package com.sujanix.truereadlink.ui.viewmodel

import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sujanix.truereadlink.data.local.entity.SectionData
import com.sujanix.truereadlink.data.model.LoginData
import com.sujanix.truereadlink.data.remote.Resource
import com.sujanix.truereadlink.data.repository.UserRepository
import com.sujanix.truereadlink.data.remote.response.LoginResponse
import com.sujanix.truereadlink.data.remote.response.RegisterData
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.launch
import javax.inject.Inject


/**
 * ViewModel for managing login-related data and operations.
 * Handles user login, saving user data, and fetching section data.
 *
 * @property repository The user repository used for data operations.
 */
@HiltViewModel
class LoginViewModel @Inject constructor(
    private val repository: UserRepository,
) : ViewModel() {
    /**
     * LiveData holding the login response resource.
     * It emits a [Resource.Loading] state while the login request is in progress,
     * and [Resource.Success] or [Resource.Error] upon completion.
     */
    private val _loginResponse: MutableLiveData<Resource<LoginResponse>> = MutableLiveData()
    val loginResponse: LiveData<Resource<LoginResponse>>
        get() = _loginResponse

    /**
     * Initiates a login request with the provided [loginData].
     * Updates [loginResponse] with the loading state, then with the result from [repository.loginUser].
     *
     * @param loginData The login credentials provided by the user.
     */
    fun loginUser(
        loginData: LoginData
    ) = viewModelScope.launch {
        _loginResponse.value = Resource.Loading
        _loginResponse.value = repository.loginUser(loginData)
    }

    /**
     * Saves the user data to the repository.
     *
     * @param registerUser The user data to be saved.
     */
    fun saveUserData(registerUser: RegisterData)  = viewModelScope.launch {
        repository.saveUserData(registerUser)
    }
    /**
     * LiveData holding the section data response resource.
     * It emits a [Resource.Loading] state while the section data request is in progress,
     * and [Resource.Success] or [Resource.Error] upon completion.
     */
    private val _sectionDataResponse: MutableLiveData<Resource<List<SectionData>>> =
        MutableLiveData()
    val sectionDataResponse: LiveData<Resource<List<SectionData>>>
        get() = _sectionDataResponse

    /**
     * Fetches section data from the repository.
     * Updates [sectionDataResponse] with the loading state, then with the result from [repository.getSectionDataApi].
     */
    fun getSectionData(){
        viewModelScope.launch {
            _sectionDataResponse.postValue(Resource.Loading)
            _sectionDataResponse.postValue(repository.getSectionDataApi())
        }
    }
}
