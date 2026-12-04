
package com.sujanix.trueread.engine.data.model

import com.sujanix.trueread.engine.utils.AppLog as Log
import com.sujanix.trueread.engine.security.ModelCrypto
import com.sujanix.trueread.engine.security.ModelKeyManager
import java.io.File
import java.io.FileInputStream
import java.security.MessageDigest

class ModelInstaller(
    private val storage: ModelStorage
) {
    companion object {
        private const val TAG = "MODEL_INSTALLER"
    }

    private val crypto = ModelCrypto(ModelKeyManager(), ModelCrypto.keyFile(storage.getRootDirectory()))

    /** Reuse a model only when its verified plaintext digest matches the target manifest. */
    fun activateFromExisting(source: ModelManifestItem, target: ModelManifestItem): Boolean {
        if (!source.sha256.equals(target.sha256, ignoreCase = true) || source.size != target.size) {
            return false
        }
        val sourceFile = storage.getEncryptedActiveModelFile(source)
        val targetFile = storage.getEncryptedActiveModelFile(target)
        val backupFile = storage.getBackupFile(target)
        val temporaryFile = File(targetFile.parentFile, "${targetFile.name}.tmp")
        var oldModelMoved = false
        var plaintext: ByteArray? = null
        return try {
            check(sourceFile.isFile && sourceFile.length() > 0L) { "Source encrypted model missing" }
            plaintext = crypto.decryptFileToBytes(sourceFile)
            check(plaintext.size.toLong() == target.size) { "Source model size does not match target" }
            check(sha256(plaintext).equals(target.sha256, ignoreCase = true)) {
                "Source model hash does not match target"
            }

            temporaryFile.delete()
            sourceFile.copyTo(temporaryFile, overwrite = true)
            val copiedPlaintext = crypto.decryptFileToBytes(temporaryFile)
            try {
                check(sha256(copiedPlaintext).equals(target.sha256, ignoreCase = true)) {
                    "Copied encrypted model verification failed"
                }
            } finally {
                copiedPlaintext.fill(0)
            }

            if (targetFile.exists()) {
                if (backupFile.exists() && !backupFile.delete()) {
                    throw IllegalStateException("Unable to remove previous backup")
                }
                if (!targetFile.renameTo(backupFile)) {
                    throw IllegalStateException("Unable to back up existing target model")
                }
                oldModelMoved = true
            }
            if (!temporaryFile.renameTo(targetFile)) {
                throw IllegalStateException("Unable to activate copied encrypted model")
            }
            true
        } catch (error: Exception) {
            Log.e(TAG, "Could not reuse identical model ${target.fileName}", error)
            temporaryFile.delete()
            if (oldModelMoved && backupFile.exists() && !targetFile.exists()) {
                if (!backupFile.renameTo(targetFile)) {
                    Log.e(TAG, "Could not restore previous target model ${target.fileName}")
                }
            }
            false
        } finally {
            plaintext?.fill(0)
        }
    }

    fun activate(model: ModelManifestItem): Boolean {
        val sourceFile = storage.getPartFile(model)

        if (!sourceFile.isFile || sourceFile.length() <= 0L) {
            Log.e(TAG, "Plaintext model missing: ${model.fileName}")
            return false
        }

        val activeFile = storage.getEncryptedActiveModelFile(model)
        val backupFile = storage.getBackupFile(model)
        val temporaryFile = File(
            activeFile.parentFile,
            "${activeFile.name}.tmp"
        )

        var oldModelMoved = false

        return try {
            activeFile.parentFile?.mkdirs()
            backupFile.parentFile?.mkdirs()
            temporaryFile.delete()

            // Encrypt the downloaded model into a temporary encrypted file.
            crypto.encryptFile(sourceFile, temporaryFile)

            Log.e(TAG, "SOURCE PATH: ${sourceFile.absolutePath}")
            Log.e(TAG, "SOURCE EXISTS: ${sourceFile.exists()}")
            Log.e(TAG, "TEMP PATH: ${temporaryFile.absolutePath}")
            Log.e(TAG, "TEMP EXISTS: ${temporaryFile.exists()}")
            Log.e(TAG, "TEMP SIZE: ${temporaryFile.length()}")
            Log.e(TAG, "ACTIVE PATH: ${activeFile.absolutePath}")

            if (!temporaryFile.isFile || temporaryFile.length() <= 0L) {
                throw IllegalStateException("Encrypted temporary model is empty")
            }

            // Verify the encrypted file by decrypting it and comparing hashes.
            val decrypted = crypto.decryptFileToBytes(temporaryFile)
            val decryptedHash = sha256(decrypted)
            val sourceHash = sha256(sourceFile)

            if (!sourceHash.equals(decryptedHash, ignoreCase = true)) {
                throw IllegalStateException("Encrypted model verification failed")
            }

            // Preserve the currently active encrypted model.
            if (activeFile.exists()) {
                if (backupFile.exists() && !backupFile.delete()) {
                    throw IllegalStateException("Unable to remove old backup")
                }

                if (!activeFile.renameTo(backupFile)) {
                    throw IllegalStateException("Unable to back up active model")
                }
                oldModelMoved = true
            }

            if (!temporaryFile.renameTo(activeFile)) {
                throw IllegalStateException("Unable to activate encrypted model")
            }

            Log.e(TAG, "ACTIVE EXISTS AFTER RENAME: ${activeFile.exists()}")
            Log.e(TAG, "ACTIVE SIZE AFTER RENAME: ${activeFile.length()}")
            Log.e(TAG, "ACTIVE PATH AFTER RENAME: ${activeFile.absolutePath}")

            // Confirm the active file exists before deleting the plaintext source.
            if (!activeFile.isFile || activeFile.length() <= 0L) {
                throw IllegalStateException("Active encrypted model is invalid")
            }

            if (!sourceFile.delete()) {
                Log.w(TAG, "Could not delete plaintext download: ${sourceFile.name}")
            }

            Log.d(TAG, "Encrypted model activated: ${model.fileName}")
            true
        } catch (e: Exception) {
            Log.e(TAG, "Activation failed: ${model.fileName}", e)

            temporaryFile.delete()

            if (oldModelMoved && backupFile.exists()) {
                if (!activeFile.exists()) {
                    if (!backupFile.renameTo(activeFile)) {
                        Log.e(TAG, "CRITICAL: Could not restore previous model")
                    }
                } else {
                    Log.e(TAG, "New active file exists; backup retained")
                }
            }

            false
        }
    }

    fun rollback(model: ModelManifestItem): Boolean {
        val activeFile = storage.getEncryptedActiveModelFile(model)
        val backupFile = storage.getBackupFile(model)

        if (!backupFile.isFile) {
            Log.e(TAG, "No backup available for ${model.fileName}")
            return false
        }

        return try {
            val failedActiveFile = File(
                activeFile.parentFile,
                "${activeFile.name}.failed"
            )

            failedActiveFile.delete()

            if (activeFile.exists() && !activeFile.renameTo(failedActiveFile)) {
                return false
            }

            if (!backupFile.renameTo(activeFile)) {
                if (failedActiveFile.exists()) {
                    failedActiveFile.renameTo(activeFile)
                }
                return false
            }

            failedActiveFile.delete()
            true
        } catch (e: Exception) {
            Log.e(TAG, "Rollback failed for ${model.fileName}", e)
            false
        }
    }

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")

        FileInputStream(file).use { input ->
            val buffer = ByteArray(64 * 1024)

            while (true) {
                val count = input.read(buffer)
                if (count == -1) break
                if (count > 0) digest.update(buffer, 0, count)
            }
        }

        return digest.digest().joinToString("") {
            "%02x".format(it)
        }
    }

    private fun sha256(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256")
        return digest.digest(bytes).joinToString("") {
            "%02x".format(it)
        }
    }
}
