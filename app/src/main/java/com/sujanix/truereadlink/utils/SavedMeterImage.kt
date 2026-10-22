package com.sujanix.truereadlink.utils

import android.content.Context
import android.net.Uri
import java.io.File

/** Resolves a persisted image reference only when the referenced image is still readable. */
object SavedMeterImage {
    fun resolve(context: Context, storedPath: String): Uri? {
        if (storedPath.isBlank()) return null
        val uri = Uri.parse(storedPath)
        return when (uri.scheme) {
            "content" -> runCatching {
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    if (stream.read() >= 0) uri else null
                }
            }.getOrNull()
            "file" -> uri.path?.let(::File)?.takeIf { it.isFile && it.length() > 0L }?.let(Uri::fromFile)
            null, "" -> File(storedPath).takeIf { it.isFile && it.length() > 0L }?.let(Uri::fromFile)
            else -> null
        }
    }

    fun hasReadableFile(context: Context, storedPath: String): Boolean =
        resolve(context, storedPath) != null
}
