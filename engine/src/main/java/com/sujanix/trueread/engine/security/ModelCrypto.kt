package com.sujanix.trueread.engine.security

import com.sujanix.trueread.engine.utils.AppLog as Log
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec

class ModelCrypto(
    private val keyManager: ModelKeyManager
) {

    companion object {
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val IV_SIZE = 12
        private const val TAG_SIZE = 128
        private const val DECRYPT_BLOCK_SIZE = 1024 * 1024
    }

    fun encryptFile(
        inputFile: File,
        outputFile: File
    ) {
        Log.e(
            "MODEL_CRYPTO",
            "========== NEW ModelCrypto.encryptFile() =========="
        )

        val key = keyManager.getOrCreateKey()

        Log.e(
            "MODEL_CRYPTO",
            "Key obtained: ${key.algorithm}"
        )

        val cipher = Cipher.getInstance(TRANSFORMATION)

        Log.e(
            "MODEL_CRYPTO",
            "About to call cipher.init()"
        )

        cipher.init(
            Cipher.ENCRYPT_MODE,
            key
        )

        Log.e(
            "MODEL_CRYPTO",
            "cipher.init() SUCCESS"
        )

        val iv = cipher.iv

        require(iv.size == IV_SIZE) {
            "Unexpected IV size: ${iv.size}"
        }

        FileInputStream(inputFile).use { input ->
            FileOutputStream(outputFile).use { output ->

                // Store IV at beginning of encrypted file
                output.write(iv)

                val buffer = ByteArray(8192)

                while (true) {
                    val read = input.read(buffer)

                    if (read == -1) {
                        break
                    }

                    val encrypted = cipher.update(
                        buffer,
                        0,
                        read
                    )

                    if (encrypted != null) {
                        output.write(encrypted)
                    }
                }

                val finalBytes = cipher.doFinal()

                if (finalBytes.isNotEmpty()) {
                    output.write(finalBytes)
                }
            }
        }

        Log.e(
            "MODEL_CRYPTO",
            "Encryption completed successfully"
        )
    }

    fun decryptFileToBytes(
        encryptedFile: File
    ): ByteArray {

        val key = keyManager.getOrCreateKey()

        FileInputStream(encryptedFile).use { input ->

            val iv = ByteArray(IV_SIZE)

            val ivRead = input.read(iv)

            require(ivRead == IV_SIZE) {
                "Invalid encrypted model: IV missing"
            }

            val cipher = Cipher.getInstance(TRANSFORMATION)

            cipher.init(
                Cipher.DECRYPT_MODE,
                key,
                GCMParameterSpec(TAG_SIZE, iv)
            )

            // Sized to the file, and read in big blocks: every update() is a call into the
            // Android Keystore, and with 8 KB blocks a 14 MB model took 4-18 s to decrypt.
            val output = ByteArrayOutputStream(
                encryptedFile.length().coerceIn(0L, Int.MAX_VALUE.toLong()).toInt()
            )

            val buffer = ByteArray(DECRYPT_BLOCK_SIZE)

            while (true) {
                val read = input.read(buffer)

                if (read == -1) {
                    break
                }

                val decrypted = cipher.update(
                    buffer,
                    0,
                    read
                )

                if (decrypted != null) {
                    output.write(decrypted)
                }
            }

            val finalBytes = cipher.doFinal()

            if (finalBytes.isNotEmpty()) {
                output.write(finalBytes)
            }

            return output.toByteArray()
        }
    }
}