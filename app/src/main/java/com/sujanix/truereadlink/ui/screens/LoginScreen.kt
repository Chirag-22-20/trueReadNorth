package com.sujanix.truereadlink.ui.screens.login

import com.sujanix.truereadlink.utils.AppLog as Log
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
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
import androidx.compose.ui.tooling.preview.Preview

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

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.White)
            .verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {

        Spacer(
            modifier = Modifier.height(88.dp)
        )

        Image(
            painter = painterResource(id = R.drawable.truereadlogo),
            contentDescription = "TrueRead Logo",
            modifier = Modifier.wrapContentSize(),
            contentScale = ContentScale.Fit
        )

        Spacer(
            modifier = Modifier.height(86.dp)
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp)
                .background(
                    color = Color(0xFFF3F3F3),
                    shape = RoundedCornerShape(15.dp)
                )
                .padding(16.dp)
        ) {

            Text(
                text = "Login",
                fontFamily = montserratBold,
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(start = 5.dp)
            )

            Spacer(
                modifier = Modifier.height(32.dp)
            )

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
                    Text("Meter Reader ID")
                },
                isError = fieldError != null,
                supportingText = {
                    fieldError?.let {
                        Text(it)
                    }
                },
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Text
                )
            )

            Spacer(
                modifier = Modifier.height(34.dp)
            )

            Box(
                modifier = Modifier.fillMaxWidth()
            ) {

                Button(
                    onClick = {

                        if (mrId.trim().isEmpty()) {

                            fieldError = "Please enter MR ID"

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
                                                    "No internet connection"

                                                is FirebaseInstallationsException ->
                                                    "No internet connection"

                                                else ->
                                                    "Something went wrong"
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
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp),
                    shape = RoundedCornerShape(10.dp),
                    enabled = loginResponse !is Resource.Loading
                ) {

                    if (loginResponse is Resource.Loading) {

                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            color = Color.White,
                            strokeWidth = 2.dp
                        )

                    } else {

                        Text(
                            text = "Login",
                            fontFamily = montserratSemiBold,
                            fontSize = 16.sp
                        )
                    }
                }
            }

            Row(
                modifier = Modifier
                    .align(Alignment.End)
                    .padding(top = 20.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {

                Text(
                    text = "New User",
                    fontFamily = montserratRegular,
                    fontSize = 14.sp
                )

                Spacer(
                    modifier = Modifier.size(4.dp)
                )

                androidx.compose.material3.TextButton(
                    onClick = {
                        navController.navigate(AuthRoute.SignUp.route)
                    }
                ) {

                    Text(
                        text = "Register",
                        fontFamily = montserratSemiBold,
                        fontSize = 14.sp,
                        color = Color(0xFFDA422D)
                    )
                }
            }
        }

        Spacer(
            modifier = Modifier.weight(1f)
        )

        Text(
            text = "7.2.13 (SB-FG)",
            fontFamily = FontFamily(
                Font(
                    R.font.montserrat_light,
                    FontWeight.Light
                )
            ),
            fontSize = 12.sp,
            modifier = Modifier.padding(bottom = 24.dp)
        )
    }
}