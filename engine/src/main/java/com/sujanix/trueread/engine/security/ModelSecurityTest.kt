package com.sujanix.trueread.engine.security

import android.content.Context
import com.sujanix.trueread.engine.utils.AppLog as Log
import java.io.File

class ModelSecurityTest(
    private val context: Context
) {

    companion object {
        private const val TAG = "MODEL_SECURITY_TEST"
    }

    fun test(modelFile: File): Boolean {
        return try {
            Log.d(TAG, "======================================")
            Log.d(TAG, "Starting model encryption test")
            Log.d(TAG, "Model: ${modelFile.absolutePath}")

            if (!modelFile.exists()) {
                Log.e(TAG, "Model file does not exist")
                return false
            }

            val encryptedFile = File(
                context.filesDir,
                "trueread_models/security_test.enc"
            )

            encryptedFile.parentFile?.mkdirs()

            val keyManager = ModelKeyManager()
            val crypto = ModelCrypto(keyManager)

            // 1. Create/retrieve Keystore key
            val key = keyManager.getOrCreateKey()

            Log.d(TAG, "Keystore key created/retrieved")
            Log.d(TAG, "Key algorithm: ${key.algorithm}")
            Log.d(TAG, "Key exists: ${keyManager.keyExists()}")

            // 2. Encrypt model
            crypto.encryptFile(
                inputFile = modelFile,
                outputFile = encryptedFile
            )

            Log.d(TAG, "Model encrypted")
            Log.d(TAG, "Encrypted file: ${encryptedFile.absolutePath}")
            Log.d(TAG, "Encrypted size: ${encryptedFile.length()}")

            // 3. Decrypt model into memory
            val decryptedBytes = crypto.decryptFileToBytes(
                encryptedFile
            )

            Log.d(TAG, "Model decrypted into memory")
            Log.d(TAG, "Decrypted size: ${decryptedBytes.size}")

            // 4. Compare original and decrypted bytes
            val originalBytes = modelFile.readBytes()

            val identical = originalBytes.contentEquals(
                decryptedBytes
            )

            Log.d(TAG, "Original size: ${originalBytes.size}")
            Log.d(TAG, "Decrypted size: ${decryptedBytes.size}")
            Log.d(TAG, "Content identical: $identical")

            if (identical) {
                Log.d(TAG, "SECURITY TEST PASSED")
            } else {
                Log.e(TAG, "SECURITY TEST FAILED")
            }

            Log.d(TAG, "======================================")

            identical

        } catch (e: Exception) {
            Log.e(
                TAG,
                "Security test failed",
                e
            )

            false
        }
    }
}