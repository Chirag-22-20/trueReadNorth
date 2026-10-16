package com.sujanix.truereadlink.ui.fragment

import android.animation.Animator
import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.util.Log
import android.view.View
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import com.sujanix.truereadlink.ui.viewmodel.MLExecutionViewModel
import com.sujanix.truereadlink.ui.activity.MainActivity
import com.sujanix.truereadlink.R
import com.sujanix.truereadlink.data.model.MeterData
import com.sujanix.truereadlink.databinding.FragmentBillingBinding
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.*
import java.io.BufferedWriter
import java.io.IOException
import java.io.OutputStream
import java.io.OutputStreamWriter

@AndroidEntryPoint
class BillingFragment : Fragment(R.layout.fragment_billing) {
    private lateinit var binding: FragmentBillingBinding
    private val viewModel: MLExecutionViewModel by viewModels()
    private lateinit var intent: Intent
    private var log: List<MeterData> = emptyList()

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        binding = FragmentBillingBinding.bind(view)
        intent = (activity as MainActivity).intent
        addBillingDataToDB(intent)

        CoroutineScope(Dispatchers.IO).launch {
            log = viewModel.getMeterData()
            Log.d("FATAL EXCEPTION: main", "onViewCreated: $log")
        }

        binding.successAnim.addAnimatorListener(object : Animator.AnimatorListener {

            override fun onAnimationStart(p0: Animator) {

            }

            override fun onAnimationEnd(p0: Animator) {
                (activity as MainActivity).apply {
                    setResult(Activity.RESULT_OK, null)
                    finish()
                }
            }


            override fun onAnimationCancel(p0: Animator) {

            }

            override fun onAnimationRepeat(p0: Animator) {

            }

        })
    }

    private fun addBillingDataToDB(intent: Intent) {
        val extras = intent.extras
        viewModel.updateBillingData(
            baConsumerId = extras?.getString("CONSUMER_ID")!!,
            baAccId = extras.getString("accountId")!!,
            baPresentReadingStatus = extras.getString("readingStatus")!!,
            baMrc = extras.getString("MRC")!!,
            baMru = extras.getString("MRU")!!,
            baSubDiv = extras.getString("subDiv")!!,
            baDiv = extras.getString("div")!!,
            baLat = extras.getString("lat")!!,
            baLong = extras.getString("lon")!!,
            baAgencyId = extras.getString("agencyId")!!,
            baBillId = extras.getString("billId")!!,
            baBillDate = extras.getString("billDate")!!,
            bdPrevReadingStatus = extras.getString("prevReadingStatus")!!,
        )
    }

    // create text file
    private fun createFile() {
        // when you create document, you need to add Intent.ACTION_CREATE_DOCUMENT
        val intent = Intent(Intent.ACTION_CREATE_DOCUMENT)

        // filter to only show openable items.
        intent.addCategory(Intent.CATEGORY_OPENABLE)

        // Create a file with the requested Mime type
        intent.type = "text/plain"
        intent.putExtra(Intent.EXTRA_TITLE, "TrueReadLink_Logs.txt")
        startActivityForResult(intent, 100)

    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == 100) {
            val extras = intent.extras
            var logText = "Parameter From Our Side \n\n" +
                    "BOARD_CODE : ${log.last().descom}\n" +
                    "PREV_READING : ${log.last().preReading}\n" +
                    "PREV_READING_VALUES: ${log.last().preReading}\n" +
                    "PREV_READING_DATE: ${log.last().prevReadingDate}\n" +
                    "CONSUMER_NO: ${log.last().consumerAcNo}\n" +
                    "METER_NO: ${log.last().meterNo}\n" +
                    "PHASE: ${log.last().meterPhase}\n" +
                    "CATEGORY: ${log.last().tariffCategory}\n" +
                    "METER_READER_ID: ${log.last().mrId}\n" +
                    "AREA_CODE: ${log.last().areaCode}\n" +
                    "SECTION_CODE: ${log.last().section}\n" +
                    "SUB_DIVISION_CODE: ${log.last().subDivisionCode}\n" +
                    "CONSUMER_NAME: ${log.last().consumerName}\n\n\n" +
                    "parameter From Ocr App Side to our Side \n\n\n" +
                    "abnormality:  ${log.last().abnormality}  \n" +
                    "latitude:  ${log.last().latitude}  \n" +
                    "longitude:  ${log.last().longitude}  \n" +
                    "CONSUMER_NO:  ${log.last().consumerAcNo}  \n" +
                    "METER_READING_STATUS:  ${log.last().presentMeterStatus}  \n" +
                    "BIG_IMAGE:  ${log.last().kwhImage}  \n" +
                    "MAX_DEMAND_READING_VALUE:  ${log.last().mdManualReading}  \n" +
                    "REQ_READING_VALUES:  []  \n" +
                    "KVAH_READING_VALUE:  ${log.last().kwhManualReading}  \n" +
                    "MAX_DEMAND_READING_VALUE:  ${log.last().mdManualReading}  \n" +
                    "REQ_READING_VALUES: null  \n" +
                    "KWH_READING_VALUE:  ${log.last().kwhManualReading}  \n" +
                    "METER_READING_STATUS:  ${log.last().presentMeterStatus}  \n\n\n" +
                    "BILLING PASS \n\n" +
                    "BaConsumerID:  ${extras?.getString("CONSUMER_ID")!!}  \n" +
                    "BA_AccountID:  ${extras.getString("accountId")!!}  \n" +
                    "BA_PresentReadingStatus:  ${extras.getString("readingStatus")!!}  \n" +
                    "BA_MRC:  ${extras.getString("MRC")!!}  \n" +
                    "BA_MRU:  ${extras.getString("MRU")!!}  \n" +
                    "BA_SubDiv:  ${extras.getString("subDiv")!!}  \n" +
                    "BA_Div:  ${extras.getString("div")!!}  \n" +
                    "BA_Latitude:  ${extras.getString("lat")!!}  \n" +
                    "BA_Longitude:  ${extras.getString("lon")!!}  \n" +
                    "BA_AgencyID:  ${extras.getString("agencyId")!!}  \n" +
                    "BA_Bill_ID:  ${extras.getString("billId")!!}  \n" +
                    "BA_Bill_DATE:  ${extras.getString("billDate")!!}  \n" +
                    "BA_PreviousReadingStatus:  ${extras.getString("prevReadingStatus")!!}  \n"


            when (resultCode) {

                Activity.RESULT_OK -> if (data != null
                    && data.data != null
                ) {
                    writeInFile(data.data!!, logText)

                }
                Activity.RESULT_CANCELED -> {}
            }
        }
    }

    private fun writeInFile(uri: Uri, text: String) {
//        Toast.makeText(requireContext(), "${uri}", Toast.LENGTH_SHORT).show()
        val outputStream: OutputStream
        try {
            outputStream = context?.contentResolver?.openOutputStream(uri)!!
            val bw = BufferedWriter(OutputStreamWriter(outputStream))
            bw.write(text)
            bw.flush()
            bw.close()
        } catch (e: IOException) {
            e.printStackTrace()
        }
    }
}