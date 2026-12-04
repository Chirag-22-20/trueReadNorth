package com.sujanix.trueread.engine

import okhttp3.MultipartBody
import okio.Buffer
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CameraUploadTest {
    @Test
    fun requestSendsOriginalBytesAsTheImageFilePart() {
        // Binary bytes, including an EXIF marker: this must never become a re-encoded bitmap.
        val original = byteArrayOf(0xff.toByte(), 0xd8.toByte(), 0xff.toByte(), 0xe1.toByte(),
            0, 8, 69, 120, 105, 102, 0, 0, 0xff.toByte(), 0xd9.toByte())
        val request = ApiMeterProcessor.buildRequest(original)
        assertEquals("POST", request.method)
        assertEquals("https://bihar-router.true-read.com/", request.url.toString())
        val multipart = request.body as MultipartBody
        assertEquals(1, multipart.size)
        val part = multipart.part(0)
        assertTrue(part.headers!!["Content-Disposition"]!!.contains("name=\"image\""))
        assertTrue(part.headers!!["Content-Disposition"]!!.contains("filename=\"meter.jpg\""))
        assertEquals("image/jpeg", part.body.contentType().toString())
        val buffer = Buffer()
        part.body.writeTo(buffer)
        assertArrayEquals(original, buffer.readByteArray())
    }
}
