package com.sujanix.trueread.engine.data.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** Locks the check that a downloaded model file is complete and unchanged (size + SHA-256). */
class ModelVerifierTest {

    @get:Rule
    val tmp = TemporaryFolder()

    // SHA-256 of the ASCII text "abc" (standard test vector).
    private val abcSha = "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad"

    private fun file(text: String) = tmp.newFile().apply { writeText(text) }

    @Test
    fun sha256MatchesTheStandardValue() {
        assertEquals(abcSha, ModelVerifier.calculateSha256(file("abc")))
        assertEquals(
            "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855",
            ModelVerifier.calculateSha256(file(""))
        )
    }

    @Test
    fun sha256OfAFileLargerThanTheReadBufferIsCorrect() {
        val big = tmp.newFile()
        big.writeBytes(ByteArray(200 * 1024) { (it % 251).toByte() })
        val expected = java.security.MessageDigest.getInstance("SHA-256").digest(big.readBytes())
            .joinToString("") { "%02x".format(it) }
        assertEquals(expected, ModelVerifier.calculateSha256(big))
    }

    @Test
    fun rightSizeAndHashPasses() {
        assertTrue(ModelVerifier.verify(file("abc"), 3L, abcSha))
        // Hash text from the manifest may be upper case or have spaces around it.
        assertTrue(ModelVerifier.verify(file("abc"), 3L, "  ${abcSha.uppercase()} "))
    }

    @Test
    fun wrongSizeOrHashFails() {
        assertFalse(ModelVerifier.verify(file("abc"), 4L, abcSha))
        assertFalse(ModelVerifier.verify(file("abd"), 3L, abcSha))
    }

    @Test
    fun missingFileOrUnusableExpectedValuesFail() {
        assertFalse(ModelVerifier.verify(java.io.File(tmp.root, "none.onnx"), 3L, abcSha))
        assertFalse(ModelVerifier.verify(tmp.newFolder(), 3L, abcSha))
        assertFalse(ModelVerifier.verify(file("abc"), 0L, abcSha))
        assertFalse(ModelVerifier.verify(file("abc"), -1L, abcSha))
        assertFalse(ModelVerifier.verify(file("abc"), 3L, ""))
        assertFalse(ModelVerifier.verify(file("abc"), 3L, "   "))
    }
}
