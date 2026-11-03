package com.sujanix.truereadlink.ui.activity

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import com.sujanix.truereadlink.utils.AppLog as Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.io.IOException

/**
 * The TrueRead Engine APK: is it installed, which version, is a downloaded file valid, and the
 * download itself. Moved out of MainActivity unchanged; the install flow (permission screen,
 * installer, returning to the app) stays in MainActivity.
 */
internal class EnginePackage(private val context: Context) {

    private val packageManager: PackageManager get() = context.packageManager
    private val cacheDir: File get() = context.cacheDir

    /**
     * Engine version needed to bill: the app's minimum [REQUIRED_VERSION], or higher when Remote
     * Config `new_sb_fg_version` sets `engine_version_code` for the reader's subdivision.
     */
    var requiredVersion: Long = REQUIRED_VERSION.toLong()

    /** True only for a complete APK of the Engine package at the required version or newer. */
    @Suppress("DEPRECATION")
    fun isValidApk(file: File): Boolean {
        if (!file.isFile || file.length() == 0L) return false
        val info = packageManager.getPackageArchiveInfo(file.absolutePath, 0) ?: return false
        if (info.packageName != PACKAGE) return false
        val version = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) info.longVersionCode else info.versionCode.toLong()
        return version >= requiredVersion
    }

    /** versionCode of a downloaded file that is the Engine, or null when it is not the Engine. */
    @Suppress("DEPRECATION")
    private fun engineVersionOf(file: File): Long? {
        if (!file.isFile || file.length() == 0L) return null
        val info = packageManager.getPackageArchiveInfo(file.absolutePath, 0) ?: return null
        if (info.packageName != PACKAGE) return null
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) info.longVersionCode else info.versionCode.toLong()
    }

    fun isInstalled(): Boolean {

        return try {

            packageManager.getPackageInfo(
                PACKAGE,
                0
            )

            Log.d(
                "ENGINE",
                "Engine package found"
            )

            true

        } catch (e: PackageManager.NameNotFoundException) {

            Log.d(
                "ENGINE",
                "Engine package NOT found"
            )

            false
        }
    }

    fun installedVersion(): Long {

        return try {

            val packageInfo = packageManager.getPackageInfo(
                PACKAGE,
                0
            )

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {

                packageInfo.longVersionCode

            } else {

                @Suppress("DEPRECATION")
                packageInfo.versionCode.toLong()
            }

        } catch (e: Exception) {

            Log.e(
                "ENGINE",
                "Unable to get Engine version",
                e
            )

            0L
        }
    }

    suspend fun download(onProgress: (Int) -> Unit): File =
        withContext(Dispatchers.IO) {

            val request = Request.Builder()
                .url(APK_URL)
                .build()

            val apkFile = File(
                cacheDir,
                APK_NAME
            )
            // Download into a temp file; only a complete, verified APK is renamed into place.
            val partFile = File(cacheDir, "$APK_NAME.part").also { it.delete() }

            OkHttpClient().newCall(request).execute().use { response ->

            if (!response.isSuccessful) {
                throw IOException("Download failed: ${response.code}")
            }

            val body = response.body
                ?: throw IOException("Empty response")

            val contentLength = body.contentLength()

            var downloadedBytes = 0L

            body.byteStream().use { input ->

                FileOutputStream(partFile).use { output ->

                    val buffer = ByteArray(8 * 1024)

                    var bytesRead: Int

                    while (input.read(buffer).also {
                            bytesRead = it
                        } != -1) {

                        output.write(buffer, 0, bytesRead)

                        downloadedBytes += bytesRead

                        if (contentLength > 0) {

                            val progress =
                                (downloadedBytes * 100 / contentLength)
                                    .toInt()

                            onProgress(progress)
                        }
                    }
                }
            }

            if (contentLength > 0 && downloadedBytes != contentLength) {
                partFile.delete()
                throw IOException("Incomplete download: $downloadedBytes of $contentLength bytes")
            }
            }

            if (!isValidApk(partFile)) {
                // Say why: an Engine older than required (server not updated yet, or Remote
                // Config asking for too high a version) is not a network problem.
                val serverVersion = engineVersionOf(partFile)
                partFile.delete()
                if (serverVersion != null) throw EngineTooOldException(serverVersion, requiredVersion)
                throw IOException("Downloaded file is not a valid TrueRead Engine APK")
            }
            apkFile.delete()
            if (!partFile.renameTo(apkFile)) throw IOException("Unable to save Engine APK")
            apkFile
        }

    /** The server's Engine downloaded fine but is older than the version billing needs. */
    class EngineTooOldException(val serverVersion: Long, val requiredVersion: Long) :
        IOException("Engine on the server is version $serverVersion; version $requiredVersion or newer is required")

    companion object {
        const val PACKAGE =
            "com.sujanix.trueread.engine"

        /** The app's built-in minimum Engine version. */
        // The Engine was renumbered to versionCode 1 on 3 Nov 2026 (was 5).
        const val REQUIRED_VERSION = 1

        /** Remote Config may raise the required version, never lower it below [REQUIRED_VERSION]. */
        fun requiredVersion(remote: Int?): Long =
            maxOf(REQUIRED_VERSION.toLong(), (remote ?: 0).toLong())

        const val APK_URL =
            "https://true-read.com/trueread/engine/download"

        const val APK_NAME =
            "TrueReadEngine.apk"
    }
}
