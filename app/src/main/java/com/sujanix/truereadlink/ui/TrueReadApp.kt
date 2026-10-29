package com.sujanix.truereadlink.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.navigation.compose.rememberNavController
import com.sujanix.truereadlink.R
import com.sujanix.truereadlink.data.remote.response.RegisterData
import com.sujanix.truereadlink.ui.navigations.AuthNavigation
import com.sujanix.truereadlink.ui.screens.ProfileScreen
import com.sujanix.truereadlink.ui.theme.TrueReadLinkTheme
import com.sujanix.truereadlink.utils.UserPreferences
import kotlinx.coroutines.flow.map

/** The saved login: not read yet, or read (null = nobody logged in). */
private sealed interface SavedLogin {
    object Loading : SavedLogin
    data class Loaded(val user: RegisterData?) : SavedLogin
}

@Composable
fun TrueReadApp() {

    val navController = rememberNavController()
    val context = LocalContext.current

    val preferences = remember {
        UserPreferences(context)
    }

    // "Not read yet" is kept apart from "nobody logged in": the old code treated the first
    // (empty) value as loaded, so the screen was blank white and could flash the login screen.
    val savedLogin by remember(preferences) {
        preferences.accessUserData.map<RegisterData?, SavedLogin> { SavedLogin.Loaded(it) }
    }.collectAsState(initial = SavedLogin.Loading)

    TrueReadLinkTheme {

        when (val login = savedLogin) {
            SavedLogin.Loading -> {
                // Same picture as the start-up splash, so there is no white gap after it.
                Image(
                    painter = painterResource(R.drawable.splashimage),
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.FillBounds
                )
            }

            is SavedLogin.Loaded -> if (login.user != null) {
                ProfileScreen(
                    navController = navController
                )
            } else {
                AuthNavigation(
                    navController = navController
                )
            }
        }
    }
}
