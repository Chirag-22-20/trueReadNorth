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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.File

/** Old rule on every reading screen: no reading found + dirty model says dirty -> "Meter Dirty". */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class MeterDirtyCaptureTest {

    private val context = ApplicationProvider.getApplicationContext<Application>()
    // Opened here, on the test thread: if the view model's background LiveData query opened it
    // instead, close() in @After could run while that open is in progress and Room deadlocks.
    private val db = Room.inMemoryDatabaseBuilder(context, MeterDatabase::class.java).allowMainThreadQueries().build()
        .also { it.openHelper.writableDatabase }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @After fun close() = db.close()

    private fun v4(result: String, verdict: String) =
        """{"result":"$result","meter_dirty":${verdict == "dirty"}}"""

    private fun confirmable(parameter: ReadingParameter, engineReply: String): ReadingCaptureViewModel {
        val vm = ReadingCaptureViewModel(MeterRepository(db.meterDao()), ConsumerSession(context), scope)
        vm.start(parameter, ReadingArgs("12523", "DS-II", "1", listOf("KWH", "KVA", "PF", "KVAH"), "Passed"))
        shadowOf(Looper.getMainLooper()).idle()
        val photo = File.createTempFile("meter", ".jpg", context.cacheDir)
        vm.onEngineResult(vm.onImageReady(Uri.fromFile(photo), photo), engineReply)
        return vm
    }

    private fun afterPhoto(parameter: ReadingParameter, engineReply: String): ReadingCaptureState {
        val vm = ReadingCaptureViewModel(MeterRepository(db.meterDao()), ConsumerSession(context), scope)
        vm.start(parameter, ReadingArgs("12523", "DS-II", "1", listOf("KWH", "KVA", "PF", "KVAH"), "Passed"))
        shadowOf(Looper.getMainLooper()).idle()
        val photo = File.createTempFile("meter", ".jpg", context.cacheDir)
        val id = vm.onImageReady(Uri.fromFile(photo), photo)
        vm.onEngineResult(id, engineReply)
        return vm.state.value
    }

    @Test
    fun noReadingAndDirty_setsMeterDirty_onAllFourScreens() {
        for (p in listOf(ReadingParameters.KWH, ReadingParameters.MD, ReadingParameters.PF, ReadingParameters.KVAH)) {
            val s = afterPhoto(p, v4("ERROR|API_NO_READING", "dirty"))
            assertTrue(s.isNotFound)
            assertEquals("Meter Dirty", s.exception)
            assertFalse(s.isNextEnabled) // a photo with no reading still cannot be confirmed
        }
    }

    @Test
    fun noReadingAndCleanOrUnknown_noException() {
        assertEquals("", afterPhoto(ReadingParameters.KWH, v4("NA|unknown|false|kwh|0.0000", "clean")).exception)
        assertEquals("", afterPhoto(ReadingParameters.KWH, v4("ERROR|LOCAL_TIMEOUT", "unknown")).exception)
    }

    @Test
    fun readingFound_dirtyDoesNotChangeAnything() {
        val s = afterPhoto(ReadingParameters.KWH, v4("6350|digital|false|kwh|0.9800|local", "dirty"))
        assertEquals("6350", s.reading)
        assertEquals("", s.exception)
        assertTrue(s.isNextEnabled)
        val spoof = afterPhoto(ReadingParameters.KWH, v4("6350|digital|true|kwh|0.9800|api", "dirty"))
        assertEquals("Image Spoofed", spoof.exception) // spoof rule unchanged
    }

    @Test
    fun olderEngineReply_behavesAsBefore() {
        assertEquals("", afterPhoto(ReadingParameters.KWH, "ERROR|API_NO_READING").exception)
        val s = afterPhoto(ReadingParameters.KWH, "6350|digital|false|kwh|0.9800|api")
        assertEquals("6350", s.reading)
        assertTrue(s.isApiReading)
    }

    @Test
    fun typingAReading_keepsMeterDirty_neverIncorrectReading() {
        val vm = ReadingCaptureViewModel(MeterRepository(db.meterDao()), ConsumerSession(context), scope)
        vm.start(ReadingParameters.KWH, ReadingArgs("12523", "DS-II", "1", listOf("KWH"), "Passed"))
        shadowOf(Looper.getMainLooper()).idle()
        val photo = File.createTempFile("meter", ".jpg", context.cacheDir)
        vm.onEngineResult(vm.onImageReady(Uri.fromFile(photo), photo), v4("ERROR|API_NO_READING", "dirty"))
        vm.setManualReading("6351")
        assertEquals("Meter Dirty", vm.state.value.exception)
        vm.setManualReading("")
        assertEquals("Meter Dirty", vm.state.value.exception)
    }

    @Test
    fun editMayBeLongerThanTheOcrValue_andTheSameValueIsNotAChange() {
        val vm = confirmable(ReadingParameters.KWH, "6350|digital|false|kwh|0.9100")
        assertTrue(vm.setManualReading("63501"))
        assertFalse(vm.setManualReading("12345678901"))
        assertEquals("63501", vm.state.value.manualReading)
        assertTrue(vm.confirm(isEditMode = true, isOffline = false))
        val md = confirmable(ReadingParameters.MD, "0.5|digital|false|md|0.9100")
        assertTrue(md.setManualReading("5."))
        assertEquals("Incorrect Reading", md.state.value.exception) // 5 is not 0.5
        assertTrue(md.setManualReading(".5")) // saved as 0.5, the OCR value
        assertEquals("", md.state.value.exception)
    }

    @Test
    fun editingAFoundReading_isStillIncorrectReading() {
        val vm = ReadingCaptureViewModel(MeterRepository(db.meterDao()), ConsumerSession(context), scope)
        vm.start(ReadingParameters.KWH, ReadingArgs("12523", "DS-II", "1", listOf("KWH"), "Passed"))
        shadowOf(Looper.getMainLooper()).idle()
        val photo = File.createTempFile("meter", ".jpg", context.cacheDir)
        vm.onEngineResult(vm.onImageReady(Uri.fromFile(photo), photo), v4("6350|digital|false|kwh|0.9800|api", "clean"))
        vm.setManualReading("6351")
        assertEquals("Incorrect Reading", vm.state.value.exception)
        vm.setManualReading("6350")
        assertEquals("", vm.state.value.exception)
    }

    /** exceptions and abnormalities of the saved temporary row. */
    private fun savedRow(key: String): Pair<String, String>? {
        repeat(50) {
            db.openHelper.readableDatabase
                .query("SELECT exceptions, abnormalities FROM temp_meter_table WHERE isKwhOrMD = ?", arrayOf(key))
                .use { if (it.moveToFirst()) return it.getString(0).orEmpty() to it.getString(1).orEmpty() }
            Thread.sleep(50)
        }
        return null
    }

    private fun confirmed(reply: String, typed: String? = null): ReadingCaptureViewModel {
        val vm = ReadingCaptureViewModel(MeterRepository(db.meterDao()), ConsumerSession(context), scope)
        vm.start(ReadingParameters.KWH, ReadingArgs("12523", "DS-II", "1", listOf("KWH"), "Passed"))
        shadowOf(Looper.getMainLooper()).idle()
        val photo = File.createTempFile("meter", ".jpg", context.cacheDir)
        vm.onEngineResult(vm.onImageReady(Uri.fromFile(photo), photo), reply)
        if (typed != null) vm.setManualReading(typed)
        assertTrue(vm.confirm(isEditMode = typed != null, isOffline = false))
        return vm
    }

    @Test
    fun notEditedReading_isSavedWithNoExceptionFound_abnormalitiesUnchanged() {
        confirmed(v4("6350|digital|false|kwh|0.9800|api", "clean"))
        assertEquals("No Exception Found" to "", savedRow("KWH"))
    }

    @Test
    fun notEditedReading_dirtyPhoto_stillNoExceptionFound() {
        // A photo with a reading never gets "Meter Dirty".
        confirmed(v4("6350|digital|false|kwh|0.9800|local", "dirty"))
        assertEquals("No Exception Found" to "", savedRow("KWH"))
    }

    @Test
    fun editedReading_isSavedWithIncorrectReading() {
        confirmed(v4("6350|digital|false|kwh|0.9800|api", "clean"), typed = "6351")
        assertEquals("Incorrect Reading" to "Incorrect Reading", savedRow("KWH"))
    }

    @Test
    fun spoofedReading_keepsImageSpoofed() {
        confirmed(v4("6350|digital|true|kwh|0.9800|api", "clean"))
        assertEquals("Image Spoofed" to "Image Spoofed", savedRow("KWH"))
    }

    @Test
    fun nextPhotoClearsMeterDirty() {
        val vm = ReadingCaptureViewModel(MeterRepository(db.meterDao()), ConsumerSession(context), scope)
        vm.start(ReadingParameters.KWH, ReadingArgs("12523", "DS-II", "1", listOf("KWH"), "Passed"))
        shadowOf(Looper.getMainLooper()).idle()
        val photo = File.createTempFile("meter", ".jpg", context.cacheDir)
        vm.onEngineResult(vm.onImageReady(Uri.fromFile(photo), photo), v4("ERROR|API_NO_READING", "dirty"))
        assertEquals("Meter Dirty", vm.state.value.exception)
        vm.onEngineResult(vm.onImageReady(Uri.fromFile(photo), photo), v4("6350|digital|false|kwh|0.9800|api", "clean"))
        assertEquals("", vm.state.value.exception)
        assertEquals("6350", vm.state.value.reading)
    }
}
