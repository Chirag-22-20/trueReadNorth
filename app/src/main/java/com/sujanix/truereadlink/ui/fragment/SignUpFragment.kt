package com.sujanix.truereadlink.ui.fragment

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Color
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.text.InputFilter
import android.util.Log
import android.view.MotionEvent
import android.view.View
import android.widget.ArrayAdapter
import android.widget.Toast
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.navigation.fragment.findNavController
import com.amazonaws.auth.BasicAWSCredentials
import com.amazonaws.internal.StaticCredentialsProvider
import com.amazonaws.mobile.config.AWSConfiguration
import com.amazonaws.mobileconnectors.s3.transferutility.TransferListener
import com.amazonaws.mobileconnectors.s3.transferutility.TransferState
import com.amazonaws.mobileconnectors.s3.transferutility.TransferUtility
import com.amazonaws.regions.Region
import com.amazonaws.regions.Regions
import com.amazonaws.services.s3.AmazonS3Client
import com.google.android.gms.auth.api.phone.SmsRetriever
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.gson.Gson
import com.sujanix.truereadlink.ui.activity.MainActivity
import com.sujanix.truereadlink.R
import com.sujanix.truereadlink.ui.viewmodel.SignUpViewModel
import com.sujanix.truereadlink.ui.activity.StartActivity
import com.sujanix.truereadlink.broadcast.SmsBroadcastReceiver
import com.sujanix.truereadlink.data.local.entity.SectionData
import com.sujanix.truereadlink.data.remote.Resource
import com.sujanix.truereadlink.data.remote.response.RegisterData
import com.sujanix.truereadlink.data.repository.UserRepository
import com.sujanix.truereadlink.databinding.FragmentSignUpBinding
import com.sujanix.truereadlink.utils.*
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.text.SimpleDateFormat
import java.util.*
import java.util.regex.Pattern
import javax.inject.Inject

/**
 * A Fragment for handling user sign-up process including capturing an image,
 * sending and verifying OTP, and uploading image to S3.
 *
 * This fragment manages user input for sign-up, captures an image for the user,
 * sends an OTP for verification, and uploads the image to AWS S3.
 */
@AndroidEntryPoint
class SignUpFragment : Fragment(R.layout.fragment_sign_up), View.OnTouchListener {

    private val mAuth = FirebaseAuth.getInstance()
    @Inject
    lateinit var repository: UserRepository
    var otpSent = false
    private val countryCode = "+91"
//    var OTP = ""

    var smsBroadcastReceiver : SmsBroadcastReceiver? = null
    private lateinit var mrIds: String
    lateinit var name: String
    private lateinit var phone: String

    //private var   imageUrl = ""
    private var isImageCaptured = false
    private lateinit var photoFile: File
    private lateinit var otp: String

    private val viewModel: SignUpViewModel by viewModels()

    lateinit var myData: SectionData

    lateinit var binding: FragmentSignUpBinding

    /**
     * Called when the fragment's view has been created. Initializes view bindings,
     * sets up listeners, and configures UI elements.
     *
     * @param view The view returned by `Fragment.onCreateView()`.
     * @param savedInstanceState If non-null, this fragment is being re-constructed from a previous saved state.
     */
    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        binding = FragmentSignUpBinding.bind(view)
        setAuth()

        binding.linearLayout.setOnTouchListener(this)

        binding.apply {
            tvAlreadyRgstd.setOnClickListener { findNavController().popBackStack() }
            btnBack.setOnClickListener { findNavController().popBackStack() }
            etMrId.filters = arrayOf<InputFilter>(InputFilter.AllCaps())
//            sectionDropDown.filters = arrayOf<InputFilter>(InputFilter.AllCaps())
            sectionDropDown.apply {
                filters = arrayOf<InputFilter>(InputFilter.AllCaps())
                setOnFocusChangeListener { view, b ->
                }
            }

            mrcImage.setOnClickListener {
                handleCameraClick()  // Refactored to use permission checking before launching the camera
            }

            btnEdit.setOnClickListener {
                try {
                    photoFile.delete()
                } catch (e: Exception) {
                    e.printStackTrace()
                }
                handleCameraClick()  // Refactored to handle the camera click for editing
            }
        }

        // Other initialization code...

        viewModel.signUpResponse.observe(viewLifecycleOwner) {

            when (it) {
                is Resource.Success -> {
                    if (it.value.status) {
                        findNavController().navigate(R.id.action_signUpFragment_to_loginFragment)
                        view.snackbar(it.value.message)
                    } else {
                        view.snackbar(it.value.message)


                    }
                    binding.apply {
                        linearLayout.setEnable(true)
                        btnSendOtp.text = "Register"
                        progressBar3.visible(false)
                    }
                }

                is Resource.Loading -> {
                    binding.progressBar3.visible(true)
                }

                is Resource.Failure -> {
                    Toast.makeText(requireContext(), "${it.message}", Toast.LENGTH_SHORT).show()
                    binding.apply {
                        progressBar3.visible(false)
                        linearLayout.setEnable(true)
                        btnSendOtp.text = "Register"
                    }

                }
            }
        }

        val inputStream: InputStream = context?.assets?.open("section.json") ?: return
        val size: Int = inputStream.available()
        val buffer = ByteArray(size)
        inputStream.read(buffer)
        val jsonString = String(buffer)
        val gson = Gson()
        var list = gson.fromJson(jsonString, Array<SectionData>::class.java).asList()

        CoroutineScope(Dispatchers.IO).launch {


            list = repository.getSectionData() //gson.fromJson(jsonString, Array<SectionData>::class.java).asList()
            val sectionList = mutableListOf<String>()

            list.forEach {
                sectionList.add("${it.sectionName} ${it.sectionCode}")
            }

            val allList = mutableListOf<SectionData>()
            list.forEach {
                allList.add(
                    SectionData(
                        1,
                        it.discom,
                        it.zone,
                        it.circleName,
                        it.divisionName,
                        it.divisionCode,
                        it.subDivOrTown,
                        it.subDivCode,
                        it.sectionName,
                        it.sectionCode,
                        it.agencyName,
                        "${it.sectionName} ${it.sectionCode}"
                    )
                )
            }

            val meterStatusAdapter = ArrayAdapter(requireContext(), R.layout.list_item, sectionList)

            activity!!.runOnUiThread {
                binding.sectionDropDown.apply {
                    setAdapter(meterStatusAdapter)

                    setOnItemClickListener { parent, view, position, id ->
                        myData = allList.find {
                            it.agencyCode == parent.adapter.getItem(position).toString().trim()
                        }!!
                    }
                }
            }
        }
    }

    /**
     * Handles the click event for capturing an image, including permission checking.
     */
    private fun handleCameraClick() {
        if (ContextCompat.checkSelfPermission(requireContext(), android.Manifest.permission.CAMERA)
            == PackageManager.PERMISSION_GRANTED
        ) {
            // If permission is already granted, launch the camera
            dispatchTakePictureIntent()
        } else {
            // Request camera permission
            ActivityCompat.requestPermissions(
                requireActivity(),
                arrayOf(android.Manifest.permission.CAMERA),
                REQUEST_IMAGE_CAPTURE
            )
        }
    }

    /**
     * Creates and dispatches an intent to capture an image from the camera.
     */
    private fun dispatchTakePictureIntent() {
        val takePictureIntent = Intent(MediaStore.ACTION_IMAGE_CAPTURE)
        if (takePictureIntent.resolveActivity(requireActivity().packageManager) != null) {
            try {
                startActivityForResult(takePictureIntent, REQUEST_IMAGE_CAPTURE)
            } catch (e: ActivityNotFoundException) {
                // Display error state to the user (e.g., toast message)
                Toast.makeText(requireContext(), "Camera not available", Toast.LENGTH_SHORT).show()
            }
        }
    }

    /**
     * Handles the result of the image capture activity.
     *
     * @param requestCode The request code passed in [startActivityForResult].
     * @param resultCode The result code returned by the activity.
     * @param data The intent data returned by the activity.
     */
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        when (requestCode) {
            REQUEST_IMAGE_CAPTURE -> {
                if (resultCode == Activity.RESULT_OK && data != null) {
                    handleCameraImage(data)
                }
            }
            REQ_USER_CONSENT -> {
                if (resultCode == Activity.RESULT_OK && data != null) {
                    val message = data.getStringExtra(SmsRetriever.EXTRA_SMS_MESSAGE)
                    getOtpFromMessage(message)
                }
            }
        }
    }

    /**
     * Handles the image data from the camera and saves the image to a file.
     *
     * @param data The intent containing the captured image data.
     */
    private fun handleCameraImage(data: Intent) {
        val imageBitmap = data.extras?.get("data") as Bitmap

        // Update the UI to display the captured image
        binding.apply {
            cameraLayout.visible(false)
            flMrcImage.visible(true)
            ivMrcImage.setImageBitmap(imageBitmap)
        }

        // Save the image to a file
        val outputDirectory = (activity as StartActivity).getOutputDirectory()
        photoFile = File(
            outputDirectory,
            SimpleDateFormat(MainActivity.FILENAME_FORMAT, Locale.US).format(System.currentTimeMillis()) + ".jpg"
        )
        FileOutputStream(photoFile).use { fOut ->
            imageBitmap.compress(Bitmap.CompressFormat.PNG, 100, fOut)
        }
        isImageCaptured = true
    }



    /**
     * Extracts the OTP from the SMS message.
     *
     * @param message The SMS message containing the OTP.
     */
    private fun getOtpFromMessage(message : String?) {
        val otpPatter = Pattern.compile("(|^)\\d{6}")
        val matcher = otpPatter.matcher(message)
        if(matcher.find()){
            binding.etOtp.setText(matcher.group(0))
        }
    }

    /**
     * Starts the SMS user consent process for retrieving OTP.
     */
    private fun startSmartUserConsent() {
        val client = SmsRetriever.getClient(requireContext())
        client.startSmsUserConsent(null)
    }

    /**
     * Registers a broadcast receiver for receiving SMS messages.
     */
    private fun registerBroadcastReceiver(){
        smsBroadcastReceiver = SmsBroadcastReceiver()
        smsBroadcastReceiver!!.smsBroadcastReceiverListener = object  :
            SmsBroadcastReceiver.SmsBroadcastReceiverListener {
            override fun onSuccess(intent: Intent?) {
//                startActivityForResult(intent,REQ_USER_CONSENT)
            }
            override fun onFailure() { }
        }
        val intentFilter = IntentFilter(SmsRetriever.SMS_RETRIEVED_ACTION)
        activity?.registerReceiver(smsBroadcastReceiver,intentFilter)
    }

//    override fun onStart() {
//        super.onStart()
//        registerBroadcastReceiver()
//    }

//    override fun onStop() {
//        super.onStop()
//        activity?.unregisterReceiver(smsBroadcastReceiver)
//    }

    companion object{
        const val REQ_USER_CONSENT = 200
        const val REQUEST_IMAGE_CAPTURE = 1
    }

    /**
     * Sets up authentication and event listeners for the sign-up process.
     */
    private fun setAuth() {
        FirebaseApp.initializeApp(requireContext())

        binding.apply {
            btnSendOtp.setOnClickListener {
                mrIds = etMrId.text.toString().trim()
                name = etMrName.text.toString().trim()
                phone = etPhone.text.toString().trim()
//            otp = etOtp?.text.toString().trim()
//            if (otp.isEmpty()) otp = "0"

                when {
                    !isImageCaptured -> {
                        photoTxt.text = getString(R.string.image_req)
                        photoTxt.setTextColor(Color.RED)
                    }
                    mrIds.isEmpty() -> stMrId.error = getString(R.string.mr_name_required)
                    name.isEmpty() -> stMrName.error = getString(R.string.name_req)
                    phone.isEmpty() -> stPhone.error = getString(R.string.phone_no_req)
                    else -> {
                        linearLayout.setEnable(false)
                        btnSendOtp.text = ""
                        progressBar3.visible(true)
                        view?.hideKeyboard()
//                    otpVerify()



                        uploadImageToS3(photoFile)

                    }
                }
            }
        }

    }

    /**
     * Verifies the OTP entered by the user.
     */
    private fun otpVerify() {
        if (otpSent) {

            if (otp == "") {
                Toast.makeText(requireContext(), "Unable to verify Otp!", Toast.LENGTH_SHORT).show()
                binding.apply{
                    progressBar3.visible(false)

                    stMrId.isEnabled = true
                    stMrName.isEnabled = true
                    stPhone.isEnabled = true
                }

            } else {
                if(otp == binding.etOtp.text.toString()) {
                    Toast.makeText(requireContext(), "OTP Verified!", Toast.LENGTH_SHORT).show()
                    uploadImageToS3(photoFile)
                }
                else {
                    binding.apply{
                        btnSendOtp.text = "Verify OTP"
                        etPhone.isCursorVisible = true
                        stOtp.visible(true)
                        stPhone.visible(false)
                        progressBar3.visible(false)
                        //linearLayout.setEnable(true)
                        stOtp.isEnabled = true
                        btnSendOtp.isEnabled = true
                    }
                    Toast.makeText(requireContext(), "Invalid Otp", Toast.LENGTH_SHORT).show()

                }
//                val credential = PhoneAuthProvider.getCredential(id, otp)
//                mAuth.signInWithCredential(credential)
//                    .addOnCompleteListener { task ->
//                        if (task.isSuccessful) {
//                            Toast.makeText(requireContext(), "OTP Verified!", Toast.LENGTH_SHORT)
//                                .show()
//                            progressBar3.visible(false)
//
//                            val image =
//                            viewModel.signUp(
//                                RegisterData(
//                                    mrIds,
//                                    name,
//                                    phone,
//                                    section,
//                                    "image",
//                                    "Not yet generated"
//                                )
//                            )
//
//
//                        } else {
//                            Toast.makeText(
//                                requireContext(),
//                                "Invalid OTP!",
//                                Toast.LENGTH_SHORT
//                            ).show()
//                            linearLayout.setEnable(true)
//                            progressBar3.visible(false)
//                            btnSendOtp.text = "Verify OTP"
//                        }
//                    }


            }
        } else {
            val OTP = Math.random()
            otp = (OTP * 1000000).toInt().toString()
            val message = "OTP for verifying your mobile number is $otp and valid for 2 minutes. Do not share this OTP with anyone for security reasons."

            val request = Request.Builder()
                .url("http://roundsms.com/api/sendhttp.php?authkey=YjU0OTM5ZTZjM2R&mobiles=$phone&message=$message&sender=${Constants.OTP_API_SENDER}&type=${Constants.OTP_API_TYPE}&route=${Constants.OTP_API_ROUTE}")
                .build()

            val client = OkHttpClient()

            CoroutineScope(Dispatchers.IO).launch {
                val response = client.newCall(request).execute()
                Log.d("FATAL", "onResponse: ${response.body}")
                if(response.isSuccessful){
                    Handler(Looper.getMainLooper()).post {
                        otpSent = true
                        binding.apply{
                            btnSendOtp.text = "Verify OTP"
                            etPhone.isCursorVisible = true
                            stOtp.visible(true)
                            stPhone.visible(false)
                            progressBar3.visible(false)
                            //linearLayout.setEnable(true)
                            stOtp.isEnabled = true
                            btnSendOtp.isEnabled = true
                            tvAlreadyRgstd.isEnabled = true
                        }
                    }
                }
            }
        }
    }

    /**
     * Hides the keyboard when the view is touched.
     *
     * @param v The view that was touched.
     * @param event The motion event that triggered the touch.
     * @return `true` if the touch event was handled.
     */
    override fun onTouch(p0: View, p1: MotionEvent?): Boolean {
        p0.hideKeyboard()
        return true
    }

    /**
     * Uploads the captured image to AWS S3.
     *
     * @param file The image file to upload.
     */
    private fun uploadImageToS3(file: File) {

        val calendar = Calendar.getInstance()
        val sdf = SimpleDateFormat("MMMM-yyyy")
        val readingMonth = sdf.format(calendar.time)
        val region = Region.getRegion(Regions.US_EAST_1)
        val credentials =
            BasicAWSCredentials(
                Constants.ACCESS_KEY,
                Constants.SECRET_KEY
            )
        val provider = StaticCredentialsProvider(credentials)

        val transferUtility = TransferUtility.builder()
            .context(context)
            .s3Client(AmazonS3Client(provider, region))
            .awsConfiguration(AWSConfiguration(context))
            .build()

        val listener = object : TransferListener {
            override fun onProgressChanged(id: Int, curr: Long, tot: Long) {}
            override fun onStateChanged(id: Int, state: TransferState?) {
                when (state) {
                    TransferState.COMPLETED -> {
                        Log.i("Demo", "Upload succeeded.")
                        viewModel.signUp(
                            RegisterData(
                                mrId = mrIds,
                                mrName = name,
                                mrPhone = phone,
                                mrPhoto = "https://truereadlink-bucket.s3.us-east-1.amazonaws.com/meter-reader-images/${file.name}",
                                androidToken = "Not yet generated",
                                discom = myData.discom,
                                zone = myData.zone,
                                circle = myData.circleName,
                                division = myData.divisionName,
                                subdivision = myData.subDivOrTown,
                                section = myData.sectionName,
                                sectioncode = myData.sectionCode
                            )
                        )
                    }
                    TransferState.FAILED -> { /* handle err */
                        Toast.makeText(
                            requireContext(),
                            getString(R.string.request_failed_message),
                            Toast.LENGTH_SHORT
                        ).show()

                        binding.apply{
                            linearLayout.setEnable(true)
                            btnSendOtp.text = "Register"
                            progressBar3.visible(false)
                        }
                    }
                    else -> { /* handle cases... */

                    }
                }
            }

            override fun onError(id: Int, ex: Exception?) { /* handle err */
            }
        }

        transferUtility.upload("truereadlink-bucket/meter-reader-images", file.name, file)
            .setTransferListener(listener)

    }
}