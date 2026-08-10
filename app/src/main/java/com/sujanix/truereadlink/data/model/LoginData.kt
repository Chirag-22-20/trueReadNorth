package com.sujanix.truereadlink.data.model

/**
 * Represents the data required for user login.
 *
 * This data class holds information related to the user's login, including the
 * unique identifier for the user and the token used for authentication on Android.
 *
 * @property mrId The unique identifier for the user or account.
 * @property androidToken The token used for FCM (Firebase Cloud Messaging) and authorization on Android.
 */
data class LoginData(
    val mrId: String,
    val androidToken: String
)
