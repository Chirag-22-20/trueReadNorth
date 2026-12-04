package com.sujanix.truereadlink.ui.capture

import android.app.Application
import android.net.Uri
import android.os.Looper
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.sujanix.truereadlink.data.local.MeterDatabase
import com.sujanix.truereadlink.data.local.entity.Meter
import com.sujanix.truereadlink.data.repository.MeterRepository
import com.sujanix.truereadlink.session.ConsumerSession
import com.sujanix.truereadlink.ui.status.StatusRules
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.File

/** "Not available" answers: lock, change to available, kVAh follows kWh, analog meters. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class NotAvailableTest {

    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val db = Room.inMemoryDatabaseBuilder(context, MeterDatabase::class.java).allowMainThreadQueries().build()
        .also { it.openHelper.writableDatabase }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val repository = MeterRepository(db.meterDao())
    private val session = ConsumerSession(context)
    private val args = ReadingArgs("12523", "NDS-I (D)", "5.0", listOf("KWH", "KVA", "PF", "KVAH"), "Passed")

    @Before fun begin() { session.finish("x"); session.begin("12523") }
    @After fun close() = db.close()

    private fun settle(until: () -> Boolean) {
        repeat(100) {
            shadowOf(Looper.getMainLooper()).idle()
            if (until()) return
            Thread.sleep(20)
        }
        throw AssertionError("condition not reached")
    }

    private fun row(key: String): Meter? =
        db.openHelper.readableDatabase.query(
            "SELECT readingKwh, manual, imageKwhOrMd FROM temp_meter_table WHERE consumerNo='12523' AND isKwhOrMD=?", arrayOf(key)
        ).use { if (it.moveToFirst()) Meter(readingKwh = it.getString(0), manual = it.getString(1), imageKwhOrMd = it.getString(2)) else null }

    private fun open(p: ReadingParameter) = ReadingCaptureViewModel(repository, session, scope).also { vm ->
        vm.start(p, args)
        settle { vm.state.value.let { it.isLocked && it.reading.isNotBlank() || it.isCameraOpen || it.imageUri != null } }
    }

    private fun photo(vm: ReadingCaptureViewModel, result: String): Long {
        val file = File.createTempFile("meter", ".jpg", context.cacheDir)
        val id = vm.onImageReady(Uri.fromFile(file), file)
        vm.onEngineResult(id, result)
        return id
    }

    private fun captureKwh(value: String, type: String = "digital"): ReadingCaptureViewModel {
        val vm = open(ReadingParameters.KWH)
        photo(vm, "$value|$type|false|kwh|0.9800")
        assertTrue(vm.confirm(isEditMode = false, isOffline = false))
        settle { row("KWH")?.manual == value }
        return vm
    }

    private fun answer(p: ReadingParameter, index: Int): ReadingCaptureViewModel {
        val vm = open(p)
        assertTrue(vm.state.value.showAvailabilityPrompt)
        vm.chooseAvailability(index)
        vm.confirmAvailability()
        return vm
    }

    private fun answerNo(p: ReadingParameter): ReadingCaptureViewModel =
        answer(p, 1).also { if (p.key != "MD") settle { row(p.key) != null } }

    // ------------------------------------------------------------ 1. locked

    @Test
    fun pfAndKvahNotAvailable_reopenLocked_noCamera_valueKept() {
        captureKwh("1500")
        for ((p, value) in listOf(ReadingParameters.PF to "0.9", ReadingParameters.KVAH to "1500")) {
            val first = answerNo(p)
            assertFalse(first.state.value.isCameraOpen)
            val vm = open(p)
            assertEquals(ReadingLock.READER, vm.state.value.lock)
            assertEquals(value, vm.state.value.reading)
            assertFalse(vm.state.value.showAvailabilityPrompt)
            vm.openCamera()
            assertFalse(vm.state.value.isCameraOpen)
            photo(vm, "0.55|digital|false|pf|0.9800")
            assertFalse(vm.confirm(isEditMode = false, isOffline = false))
            assertEquals(value, row(p.key)!!.manual)
            assertEquals("", row(p.key)!!.imageKwhOrMd)
        }
    }

    @Test
    fun lockSurvivesARestart_andAMissingRowIsWrittenAgain() {
        answerNo(ReadingParameters.PF)
        runBlocking { repository.tempDelete("12523", "PF") }
        val vm = ReadingCaptureViewModel(repository, ConsumerSession(context), scope) // new process: answer from prefs
        vm.start(ReadingParameters.PF, args)
        assertTrue(vm.state.value.isLocked) // at once, before the row is read
        settle { row("PF")?.manual == "0.9" }
    }

    @Test
    fun aPhotoThatReplacedTheFilledValueIsPutRight() {
        answerNo(ReadingParameters.PF)
        runBlocking { repository.insertTempData(Meter(consumerNo = "12523", isKwhOrMD = "PF", manual = "0.5", readingKwh = "0.5", imageKwhOrMd = "/p.jpg")) }
        open(ReadingParameters.PF)
        assertEquals("0.9", row("PF")!!.manual)
        assertEquals("", row("PF")!!.imageKwhOrMd)
    }

    // ------------------------------------------------------------ 2. kVAh follows kWh

    @Test
    fun kvahNotAvailableFollowsAChangedKwh() {
        captureKwh("1500")
        answerNo(ReadingParameters.KVAH)
        captureKwh("1620")
        settle { row("KVAH")?.manual == "1620" }
        assertEquals("1620", open(ReadingParameters.KVAH).state.value.reading)
    }

    // ------------------------------------------------------------ 3. KVA

    @Test
    fun kvaNotAvailable_photoAndRetakeWork_answerCanBeChanged() {
        val vm = answerNo(ReadingParameters.MD)
        assertTrue(vm.state.value.kvaNotice)
        assertFalse(vm.state.value.isLocked)
        assertTrue(vm.state.value.isCameraOpen)
        photo(vm, "4.5|digital|false|md|0.9800")
        assertTrue(vm.confirm(isEditMode = false, isOffline = false))
        settle { row("MD")?.manual == "4.5" }
        assertTrue(session.isKvaCalculated)

        val again = open(ReadingParameters.MD)
        assertTrue(again.state.value.kvaNotice)
        again.openCamera()
        assertTrue(again.state.value.isCameraOpen) // Retake
        photo(again, "4.7|digital|false|md|0.9800")
        assertTrue(again.confirm(isEditMode = false, isOffline = false))
        settle { row("MD")?.manual == "4.7" }
        assertTrue(session.isKvaCalculated) // a retake does not change the answer

        val change = open(ReadingParameters.MD)
        change.askChange()
        change.confirmChange()
        settle { change.state.value.isCameraOpen }
        assertFalse(change.state.value.kvaNotice)
        photo(change, "5.1|digital|false|md|0.9800")
        assertTrue(change.confirm(isEditMode = false, isOffline = false))
        settle { row("MD")?.manual == "5.1" }
        assertEquals("KVA", session.choice(ConsumerSession.KEY_KVA))
    }

    @Test
    fun kvaNotAvailableLeftWithoutAPhoto_canStillBePhotographedOrChanged() {
        answerNo(ReadingParameters.MD)
        val vm = open(ReadingParameters.MD)
        assertTrue(vm.state.value.kvaNotice)
        assertTrue(vm.state.value.isCameraOpen)
        vm.askChange()
        assertTrue(vm.state.value.showChangePrompt)
    }

    // ------------------------------------------------------------ 4. change to available

    @Test
    fun change_no_changesNothing() {
        captureKwh("1500")
        for (p in listOf(ReadingParameters.PF, ReadingParameters.KVAH)) {
            answerNo(p)
            val before = row(p.key)
            val vm = open(p)
            vm.askChange()
            vm.cancelChange()
            vm.confirmChange() // not asked any more: ignored
            assertTrue(vm.state.value.isLocked)
            assertEquals(before, row(p.key))
            assertEquals(p.availability!!.notAvailableValue, session.choice(p.availability!!.prefKey))
        }
    }

    @Test
    fun change_yesWithPhoto_savesAvailableOnlyAtConfirm() {
        captureKwh("1500")
        for ((p, reply) in listOf(
            ReadingParameters.PF to "0.95|digital|false|pf|0.9800",
            ReadingParameters.KVAH to "1777|digital|false|kvah|0.9800",
        )) {
            answerNo(p)
            val vm = open(p)
            vm.askChange()
            vm.confirmChange()
            settle { vm.state.value.isCameraOpen }
            assertNull(row(p.key))
            photo(vm, reply)
            assertEquals("", session.choice(p.availability!!.prefKey)) // not before Confirm
            assertTrue(vm.confirm(isEditMode = false, isOffline = false))
            settle { row(p.key) != null }
            assertEquals(p.availability!!.availableValue, session.choice(p.availability!!.prefKey))
            assertTrue(row(p.key)!!.imageKwhOrMd.isNotBlank())
            assertFalse(vm.state.value.awaitingPhoto)
        }
        captureKwh("1600") // kVAh is available now: it does not follow kWh any more
        assertEquals("1777", row("KVAH")!!.manual)
    }

    @Test
    fun change_yesThenLeave_isNotCaptured_andTheQuestionIsAskedAgain() {
        captureKwh("1500")
        for (p in listOf(ReadingParameters.PF, ReadingParameters.KVAH, ReadingParameters.MD)) {
            val answered = answerNo(p)
            if (p.key == "MD") {
                photo(answered, "4.5|digital|false|md|0.9800")
                assertTrue(answered.confirm(isEditMode = false, isOffline = false))
                settle { row("MD") != null }
            }
            val vm = open(p)
            vm.askChange()
            vm.confirmChange()
            settle { vm.state.value.isCameraOpen }
            vm.closeCamera()
            assertTrue(vm.state.value.awaitingPhoto)
            assertNull(row(p.key))
            assertEquals("", session.choice(p.availability!!.prefKey))
            assertTrue(open(p).state.value.showAvailabilityPrompt)
        }
    }

    @Test
    fun anEngineReplyOnItsWayIsIgnoredAfterTheChange() {
        val vm = answerNo(ReadingParameters.MD)
        val file = File.createTempFile("meter", ".jpg", context.cacheDir)
        val id = vm.onImageReady(Uri.fromFile(file), file)
        vm.askChange()
        vm.confirmChange()
        settle { vm.state.value.isCameraOpen }
        vm.onEngineResult(id, "4.5|digital|false|md|0.9800")
        assertEquals("", vm.state.value.reading)
    }

    // ------------------------------------------------------------ 5. cards, next consumer

    @Test
    fun availableDoesNotBlockACard_andIsSavedOnlyWithThePhoto() {
        val vm = answer(ReadingParameters.PF, 0)
        assertEquals("", session.choice(ConsumerSession.KEY_PF))
        assertTrue(vm.state.value.isCameraOpen)
        photo(vm, "0.95|digital|false|pf|0.9800")
        assertTrue(vm.confirm(isEditMode = false, isOffline = false))
        assertEquals("PF", session.choice(ConsumerSession.KEY_PF))
        assertNull(StatusRules.notAvailableMessage(session.isPfCalculated, captured = true, message = "x"))
        assertEquals("x", StatusRules.notAvailableMessage(isNotAvailable = true, captured = true, message = "x"))
        // Its row is missing: the card opens so that it can be written again.
        assertNull(StatusRules.notAvailableMessage(isNotAvailable = true, captured = false, message = "x"))
    }

    @Test
    fun answersAndTheAnalogFlagDoNotLeak() {
        captureKwh("1500", type = "analog")
        assertTrue(session.analogFilled.isNotEmpty())
        session.begin("999")
        assertTrue(session.analogFilled.isEmpty())
        assertFalse(session.isPfCalculated || session.isKvaCalculated || session.isKvahCalculated)
        session.saveChoice(ConsumerSession.KEY_PF, "PFNOT")
        session.saveAnalogFilled(setOf("PF"))
        session.finish("999")
        assertTrue(session.analogFilled.isEmpty())
        assertFalse(session.isPfCalculated)
    }

    // ------------------------------------------------------------ 6. analog

    @Test
    fun analogIsLocked_cannotBeUndone_andADigitalKwhRemovesIt() {
        captureKwh("1500", type = "analog")
        settle { row("PF") != null && row("MD") != null && row("KVAH") != null }
        for ((p, value) in listOf(ReadingParameters.PF to "0.9", ReadingParameters.KVAH to "1500", ReadingParameters.MD to "5.0")) {
            val vm = open(p)
            assertEquals(p.key, ReadingLock.ANALOG, vm.state.value.lock)
            assertEquals(value, vm.state.value.reading)
            vm.askChange()
            vm.confirmChange()
            vm.openCamera()
            assertFalse(vm.state.value.showChangePrompt || vm.state.value.isCameraOpen)
            assertEquals(value, row(p.key)!!.manual)
        }
        captureKwh("1510", type = "unknown") // keeps them; kVAh follows
        settle { row("KVAH")?.manual == "1510" }
        assertEquals("0.9", row("PF")!!.manual)
        assertEquals(setOf("KVAH", "MD", "PF"), session.analogFilled)

        val vm = captureKwh("1520", type = "digital")
        assertTrue(vm.removedAnalogReadings)
        settle { row("PF") == null && row("MD") == null && row("KVAH") == null }
        assertTrue(session.analogFilled.isEmpty())
        assertFalse(session.isPfCalculated || session.isKvaCalculated || session.isKvahCalculated)
    }

    @Test
    fun digitalKwhKeepsTheReadersOwnAnswers() {
        captureKwh("1500")
        answerNo(ReadingParameters.PF)
        val vm = captureKwh("1510", type = "digital")
        assertFalse(vm.removedAnalogReadings)
        assertEquals("0.9", row("PF")!!.manual)
        assertTrue(session.isPfCalculated)
    }

    // ------------------------------------------------------------ 8. PF

    @Test
    fun pfCanBeTypedFreely_andIsCheckedAtConfirm() {
        val vm = answer(ReadingParameters.PF, 0)
        photo(vm, "98|digital|false|pf|0.9800")
        assertFalse(vm.confirm(isEditMode = false, isOffline = false))
        assertEquals(ReadingCaptureEvent.Message("PF cannot be more than 1. Retake the photo."), vm.events.value)
        assertNull(row("PF"))
        for (t in listOf("9", "", "0", "0,", "0.9", "0.98")) assertTrue(t, vm.setManualReading(t))
        for (t in listOf("1", "1.", "1.2", "1.25")) assertTrue(t, vm.setManualReading(t))
        assertFalse(vm.confirm(isEditMode = true, isOffline = false))
        assertEquals(ReadingCaptureEvent.Message("PF cannot be more than 1"), vm.events.value)
        assertEquals("1.25", vm.state.value.manualReading) // kept
        for ((typed, saved) in listOf("1" to "1", "1.00" to "1.00", "0.98" to "0.98", ".98" to "0.98", "1." to "1")) {
            vm.setManualReading(typed)
            assertTrue(typed, vm.confirm(isEditMode = true, isOffline = false))
            settle { row("PF")?.manual == saved }
        }
    }
}
