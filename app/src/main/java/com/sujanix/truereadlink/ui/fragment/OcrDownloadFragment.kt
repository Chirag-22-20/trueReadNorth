package com.sujanix.truereadlink.ui.fragment

import android.os.Bundle
import android.util.Log
import android.view.View
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentManager
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.findNavController
import androidx.navigation.fragment.navArgs
import com.sujanix.truereadlink.R
import com.sujanix.truereadlink.databinding.FragmentOcrDownloaderBinding
import com.sujanix.truereadlink.utils.visible
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.Callback
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream

class OcrDownloadFragment : Fragment(R.layout.fragment_ocr_downloader) {

    lateinit var binding: FragmentOcrDownloaderBinding
    private val url = "https://zn52t7ndmcveo5q2gv6z6ojckm0hspao.lambda-url.us-east-1.on.aws/"
    private var isDownloading = false
    private val args : OcrDownloadFragmentArgs by navArgs()

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        binding = FragmentOcrDownloaderBinding.bind(view)

        requireActivity().onBackPressedDispatcher.addCallback(viewLifecycleOwner, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                requireActivity().finish()

            }
        })


        binding.apply {
            when(args.isState){

                "download_from_server" -> {
                        ocrMissingText.text = FILE_MISSING
                }
                "extract_zip" -> {
                        ocrMissingText.text = ZIP_TEXT
                        downloadButton.text = "Extract"
                }
            }
            downloadButton.setOnClickListener {

                when(args.isState){

                    "download_from_server" -> {
                        if (!isDownloading) {
                            isDownloading = true // Mark as downloading
                            downloadProgress.visibility = View.VISIBLE
                            progressPercentage.visibility = View.VISIBLE // Make percentage visible
                            downloadButton.isEnabled = false
                            ocrMissingText.text = OCR_TEXT

                            downloadFile()
                        }
                    }
                    "extract_zip" -> {
                        val file = File(requireContext().filesDir, "models.zip")
                        if (file.exists()) {
                            downloadProgress.visible(true)
                            ocrMissingText.text = EXTRACTION_TEXT
                            downloadButton.isEnabled = false
                            extractModelZip(file)

                        } else {
                            Toast.makeText(requireContext(), "models.zip not found!", Toast.LENGTH_SHORT).show()
                            // Optionally navigate back or take other actions
                        }
                    }
                }
            }
        }
    }

    private fun downloadFile() {
        val client = OkHttpClient()
        val request = Request.Builder().url(url).build()

        client.newCall(request).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                Log.e("OcrDownloadFragment", "Download failed", e)
                requireActivity().runOnUiThread {
                    showToast("Download failed: ${e.message}")
                    binding.downloadProgress.visibility = View.GONE
                    binding.progressPercentage.visibility = View.VISIBLE
                    findNavController().popBackStack()
                    isDownloading = false
                }
            }

            override fun onResponse(call: Call, response: Response) {
                response.use {
                    if (!it.isSuccessful) throw IOException("Unexpected code $it")

                    val tempFile = File(requireContext().filesDir, "models.zip.trdownload")
                    val outputStream = FileOutputStream(tempFile)

                    val totalBytes = response.body?.contentLength() ?: 0L // Ensure total bytes is of type Long
                    var bytesRead: Long = 0 // Track bytes read in Long type

                    it.body?.byteStream()?.use { inputStream ->
                        val buffer = ByteArray(4096)
                        var read: Int

                        while (inputStream.read(buffer).also { read = it } != -1) {
                            outputStream.write(buffer, 0, read)
                            bytesRead += read

                            // Updating the progress on the main thread
                            val progress = (bytesRead * 100 / totalBytes).toInt()
                            requireActivity().runOnUiThread {
                                updateProgress(progress)
                            }
                        }
                    }

                    outputStream.flush()

                    val finalFile = File(requireContext().filesDir, "models.zip")
                    if (tempFile.renameTo(finalFile)) {
                        Log.d("OcrDownloadFragment", "File downloaded and renamed to models.zip")
                        requireActivity().runOnUiThread {
                            extractModelZip(finalFile)
                            binding.ocrMissingText.text = EXTRACTION_TEXT
                        }
                    } else {
                        Log.e("OcrDownloadFragment", "Failed to rename file")
                        requireActivity().runOnUiThread {
                            showToast("Failed to save file.")
                            binding.downloadProgress.visibility = View.GONE
                            binding.progressPercentage.visibility = View.VISIBLE
                            isDownloading = false
                        }
                    }
                }
            }
        })
    }


    private fun extractModelZip(zipFile: File) {
        lifecycleScope.launch(Dispatchers.IO) {
            val zipInputStream = ZipInputStream(FileInputStream(zipFile))
            var zipEntry: ZipEntry? = zipInputStream.nextEntry

            // Use a larger buffer size
            val buffer = ByteArray(8192) // 8KB buffer
            var entryReadCount = 0
            var totalEntries = 0

            // First pass to count entries
            while (zipEntry != null) {
                if (!zipEntry.isDirectory) {
                    totalEntries++
                }
                zipEntry = zipInputStream.nextEntry
            }

            // Reset and extract files
            zipInputStream.close()
            val newZipInputStream = ZipInputStream(FileInputStream(zipFile))
            zipEntry = newZipInputStream.nextEntry

            while (zipEntry != null) {
                if (!zipEntry.isDirectory) {
                    val fileName = zipEntry.name.substringAfter("models/")
                    val outputFile = File(requireContext().filesDir, fileName)
                    outputFile.parentFile?.mkdirs()

                    FileOutputStream(outputFile).use { outputStream ->
                        var len: Int
                        while (newZipInputStream.read(buffer).also { len = it } > 0) {
                            outputStream.write(buffer, 0, len)
                        }
                    }
                }
                entryReadCount++
                val extractionProgress = (entryReadCount * 100 / totalEntries).toInt()
                withContext(Dispatchers.Main) {
                    updateProgress(extractionProgress)
                }
                zipEntry = newZipInputStream.nextEntry
            }
            newZipInputStream.close()

            // Delete the zip file after extraction
            if (zipFile.exists()) {
                zipFile.delete()
                Log.d("OcrDownloadFragment", "models.zip file deleted after extraction")
            }
            // Navigate immediately after extraction
            withContext(Dispatchers.Main) {
                showToast("Extraction done!")
               findNavController().popBackStack()
            }
        }
    }
    private fun updateProgress(progress: Int) {
        lifecycleScope.launch(Dispatchers.Main) {
            binding.downloadProgress.progress = progress
            binding.progressPercentage.text = "$progress%"
            binding.progressPercentage.visibility = View.VISIBLE // Ensure visibility during progress
        }
    }
    private fun showToast(message: String) {
        lifecycleScope.launch {
            Toast.makeText(requireContext(), message, Toast.LENGTH_SHORT).show()
        }
    }
    companion object {
        private const val EXTRACTION_TEXT = "Extracting the models!"
        private const val OCR_TEXT = "Downloading models, Please don't press back button!"
        private const val FILE_MISSING = "OCR files are missing, click the button to download!"
        private const val ZIP_TEXT = "OCR files downloaded successfully, click the button to extract!"
    }
}


