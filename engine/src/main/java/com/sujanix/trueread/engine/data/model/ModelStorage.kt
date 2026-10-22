
package com.sujanix.trueread.engine.data.model

import android.content.Context
import java.io.File

class ModelStorage(context: Context) {

    private val rootDirectory =
        File(context.filesDir, "trueread_models")

    private val activeDirectory =
        File(rootDirectory, "active")

    private val downloadDirectory =
        File(rootDirectory, "downloads")

    private val stagingDirectory =
        File(rootDirectory, "staging")

    private val backupDirectory =
        File(rootDirectory, "backup")

    init {
        rootDirectory.mkdirs()
        activeDirectory.mkdirs()
        downloadDirectory.mkdirs()
        stagingDirectory.mkdirs()
        backupDirectory.mkdirs()
    }

    fun getRootDirectory(): File = rootDirectory

    fun getActiveDirectory(): File = activeDirectory

    fun getDownloadDirectory(): File = downloadDirectory

    fun getStagingDirectory(): File = stagingDirectory

    fun getBackupDirectory(): File = backupDirectory

    // Individual model download: model.onnx.part
    fun getPartFile(model: ModelManifestItem): File =
        File(downloadDirectory, "${model.fileName}.part")

    // Temporary verified plaintext model, before encryption
    fun getStagingModelFile(model: ModelManifestItem): File =
        File(stagingDirectory, model.fileName)

    // Production encrypted model: model.onnx.enc
    fun getEncryptedActiveModelFile(model: ModelManifestItem): File =
        File(activeDirectory, "${model.fileName}.enc")

    // Encrypted backup for rollback
    fun getBackupFile(model: ModelManifestItem): File =
        File(backupDirectory, "${model.fileName}.enc")

    // Use only for migration or compatibility with existing code.
    // Do not use this path for newly activated plaintext models.
    fun getActiveModelFile(model: ModelManifestItem): File =
        File(activeDirectory, model.fileName)

    fun clearStaging() {
        stagingDirectory.deleteRecursively()
        stagingDirectory.mkdirs()
    }

    fun clearDownloadTemp() {
        downloadDirectory.listFiles()?.forEach { file ->
            if (file.isFile && file.name.endsWith(".part")) {
                file.delete()
            }
        }
    }
}
