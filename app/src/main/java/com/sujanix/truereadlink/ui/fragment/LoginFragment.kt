package com.sujanix.truereadlink.ui.fragment

import android.content.Intent
import android.os.Bundle
import android.text.InputFilter
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.findNavController
import com.google.android.gms.tasks.OnCompleteListener
import com.google.android.material.transition.MaterialSharedAxis
import com.google.firebase.installations.FirebaseInstallationsException
import com.google.firebase.messaging.FirebaseMessaging
import com.sujanix.truereadlink.R
import com.sujanix.truereadlink.data.model.LoginData
import com.sujanix.truereadlink.data.remote.Resource
import com.sujanix.truereadlink.data.repository.UserRepository
import com.sujanix.truereadlink.databinding.FragmentLoginBinding
import com.sujanix.truereadlink.ui.activity.MainActivity
import com.sujanix.truereadlink.ui.activity.StartActivity
import com.sujanix.truereadlink.ui.viewmodel.LoginViewModel
import com.sujanix.truereadlink.utils.UserPreferences
import com.sujanix.truereadlink.utils.hideKeyboard
import com.sujanix.truereadlink.utils.snackbar
import com.sujanix.truereadlink.utils.visible
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import javax.inject.Inject

/**
 * A [Fragment] responsible for handling user login within the application.
 * This fragment includes user input for login credentials, handles Firebase Cloud Messaging (FCM) token retrieval,
 * and communicates with the [LoginViewModel] to perform login operations.
 *
 * @property preferences The user preferences injected using Dagger-Hilt.
 * @property repository The user repository injected using Dagger-Hilt.
 * @property _binding The binding instance for the fragment's layout.
 * @property binding A non-nullable reference to the binding instance.
 * @property viewModel The [LoginViewModel] instance used for login operations.
 * @property token The FCM token used for user login.
 */
@AndroidEntryPoint
class LoginFragment : Fragment(R.layout.fragment_login) {

    @Inject
    lateinit var preferences: UserPreferences
    @Inject
    lateinit var repository: UserRepository
    private var _binding: FragmentLoginBinding? = null
    private val binding get() = _binding!!
    private val viewModel: LoginViewModel by viewModels()
    private var token = ""
    /**
     * Inflates the fragment's layout and performs initial setup.
     * Checks if user data is available in preferences and navigates to the profile fragment if a valid token exists.
     * Otherwise, clears preferences and initializes the binding.
     *
     * @param inflater The LayoutInflater object used to inflate the fragment's layout.
     * @param container The parent view that the fragment's UI should be attached to.
     * @param savedInstanceState A Bundle containing the saved state of the fragment.
     * @return The root view of the fragment's layout.
     */
    private val requiredModels = listOf(
        "display_detection.tflite",
        "model.tflite",
        "reading_detectionV2.tflite",
        "reading_ocrV3.tflite",
        "meter_dirty_model.tflite"
    )

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        _binding = FragmentLoginBinding.inflate(inflater, container, false)
        return binding.root

    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        // Check for models.zip when the fragment is created
        //checkForModels()

        // checks for if the login is already done
        checkUserLoginStatus()

        enterTransition = MaterialSharedAxis(MaterialSharedAxis.Z, /* forward= */ false)
        reenterTransition = MaterialSharedAxis(MaterialSharedAxis.Z, /* forward= */ false)
        exitTransition = MaterialSharedAxis(MaterialSharedAxis.X, /* forward= */ true)
        setupUI()
    }

    private fun setupUI() {
        binding.apply {
            etMrloginId.filters = arrayOf<InputFilter>(InputFilter.AllCaps())

            tvRegister.setOnClickListener {
                findNavController().navigate(R.id.action_loginFragment_to_signUpFragment)
            }
            btnLogin.setOnClickListener {
                val mrId = etMrloginId.text.toString().trim()
                when {
                    mrId.isEmpty() -> stMrloginId.error = getString(R.string.enter_mr_id)
                    else -> {

                        FirebaseMessaging.getInstance().token.addOnCompleteListener(
                            OnCompleteListener { task ->
                                if (!task.isSuccessful) {
                                    Log.w(MainActivity.TAG, "Fetching FCM registration token failed", task.exception)
                                    handleFirebaseTokenError(task.exception)
                                    return@OnCompleteListener
                                }
                                token = task.result.toString()
                                viewModel.loginUser(LoginData(mrId, token))
                                etMrloginId.clearFocus()
                                view?.hideKeyboard()
                            })
                    }
                }
                observerLogin()
            }
        }
    }
    private fun handleFirebaseTokenError(exception: Exception?) {
        when (exception) {
            is IOException -> view?.snackbar(getString(R.string.no_internet))
            is FirebaseInstallationsException -> view?.snackbar(getString(R.string.no_internet))
            else -> view?.snackbar(getString(R.string.something_went_wrong))
        }
    }

    private fun checkForModels() {

        val modelsDir = requireContext().filesDir
        val modelsPresent = requiredModels.all { modelName ->
            File(modelsDir, modelName).exists()
        }

        val modelFile = File(modelsDir, "models.zip")
        Log.d("LoginFragment", "Checking for models.zip at: ${modelFile.absolutePath}")

        if (modelsPresent) {
            // If all required models are present, do nothing
            Log.d("LoginFragment", "All required models are present. No action needed.")
        } else if (!modelFile.exists()) {
            // Navigate to OcrDownloadFragment if models.zip is missing
            Log.d("LoginFragment", "models.zip does not exist! Navigating to OcrDownloadFragment.")
            findNavController().navigate(LoginFragmentDirections.actionLoginFragmentToOcrDownloadFragment("download_from_server"))
        } else {
            // If models.zip exists, proceed with extraction
            Log.d("LoginFragment", "models.zip exists! Proceeding with extraction.")
            findNavController().navigate(LoginFragmentDirections.actionLoginFragmentToOcrDownloadFragment("extract_zip"))

        }
    }

    // Function to check the user login status
    private fun checkUserLoginStatus() {
        lifecycleScope.launch {
            val user = preferences.accessUserData.first()

            if (user != null) {
                if (user.androidToken != "Not yet generated" && user.androidToken != "No token available from login") {
                    // Navigate to ProfileFragment if the user is already logged in
                    findNavController().navigate(R.id.action_loginFragment_to_profileFragment)
                } else {
                    // Clear user data if the token is invalid
                    preferences.clear()
                }
            }
        }

        // Observe login response and set up login functionality
        observerLogin()
    }

    private fun observerLogin() {
        viewModel.loginResponse.observe(viewLifecycleOwner) { resource ->
            val txt = "Login"

            binding.apply {
                when (resource) {
                    is Resource.Success -> {
                        if (resource.value.status) {
                            viewModel.saveUserData(resource.value.data)
                            navigateToProfile()
                        } else {
                            stMrloginId.error = resource.value.message
                        }
                        btnLogin.text = txt
                        progressLogin.visible(false)
                    }
                    is Resource.Loading -> {
                        progressLogin.visible(true)
                        btnLogin.text = ""
                    }
                    is Resource.Failure -> {
                        Toast.makeText(requireContext(), "${resource.message}", Toast.LENGTH_SHORT).show()
                        btnLogin.text = txt
                        progressLogin.visible(false)
                    }
                }
            }
        }
    }

    private fun navigateToProfile() {
        val activity = activity as StartActivity
        if (activity.intent.hasExtra("METER_READER_ID")) activity.finish()
        else {
            if (findNavController().currentDestination?.id == R.id.loginFragment) {
                findNavController().navigate(R.id.action_loginFragment_to_profileFragment)
            } else {
                Toast.makeText(
                    requireContext(),
                    "${findNavController().currentDestination?.displayName}",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}