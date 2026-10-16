package com.sujanix.truereadlink.ui.navigations

sealed class AuthRoute(val route: String) {
    data object Login : AuthRoute("login")
    data object SignUp : AuthRoute("signup")
    data object Profile : AuthRoute("profile")
    data object Notification : AuthRoute("notification")
    data object OcrDownload : AuthRoute("ocr_download")
}