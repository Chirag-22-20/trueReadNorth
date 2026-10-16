package com.sujanix.truereadlink.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.navigation.compose.rememberNavController
import com.sujanix.truereadlink.ui.navigations.AuthNavigation
import com.sujanix.truereadlink.ui.screens.ProfileScreen
import com.sujanix.truereadlink.ui.theme.TrueReadLinkTheme
import com.sujanix.truereadlink.utils.UserPreferences

@Composable
fun TrueReadApp() {

    val navController = rememberNavController()
    val context = LocalContext.current

    val preferences = remember {
        UserPreferences(context)
    }

    val userData by preferences.accessUserData
        .collectAsState(initial = null)

    var isLoading by remember {
        mutableStateOf(true)
    }

    LaunchedEffect(userData) {
        isLoading = false
    }

    TrueReadLinkTheme {

        when {
            isLoading -> {
                // Keep screen blank while DataStore is loading
            }

            userData != null -> {
                ProfileScreen(
                    navController = navController
                )
            }

            else -> {
                AuthNavigation(
                    navController = navController
                )
            }
        }
    }
}