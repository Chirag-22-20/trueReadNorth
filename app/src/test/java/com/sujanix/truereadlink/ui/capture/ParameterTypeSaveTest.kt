package com.sujanix.truereadlink.ui.capture

import android.app.Application
import android.net.Uri
import android.os.Looper
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.sujanix.truereadlink.data.local.MeterDatabase
import com.sujanix.truereadlink.data.repository.MeterRepository
import com.sujanix.truereadlink.session.ConsumerSession
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.File

/** The parameter the Engine returns for a photo is saved on the temporary reading row. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class ParameterTypeSaveTest {

    private val context = ApplicationProvider.getApplicationContext<Application>()
    // Opened on the test thread so close() in @After never races a background open (Room deadlock).
    private val db = Room.inMemoryDatabaseBuilder(context, MeterDatabase::class.java).allowMainThreadQueries().build()
        .also { it.openHelper.writableDatabase }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @After fun close() = db.close()

    private fun savedType(key: String): String? {
        repeat(50) {
            db.openHelper.readableDatabase
                .query("SELECT readingType FROM temp_meter_table WHERE isKwhOrMD = ?", arrayOf(key))
                .use { if (it.moveToFirst()) return it.getString(0) }
            Thread.sleep(50)
        }
        return null
    }

    private fun capture(parameter: ReadingParameter, engineResult: String): ReadingCaptureViewModel {
        val vm = ReadingCaptureViewModel(MeterRepository(db.meterDao()), ConsumerSession(context), scope)
        vm.start(parameter, ReadingArgs("12523", "DS-II", "1", listOf("KWH", "KVA", "PF"), "Passed"))
        shadowOf(Looper.getMainLooper()).idle()
        val photo = File.createTempFile("meter", ".jpg", context.cacheDir)
        val id = vm.onImageReady(Uri.fromFile(photo), photo)
        vm.onEngineResult(id, engineResult)
        assertTrue(vm.confirm(isEditMode = false, isOffline = false))
        return vm
    }

    @Test
    fun kwhPhotoSavesWhatTheEngineSaw() {
        capture(ReadingParameters.KWH, "6350|digital|false|kwh|0.9800")
        assertEquals("kwh", savedType("KWH"))
    }

    @Test
    fun wrongScreenPhotographedIsSavedAsSeen() {
        capture(ReadingParameters.KWH, "3827|digital|false|kvah|0.9100")
        assertEquals("kvah", savedType("KWH"))
    }

    private fun savedRemark(key: String): String? {
        repeat(50) {
            db.openHelper.readableDatabase
                .query("SELECT remark FROM temp_meter_table WHERE isKwhOrMD = ?", arrayOf(key))
                .use { if (it.moveToFirst()) return it.getString(0) }
            Thread.sleep(50)
        }
        return null
    }

    @Test
    fun apiReadingFromEngine4IsSavedAsApiReading() {
        capture(ReadingParameters.KWH, "6350|digital|false|kwh|0.0000|api")
        assertEquals("API Reading", savedRemark("KWH"))
    }

    @Test
    fun localReadingFromEngine4IsSavedAsLocalReading() {
        capture(ReadingParameters.KWH, "6350|digital|false|kwh|0.9800|local")
        assertEquals("Local Reading", savedRemark("KWH"))
    }

    @Test
    fun olderEngineWithoutSourceStaysLocalReadingAsBefore() {
        capture(ReadingParameters.KWH, "6350|digital|false|kwh|0.9800")
        assertEquals("Local Reading", savedRemark("KWH"))
    }

    @Test
    fun mdPhotoSavesMd() {
        capture(ReadingParameters.MD, "7.04|digital|false|md|0.9500")
        assertEquals("md", savedType(ReadingParameters.MD.key))
    }
}
