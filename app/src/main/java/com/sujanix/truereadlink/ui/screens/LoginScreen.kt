package com.sujanix.truereadlink.ui.screens.login

import com.sujanix.truereadlink.ui.i18n.tr

import com.sujanix.truereadlink.utils.AppLog as Log
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavController
import com.google.android.gms.tasks.OnCompleteListener
import com.google.firebase.installations.FirebaseInstallationsException
import com.google.firebase.messaging.FirebaseMessaging
import com.sujanix.truereadlink.R
import com.sujanix.truereadlink.data.model.LoginData
import com.sujanix.truereadlink.data.remote.Resource
import com.sujanix.truereadlink.ui.navigations.AuthRoute
import com.sujanix.truereadlink.ui.viewmodel.LoginViewModel
import java.io.IOException
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.livedata.observeAsState
import android.app.Activity
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.ui.platform.LocalContext
import com.sujanix.truereadlink.utils.ChangeLanguageHelper
import com.sujanix.truereadlink.ui.theme.AccentRust
import com.sujanix.truereadlink.ui.theme.Background
import com.sujanix.truereadlink.ui.theme.Border
import com.sujanix.truereadlink.ui.theme.Surface
import com.sujanix.truereadlink.ui.theme.TextPrimary
import com.sujanix.truereadlink.ui.theme.TextSecondary

@Composable
fun LoginScreen(
    navController: NavController,
    viewModel: LoginViewModel = hiltViewModel()
) {

    var mrId by remember {
        mutableStateOf("")
    }

    var fieldError by remember {
        mutableStateOf<String?>(null)
    }

    val loginResponse by viewModel.loginResponse.observeAsState()

    val montserratRegular = FontFamily(
        Font(
            R.font.montserrat_regular,
            FontWeight.Normal
        )
    )

    val montserratSemiBold = FontFamily(
        Font(
            R.font.montserrat_semibold,
            FontWeight.SemiBold
        )
    )

    val montserratBold = FontFamily(
        Font(
            R.font.montserrat_bold,
            FontWeight.Bold
        )
    )

    /*
     * Observe login response.
     *
     * This replaces observerLogin() from LoginFragment.
     */
    LaunchedEffect(loginResponse) {

        when (val resource = loginResponse) {

            is Resource.Success -> {

                if (resource.value.status) {

                    viewModel.saveUserData(resource.value.data)

                    navController.navigate(AuthRoute.Profile.route) {
                        popUpTo(AuthRoute.Login.route) {
                            inclusive = true
                        }
                    }

                } else {

                    fieldError = resource.value.message
                }
            }

            is Resource.Failure -> {

                Toast.makeText(
                    navController.context,
                    resource.message.toString(),
                    Toast.LENGTH_SHORT
                ).show()
            }

            else -> Unit
        }
    }

    val context = LocalContext.current

    /** Same login steps as before: check the ID, get the FCM token, then call login. */
    fun onLogin() {
        if (mrId.trim().isEmpty()) {
            fieldError = context.tr("Please enter MR ID")
        } else {
            FirebaseMessaging
                .getInstance()
                .token
                .addOnCompleteListener(
                    OnCompleteListener { task ->

                        if (!task.isSuccessful) {

                            Log.w(
                                "MainActivity",
                                "Fetching FCM registration token failed",
                                task.exception
                            )

                            val message = when (task.exception) {
                                is IOException ->
                                    navController.context.tr("No internet connection")

                                is FirebaseInstallationsException ->
                                    navController.context.tr("No internet connection")

                                else ->
                                    navController.context.tr("Something went wrong")
                            }

                            Toast.makeText(
                                navController.context,
                                message,
                                Toast.LENGTH_SHORT
                            ).show()

                            return@OnCompleteListener
                        }

                        val token =
                            task.result.toString()

                        viewModel.loginUser(
                            LoginData(
                                mrId.trim(),
                                token
                            )
                        )
                    }
                )
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Background)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
    ) {

        // Language (same picker as the Dashboard menu)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 12.dp),
            horizontalArrangement = Arrangement.End
        ) {
            OutlinedButton(
                onClick = {
                    (context as? Activity)?.let { ChangeLanguageHelper(it).changeLanguage() }
                },
                shape = RoundedCornerShape(50),
                border = BorderStroke(1.dp, Border),
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = Surface,
                    contentColor = TextPrimary
                )
            ) {
                Text(
                    text = tr("English / हिंदी"),
                    fontFamily = montserratSemiBold,
                    fontSize = 13.sp
                )
            }
        }

        Spacer(modifier = Modifier.height(48.dp))

        Image(
            painter = painterResource(id = R.drawable.truereadlogo),
            contentDescription = tr("TrueRead Logo"),
            modifier = Modifier
                .align(Alignment.CenterHorizontally)
                .wrapContentSize(),
            contentScale = ContentScale.Fit
        )

        Spacer(modifier = Modifier.height(36.dp))

        Text(
            text = tr("Welcome back"),
            fontFamily = montserratBold,
            fontSize = 28.sp,
            fontWeight = FontWeight.Bold,
            color = TextPrimary
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = tr("Sign in with your Meter Reader ID to start today's readings."),
            fontFamily = montserratRegular,
            fontSize = 15.sp,
            color = TextSecondary
        )

        Spacer(modifier = Modifier.height(28.dp))

        OutlinedTextField(
            value = mrId,
            onValueChange = { value ->

                if (value.length <= 15) {
                    mrId = value.uppercase()
                    fieldError = null
                }
            },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            label = {
                Text(tr("Meter Reader ID"))
            },
            isError = fieldError != null,
            supportingText = {
                fieldError?.let {
                    Text(tr(it))
                }
            },
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Text
            ),
            textStyle = androidx.compose.ui.text.TextStyle(
                fontFamily = montserratSemiBold,
                fontSize = 18.sp,
                letterSpacing = 1.sp
            ),
            shape = RoundedCornerShape(14.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = TextPrimary,
                unfocusedBorderColor = Color(0xFFCFCBC1),
                focusedContainerColor = Surface,
                unfocusedContainerColor = Surface,
                focusedLabelColor = TextPrimary,
                cursorColor = AccentRust
            )
        )

        Spacer(modifier = Modifier.height(16.dp))

        Button(
            onClick = { onLogin() },
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp),
            shape = RoundedCornerShape(14.dp),
            enabled = loginResponse !is Resource.Loading,
            colors = ButtonDefaults.buttonColors(
                containerColor = AccentRust,
                contentColor = Color.White
            )
        ) {

            if (loginResponse is Resource.Loading) {

                CircularProgressIndicator(
                    modifier = Modifier.size(20.dp),
                    color = Color.White,
                    strokeWidth = 2.dp
                )

            } else {

                Text(
                    text = tr("Login"),
                    fontFamily = montserratBold,
                    fontSize = 17.sp
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 12.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {

            Text(
                text = tr("New meter reader?"),
                fontFamily = montserratRegular,
                fontSize = 14.sp,
                color = TextSecondary
            )

            androidx.compose.material3.TextButton(
                onClick = {
                    navController.navigate(AuthRoute.SignUp.route)
                }
            ) {

                Text(
                    text = tr("Register"),
                    fontFamily = montserratBold,
                    fontSize = 14.sp,
                    color = AccentRust
                )
            }
        }

        Spacer(modifier = Modifier.height(48.dp))

        Text(
            text = tr("Login needs internet · v%1\$s (NB-FG)", com.sujanix.truereadlink.BuildConfig.VERSION_NAME),
            fontFamily = montserratRegular,
            fontSize = 12.sp,
            color = TextSecondary,
            modifier = Modifier
                .align(Alignment.CenterHorizontally)
                .padding(bottom = 24.dp)
        )
    }
}
