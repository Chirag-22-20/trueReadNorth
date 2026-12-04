package com.sujanix.truereadlink.data.intake

import android.app.Application
import com.sujanix.truereadlink.session.PreviousStatusRules
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.IOException
import java.io.InterruptedIOException

/** Previous kWh status from the consumer-ocr-status API (in place of the DynamoDB GetItem). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class ConsumerOcrStatusReaderTest {

    private class FakeApi(private val answer: (String) -> ConsumerOcrStatusReader.Reply) : ConsumerOcrStatusReader() {
        val urls = mutableListOf<String>()
        override suspend fun get(url: String): ConsumerOcrStatusReader.Reply { urls += url; return answer(url) }
    }

    private fun ok(body: String) = FakeApi { ConsumerOcrStatusReader.Reply(200, body) }
    private fun status(api: ConsumerOcrStatusReader, consumer: String = "0016") = runBlocking { api.kwhStatus(consumer) }
    /** What the Status screen ends up with. */
    private fun screen(api: ConsumerOcrStatusReader, consumer: String = "0016") = PreviousStatusRules.resolve(status(api, consumer))

    @Test
    fun foundZeroIsFailedAndFoundOneIsPassed() {
        val zero = ok("""{"success": true, "found": true, "discom": "NBPDCL", "consumer_id": "0016", "reading_ocr_status": 0}""")
        assertEquals("Failed", status(zero))
        val one = ok("""{"success": true, "found": true, "discom": "NBPDCL", "consumer_id": "0016", "reading_ocr_status": 1}""")
        assertEquals("Passed", status(one))
        assertEquals("Passed", screen(one))
    }

    @Test
    fun statusAsTextOrDecimalIsReadToo() {
        assertEquals("Passed", status(ok("""{"success":true,"found":true,"reading_ocr_status":"1"}""")))
        assertEquals("Failed", status(ok("""{"success":true,"found":true,"reading_ocr_status":"0"}""")))
        assertEquals("Passed", status(ok("""{"success":true,"found":true,"reading_ocr_status":1.0}""")))
    }

    /** found false, null status: nothing to go on -> Passed (2 Dec 2026). */
    @Test
    fun notFoundWithNullStatusIsPassedOnScreen() {
        val api = ok("""{"success": true, "found": false, "discom": null, "consumer_id": null, "reading_ocr_status": null}""")
        assertNull(status(api))
        assertEquals("Passed", screen(api))
    }

    /** found false: the status in the answer is still checked (2 Dec 2026). */
    @Test
    fun foundFalseStillReadsTheStatus() {
        assertEquals("Failed", screen(ok("""{"success":true,"found":false,"reading_ocr_status":0}""")))
        assertEquals("Passed", screen(ok("""{"success":true,"found":false,"reading_ocr_status":1}""")))
        assertEquals("Failed", screen(ok("""{"success":true,"found":"false","reading_ocr_status":"0"}""")))
    }

    @Test
    fun answerWithValuesLeftOutIsStillRead() {
        // Exactly what the API returned for 0016 on 9 Nov (discom / consumer_id without a value).
        val api = ok("{\n  \"success\": true,\n  \"found\": true,\n  \"discom\": ,\n  \"consumer_id\": ,\n  \"reading_ocr_status\": 0}\n")
        assertEquals("Failed", status(api))
        val pass = ok("{\"success\": true, \"found\": true, \"discom\": , \"consumer_id\": , \"reading_ocr_status\": 1}")
        assertEquals("Passed", status(pass))
    }

    /** Null / unknown / empty answer -> Passed (2 Dec 2026). */
    @Test
    fun unknownOrMissingStatusIsPassedOnScreen() {
        assertNull(status(ok("""{"success":true,"found":true,"reading_ocr_status":2}""")))
        assertNull(status(ok("""{"success":true,"found":true}""")))
        assertNull(status(ok("""{"success":true,"found":true,"reading_ocr_status":null}""")))
        assertNull(status(ok("")))
        assertNull(status(ok("null")))
        assertNull(status(ok("<html>Bad gateway</html>")))
        assertEquals("Passed", screen(ok("""{"success":true,"found":true,"reading_ocr_status":2}""")))
        assertEquals("Passed", screen(ok("")))
        assertEquals("Passed", screen(ok("null")))
    }

    @Test
    fun serverErrorsArePassedOnScreen() {
        for (code in listOf(400, 403, 404, 500, 502, 503)) {
            val api = FakeApi { ConsumerOcrStatusReader.Reply(code, """{"message":"Internal Server Error"}""") }
            assertNull("HTTP $code", status(api))
            assertEquals("Passed", screen(api))
        }
    }

    /** No response, or a late one (timeout) -> Passed (2 Dec 2026). */
    @Test
    fun noInternetOrTimeoutIsPassedOnScreen() {
        assertNull(status(FakeApi { throw IOException("Unable to resolve host") }))
        assertNull(status(FakeApi { throw InterruptedIOException("timeout") }))
        assertEquals("Passed", screen(FakeApi { throw IOException("offline") }))
        assertEquals("Passed", screen(FakeApi { throw InterruptedIOException("timeout") }))
    }

    @Test
    fun consumerNumberIsSentAsTypedWithItsLeadingZero() {
        val api = ok("""{"success":true,"found":false}""")
        status(api, " 0016 ")
        assertEquals(
            "https://consumer-prev-status.true-read.com/consumer-ocr-status?discom=NBPDCL&consumer_id=0016",
            api.urls.single()
        )
    }

    @Test
    fun emptyConsumerNumberMakesNoCall() {
        val api = ok("""{"success":true,"found":true,"reading_ocr_status":1}""")
        assertNull(status(api, "  "))
        assertEquals(0, api.urls.size)
    }

    @Test
    fun statusValuesMapLikeTheTableDid() {
        assertEquals("Passed", ConsumerOcrStatusReader.statusOf("1"))
        assertEquals("Failed", ConsumerOcrStatusReader.statusOf("0"))
        assertEquals("Failed", ConsumerOcrStatusReader.statusOf(" 0 "))
        assertNull(ConsumerOcrStatusReader.statusOf("x"))
        assertNull(ConsumerOcrStatusReader.statusOf(""))
        assertNull(ConsumerOcrStatusReader.statusOf(null))
    }
}
