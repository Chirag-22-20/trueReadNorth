package com.sujanix.trueread.engine.security

import com.sujanix.trueread.engine.utils.AppLog as Log
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * AES-GCM at rest for the model files.
 *
 * Two layouts. Legacy: `[12-byte IV][ciphertext]` under the Android Keystore key directly —
 * every cipher.update() is a Keystore round trip, so a 14 MB model took seconds to decrypt
 * and 11 models dominated cold start. Envelope (`TRE2`): `[magic][12-byte IV][ciphertext]`
 * under a random 256-bit data key that the Keystore key wraps once into [keyFile]; the model
 * bytes then decrypt in software (Conscrypt, hundreds of MB/s). Decrypt accepts either layout,
 * so files encrypted before this change keep working; encrypt writes the envelope whenever a
 * [keyFile] is given, so every new download is fast. The key file lives with the models and
 * shares their lifecycle.
 */
class ModelCrypto(
    private val keyManager: ModelKeyManager,
    private val keyFile: File? = null,
) {

    companion object {
        private const val TAG = "MODEL_CRYPTO"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val IV_SIZE = 12
        private const val TAG_SIZE = 128
        private const val BLOCK_SIZE = 1024 * 1024
        private const val DATA_KEY_BYTES = 32
        private const val KEY_FILE_NAME = "model_data_key.bin"
        private val MAGIC = "TRE2".toByteArray(Charsets.US_ASCII)

        /** Unwrapped data keys by key-file path, so the Keystore is asked once per process. */
        private val dataKeys = HashMap<String, SecretKey>()

        /** The data-key file for the models under [modelsRoot] (filesDir/trueread_models). */
        fun keyFile(modelsRoot: File): File = File(modelsRoot, KEY_FILE_NAME)
    }

    fun encryptFile(inputFile: File, outputFile: File) {
        val envelope = keyFile != null
        val key = if (envelope) dataKey() else keyManager.getOrCreateKey()
        val cipher = Cipher.getInstance(TRANSFORMATION).apply { init(Cipher.ENCRYPT_MODE, key) }
        val iv = cipher.iv
        require(iv.size == IV_SIZE) { "Unexpected IV size: ${iv.size}" }
        FileInputStream(inputFile).use { input ->
            FileOutputStream(outputFile).use { output ->
                if (envelope) output.write(MAGIC)
                output.write(iv)
                val buffer = ByteArray(BLOCK_SIZE)
                while (true) {
                    val read = input.read(buffer)
                    if (read == -1) break
                    cipher.update(buffer, 0, read)?.let { output.write(it) }
                }
                output.write(cipher.doFinal())
            }
        }
    }

    fun decryptFileToBytes(encryptedFile: File): ByteArray {
        FileInputStream(encryptedFile).use { input ->
            val head = ByteArray(MAGIC.size)
            readFully(input, head, 0, head.size)
            val envelope = head.contentEquals(MAGIC)
            val iv = ByteArray(IV_SIZE)
            if (envelope) {
                readFully(input, iv, 0, IV_SIZE)
            } else {
                System.arraycopy(head, 0, iv, 0, head.size)
                readFully(input, iv, head.size, IV_SIZE - head.size)
            }
            val key = if (envelope) dataKey() else keyManager.getOrCreateKey()
            val cipher = Cipher.getInstance(TRANSFORMATION).apply {
                init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_SIZE, iv))
            }
            val output = ByteArrayOutputStream(
                encryptedFile.length().coerceIn(0L, Int.MAX_VALUE.toLong()).toInt()
            )
            val buffer = ByteArray(BLOCK_SIZE)
            while (true) {
                val read = input.read(buffer)
                if (read == -1) break
                cipher.update(buffer, 0, read)?.let { output.write(it) }
            }
            output.write(cipher.doFinal())
            return output.toByteArray()
        }
    }

    private fun readFully(input: InputStream, buffer: ByteArray, offset: Int, length: Int) {
        var done = 0
        while (done < length) {
            val read = input.read(buffer, offset + done, length - done)
            require(read > 0) { "Invalid encrypted model: header truncated" }
            done += read
        }
    }

    private fun dataKey(): SecretKey {
        val file = requireNotNull(keyFile)
        synchronized(dataKeys) {
            dataKeys[file.absolutePath]?.let { return it }
            val raw = if (file.isFile && file.length() > 0L) unwrap(file) else createAndWrap(file)
            val key = SecretKeySpec(raw, "AES")
            raw.fill(0)
            dataKeys[file.absolutePath] = key
            return key
        }
    }

    private fun unwrap(file: File): ByteArray {
        val blob = file.readBytes()
        require(blob.size > IV_SIZE) { "Invalid model data key file" }
        val cipher = Cipher.getInstance(TRANSFORMATION).apply {
            init(Cipher.DECRYPT_MODE, keyManager.getOrCreateKey(), GCMParameterSpec(TAG_SIZE, blob, 0, IV_SIZE))
        }
        return cipher.doFinal(blob, IV_SIZE, blob.size - IV_SIZE)
    }

    private fun createAndWrap(file: File): ByteArray {
        val raw = ByteArray(DATA_KEY_BYTES).also { SecureRandom().nextBytes(it) }
        val cipher = Cipher.getInstance(TRANSFORMATION).apply {
            init(Cipher.ENCRYPT_MODE, keyManager.getOrCreateKey())
        }
        val wrapped = cipher.doFinal(raw)
        file.parentFile?.mkdirs()
        val tmp = File(file.parentFile, "${file.name}.tmp")
        tmp.writeBytes(cipher.iv + wrapped)
        check(tmp.renameTo(file) || file.isFile) { "Could not save the model data key" }
        Log.i(TAG, "Model data key created")
        return raw
    }
}
