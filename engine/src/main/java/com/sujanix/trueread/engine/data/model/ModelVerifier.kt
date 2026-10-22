package com.sujanix.trueread.engine.data.model


import java.io.File
import java.io.FileInputStream
import java.security.MessageDigest
object ModelVerifier {

    fun verify(
        file: File,
        expectedSize: Long,
        expectedSha256: String
    ): Boolean {
        if (!file.isFile || expectedSize <= 0L) {
            return false
        }

        if (expectedSha256.isBlank()) {
            return false
        }

        if (file.length() != expectedSize) {
            return false
        }

        val actualSha256 = calculateSha256(file)

        return actualSha256.equals(
            expectedSha256.trim(),
            ignoreCase = true
        )
    }

    fun calculateSha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")

        FileInputStream(file).use { input ->
            val buffer = ByteArray(64 * 1024)

            while (true) {
                val count = input.read(buffer)
                if (count == -1) break

                digest.update(buffer, 0, count)
            }
        }

        return digest.digest().joinToString("") {
            "%02x".format(it)
        }
    }
}