package com.sujanix.truereadlink.data.remote.response

/**
 * A data class representing the response from a login API.
 *
 * @property message A string containing a message related to the login request. This can include information such as success or error messages.
 * @property status A boolean indicating the success or failure of the login attempt. `true` if the login was successful, `false` otherwise.
 * @property data An instance of [RegisterData] containing additional information related to the login, such as user details.
 */
data class LoginResponse(
    val message: String,
    val status: Boolean,
    val data: RegisterData
)