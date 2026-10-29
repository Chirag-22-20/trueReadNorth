
package com.sujanix.trueread.engine.data.model

import com.sujanix.trueread.engine.utils.AppLog as Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.RandomAccessFile

class ModelDownloader(
    private val client: OkHttpClient,
    private val storage: ModelStorage
) {

    companion object {
        private const val TAG = "MODEL_DOWNLOADER"
        private const val CHUNK_SIZE = 2L * 1024L * 1024L
    }

    suspend fun downloadModel(
        model: ModelManifestItem,
        downloadUrl: String,
        completedChunks: MutableSet<Int>,
        resume: Boolean = false,
        onChunkCompleted: suspend (
            Int, Set<Int>, Long, Int
        ) -> Unit
    ): Boolean = withContext(Dispatchers.IO) {

        val partFile = storage.getPartFile(model)

        if (downloadUrl.isBlank()) {
            Log.e(TAG, "Missing URL for ${model.fileName}")
            return@withContext false
        }

        partFile.parentFile?.mkdirs()

        val totalSize = model.size
        // Resume only when the caller vouches for the chunk list and the sparse file has the
        // right length; the final SHA-256 check still covers every byte.
        val resuming = resume && partFile.isFile && partFile.length() == totalSize
        if (!resuming) {
            completedChunks.clear()
            if (partFile.exists() && !partFile.delete()) {
                Log.e(TAG, "Cannot remove partial file: ${model.fileName}")
                return@withContext false
            }
        }

        if (totalSize <= 0L) {
            Log.e(TAG, "Invalid expected size: $totalSize")
            return@withContext false
        }

        val totalChunksLong = (totalSize + CHUNK_SIZE - 1L) / CHUNK_SIZE

        if (totalChunksLong <= 0L || totalChunksLong > Int.MAX_VALUE) {
            Log.e(TAG, "Invalid chunk count for ${model.fileName}")
            return@withContext false
        }

        val totalChunks = totalChunksLong.toInt()

        try {
            if (!resuming) {
                RandomAccessFile(partFile, "rw").use { file ->
                    file.setLength(totalSize)
                    file.fd.sync()
                }
            }

            for (chunkIndex in 0 until totalChunks) {
                if (chunkIndex in completedChunks) continue
                val result = downloadChunk(
                    url = downloadUrl,
                    chunkIndex = chunkIndex,
                    partFile = partFile,
                    totalSize = totalSize
                ) ?: run {
                    Log.e(TAG, "Chunk $chunkIndex failed: ${model.fileName}")
                    return@withContext false
                }

                if (result.totalSize != totalSize) {
                    Log.e(TAG, "Server size changed during download")
                    return@withContext false
                }

                completedChunks.add(chunkIndex)

                onChunkCompleted(
                    chunkIndex,
                    completedChunks.toSet(),
                    totalSize,
                    totalChunks
                )
            }

            val success = partFile.isFile &&
                    partFile.length() == totalSize &&
                    completedChunks.size == totalChunks &&
                    completedChunks.containsAll((0 until totalChunks).toList())

            Log.d(
                TAG,
                "Download ${if (success) "completed" else "incomplete"}: " +
                        "${model.fileName}, bytes=${partFile.length()}"
            )

            success
        } catch (e: Exception) {
            Log.e(TAG, "Download failed: ${model.fileName}", e)
            false
        }
    }

    private fun downloadChunk(
        url: String,
        chunkIndex: Int,
        partFile: File,
        totalSize: Long
    ): ChunkResult? {

        val start = chunkIndex.toLong() * CHUNK_SIZE

        if (start >= totalSize) return null

        val requestedEnd = minOf(
            start + CHUNK_SIZE - 1L,
            totalSize - 1L
        )

        val request = Request.Builder()
            .url(url)
            .header("Range", "bytes=$start-$requestedEnd")
            .build()

        return try {
            client.newCall(request).execute().use { response ->

                if (response.code != 206) {
                    Log.e(
                        TAG,
                        "Expected HTTP 206, received ${response.code} " +
                                "for chunk $chunkIndex"
                    )
                    return null
                }

                val body = response.body ?: return null
                val contentRange = response.header("Content-Range")
                    ?: return null

                val range = parseContentRange(contentRange) ?: return null

                if (range.start != start ||
                    range.end != requestedEnd ||
                    range.end < range.start ||
                    range.totalSize <= range.end ||
                    range.totalSize != totalSize
                ) {
                    Log.e(TAG, "Unexpected Content-Range: $contentRange")
                    return null
                }

                val expectedLength = range.end - range.start + 1L
                val bodyLength = body.contentLength()

                if (bodyLength != -1L && bodyLength != expectedLength) {
                    Log.e(TAG, "Incorrect body length for chunk $chunkIndex")
                    return null
                }

                RandomAccessFile(partFile, "rw").use { file ->
                    file.seek(start)

                    body.byteStream().use { input ->
                        val buffer = ByteArray(64 * 1024)
                        var written = 0L

                        while (true) {
                            val count = input.read(buffer)
                            if (count == -1) break
                            if (count == 0) continue

                            if (written + count > expectedLength) {
                                Log.e(TAG, "Chunk exceeds expected length")
                                return null
                            }

                            file.write(buffer, 0, count)
                            written += count
                        }

                        if (written != expectedLength) {
                            Log.e(
                                TAG,
                                "Incomplete chunk: expected=$expectedLength, " +
                                        "written=$written"
                            )
                            return null
                        }
                    }

                    file.fd.sync()
                }

                ChunkResult(range.totalSize)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Chunk download error: $chunkIndex", e)
            null
        }
    }

    private fun parseContentRange(value: String): ContentRange? {
        val match = Regex("""bytes\s+(\d+)-(\d+)/(\d+)""")
            .matchEntire(value.trim()) ?: return null

        return try {
            ContentRange(
                start = match.groupValues[1].toLong(),
                end = match.groupValues[2].toLong(),
                totalSize = match.groupValues[3].toLong()
            )
        } catch (_: NumberFormatException) {
            null
        }
    }

    private data class ContentRange(
        val start: Long,
        val end: Long,
        val totalSize: Long
    )

    private data class ChunkResult(
        val totalSize: Long
    )
}
