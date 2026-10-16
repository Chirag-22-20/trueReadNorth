package com.sujanix.truereadlink.ui.navigations

import androidx.compose.runtime.Composable
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import com.sujanix.truereadlink.ui.screen.SignUpScreen
import com.sujanix.truereadlink.ui.screens.ProfileScreen
import com.sujanix.truereadlink.ui.screens.login.LoginScreen

@Composable
fun AuthNavigation(
    navController: NavHostController
) {
    NavHost(
        navController = navController,
        startDestination = AuthRoute.Login.route
    ) {

        composable(AuthRoute.Login.route) {
            LoginScreen(
                navController = navController
            )
        }

        composable(AuthRoute.SignUp.route) {
            SignUpScreen(
                navController = navController
            )
        }

        composable(AuthRoute.Profile.route) {
            ProfileScreen(
                navController = navController
            )
        }

        composable(AuthRoute.Notification.route) {
            // NotificationScreen() will come here
        }

        composable(AuthRoute.OcrDownload.route) {
            // OcrDownloadScreen() will come here
        }
    }
}