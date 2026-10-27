package com.sujanix.trueread.engine.data.model

import android.content.ContextWrapper
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import okio.Buffer
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.RandomAccessFile
import java.security.MessageDigest
import java.util.Collections

/**
 * Locks the chunked model download (2 MB HTTP Range requests into a .part file): a complete
 * download, resuming after a break, and every server answer that must make it fail instead of
 * leaving a wrong file behind. No app behaviour is changed by these tests.
 */
class ModelDownloaderTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private lateinit var server: MockWebServer
    private lateinit var storage: ModelStorage
    private val client = OkHttpClient()

    /** 5 MB + 123 bytes: three chunks (2 MB, 2 MB, the rest). */
    private val content = ByteArray(5 * 1024 * 1024 + 123) { (it * 31 % 251).toByte() }
    private val requestedRanges: MutableList<String> = Collections.synchronizedList(mutableListOf())

    /** How the fake model server answers; changed per test. */
    private var answer: (start: Int, end: Int) -> MockResponse = { start, end -> rangeResponse(start, end) }

    @Before
    fun setUp() {
        val filesDir = tmp.newFolder("files")
        // ModelStorage only needs filesDir from the Context.
        storage = ModelStorage(object : ContextWrapper(null) {
            override fun getFilesDir(): File = filesDir
        })
        server = MockWebServer().apply {
            dispatcher = object : Dispatcher() {
                override fun dispatch(request: RecordedRequest): MockResponse {
                    val range = request.getHeader("Range") ?: return MockResponse().setResponseCode(400)
                    requestedRanges += range
                    val (s, e) = Regex("""bytes=(\d+)-(\d+)""").matchEntire(range)!!.destructured
                    return answer(s.toInt(), e.toInt())
                }
            }
            start()
        }
    }

    @After
    fun tearDown() = server.shutdown()

    private fun rangeResponse(start: Int, end: Int, total: Int = content.size) = MockResponse()
        .setResponseCode(206)
        .setHeader("Content-Range", "bytes $start-$end/$total")
        .setBody(Buffer().write(content, start, end - start + 1))

    private val sha = MessageDigest.getInstance("SHA-256").digest(content).joinToString("") { "%02x".format(it) }

    private fun model(size: Long = content.size.toLong()) = ModelManifestItem(
        modelId = "spoof_clf", fileName = "spoof_clf.int8.onnx", version = 2, size = size, sha256 = sha,
        chunkSize = 2L * 1024 * 1024, objectKey = "models/spoof_clf.int8.onnx", downloadUrl = "",
    )

    private fun url() = server.url("/models/spoof_clf.int8.onnx").toString()

    private fun download(
        chunks: MutableSet<Int> = mutableSetOf(),
        resume: Boolean = false,
        item: ModelManifestItem = model(),
        url: String = url(),
        onChunk: (Int) -> Unit = {},
    ) = runBlocking {
        ModelDownloader(client, storage).downloadModel(item, url, chunks, resume) { index, _, _, _ -> onChunk(index) }
    }

    @Test
    fun completeDownloadIsByteForByteTheModelAndPassesTheHashCheck() {
        val chunks = mutableSetOf<Int>()
        val reported = mutableListOf<Int>()
        assertTrue(download(chunks, onChunk = { reported += it }))

        val part = storage.getPartFile(model())
        assertArrayEquals(content, part.readBytes())
        assertEquals(setOf(0, 1, 2), chunks)
        assertEquals(listOf(0, 1, 2), reported)
        assertEquals(
            listOf("bytes=0-2097151", "bytes=2097152-4194303", "bytes=4194304-${content.size - 1}"),
            requestedRanges
        )
        assertTrue(ModelVerifier.verify(part, content.size.toLong(), sha))
    }

    @Test
    fun resumeFetchesOnlyTheMissingChunks() {
        // A break after chunk 0: the sparse .part file has the full length and chunk 0 written.
        val part = storage.getPartFile(model())
        RandomAccessFile(part, "rw").use { it.setLength(content.size.toLong()); it.write(content, 0, 2 * 1024 * 1024) }

        val chunks = mutableSetOf(0)
        assertTrue(download(chunks, resume = true))
        assertEquals(listOf("bytes=2097152-4194303", "bytes=4194304-${content.size - 1}"), requestedRanges)
        assertArrayEquals(content, part.readBytes())
    }

    @Test
    fun resumeWithAWrongSizedPartFileStartsAgain() {
        val part = storage.getPartFile(model())
        part.writeBytes(ByteArray(10))
        val chunks = mutableSetOf(0, 1)
        assertTrue(download(chunks, resume = true))
        assertEquals(3, requestedRanges.size)
        assertArrayEquals(content, part.readBytes())
    }

    @Test
    fun aServerWithoutRangeSupportFails() {
        answer = { _, _ -> MockResponse().setResponseCode(200).setBody(Buffer().write(content)) }
        assertFalse(download())
    }

    @Test
    fun aServerErrorFails() {
        answer = { _, _ -> MockResponse().setResponseCode(503) }
        assertFalse(download())
    }

    @Test
    fun aWrongContentRangeFails() {
        answer = { start, end -> rangeResponse(start, end).setHeader("Content-Range", "bytes ${start + 1}-$end/${content.size}") }
        assertFalse(download())
    }

    @Test
    fun theFileChangingOnTheServerFails() {
        // The server now says the file is bigger than the manifest's size.
        answer = { start, end -> rangeResponse(start, end, total = content.size + 1) }
        assertFalse(download())
    }

    @Test
    fun aShortChunkFails() {
        answer = { start, end ->
            MockResponse().setResponseCode(206)
                .setHeader("Content-Range", "bytes $start-$end/${content.size}")
                .setBody(Buffer().write(content, start, (end - start + 1) / 2))
        }
        assertFalse(download())
    }

    @Test
    fun aMissingUrlOrSizeFailsWithoutAnyRequest() {
        assertFalse(download(url = ""))
        assertFalse(download(item = model(size = 0)))
        assertEquals(0, requestedRanges.size)
    }

    @Test
    fun aDownloadThatFailedVerificationIsNotAccepted() {
        // Same length, one byte different: the download "succeeds" but the hash check refuses it.
        answer = { start, end ->
            val bytes = content.copyOfRange(start, end + 1).also { if (start == 0) it[0] = (it[0] + 1).toByte() }
            MockResponse().setResponseCode(206)
                .setHeader("Content-Range", "bytes $start-$end/${content.size}")
                .setBody(Buffer().write(bytes))
        }
        assertTrue(download())
        assertFalse(ModelVerifier.verify(storage.getPartFile(model()), content.size.toLong(), sha))
    }
}
