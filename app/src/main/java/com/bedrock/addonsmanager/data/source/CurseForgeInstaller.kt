package com.bedrock.addonsmanager.data.source

import android.content.Context
import android.net.Uri
import com.bedrock.addonsmanager.core.curseforge.CurseForgeClient
import com.bedrock.addonsmanager.core.curseforge.model.ContentFile
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

data class InstallResult(
    val resourcePacks: Int,
    val behaviorPacks: Int,
    val skinPacks: Int,
    val worlds: Int,
    val warnings: List<String>
)

/**
 * Token to allow immediate cancellation of active download/install operations.
 */
class CancellationToken {
    private val _cancelled = AtomicBoolean(false)
    private val activeCall = AtomicReference<Call?>(null)

    val isCancelled: Boolean get() = _cancelled.get()

    fun attachCall(call: Call) {
        activeCall.set(call)
        if (isCancelled) {
            call.cancel()
        }
    }

    fun clearCall() {
        activeCall.set(null)
    }

    fun cancel() {
        _cancelled.set(true)
        activeCall.getAndSet(null)?.cancel()
    }

    fun throwIfCancelled() {
        if (isCancelled) throw CancellationException("Operation cancelled")
    }
}

class CurseForgeInstaller(
    private val context: Context,
    private val storagePaths: StoragePaths,
    private val curseForgeClient: CurseForgeClient = CurseForgeClient
) {

    private val okHttpClient = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(300, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    companion object {
        private const val DOWNLOAD_DIR = "curseforge_downloads"

        /**
         * Clean up orphaned download and temp import files in cacheDir (call on startup or failure).
         */
        fun cleanupOrphanedDownloads(context: Context) {
            val cacheDir = File(context.cacheDir, DOWNLOAD_DIR)
            if (cacheDir.exists() && cacheDir.isDirectory) {
                cacheDir.listFiles()?.forEach { file ->
                    runCatching { file.deleteRecursively() }
                }
            }
            // Also sweep stale import_*.tmp / curseforge_import_* leftovers
            context.cacheDir.listFiles()?.forEach { file ->
                if (file.name.startsWith("import_") || file.name.startsWith("curseforge_import_")) {
                    runCatching { file.deleteRecursively() }
                }
            }
        }
    }

    fun cleanupOrphanedDownloads() = Companion.cleanupOrphanedDownloads(context)

    suspend fun downloadAndInstall(
        file: ContentFile,
        progress: (Int) -> Unit = {},
        cancellationToken: CancellationToken = CancellationToken()
    ): Result<InstallResult> = withContext(Dispatchers.IO) {
        val safeName = File(file.fileName ?: "content_${file.id}.zip").name
        if (safeName.isBlank() || safeName == "." || safeName == "..") {
            return@withContext Result.failure(IOException("Invalid filename"))
        }
        val cacheDir = File(context.cacheDir, DOWNLOAD_DIR).apply { mkdirs() }
        val cacheFile = File(cacheDir, "${file.id}_$safeName")

        try {
            cancellationToken.throwIfCancelled()

            // 1. Resolve download URL (including /download-url endpoint fallback)
            val downloadUrl = resolveDownloadUrl(file)
            if (downloadUrl.isNullOrBlank()) {
                return@withContext Result.failure(
                    ThirdPartyDownloadDisabledException(
                        "The mod author has disabled third-party downloads for this file. " +
                            "Open the mod page in your browser to download it manually."
                    )
                )
            }

            cancellationToken.throwIfCancelled()

            // 2. Download phase: maps 0..75%
            downloadFile(
                url = downloadUrl,
                destination = cacheFile,
                expectedBytes = file.fileSize,
                progress = { pct -> progress((pct * 0.75f).toInt().coerceIn(0, 75)) },
                cancellationToken = cancellationToken
            )

            cancellationToken.throwIfCancelled()

            // 3. Import phase: maps 75..100%
            val archiveResult = ContentArchive.importUri(
                context = context,
                uri = Uri.fromFile(cacheFile),
                worldsDir = storagePaths.worldsDir,
                resourcePacksDir = storagePaths.resourcePacksDir,
                behaviorPacksDir = storagePaths.behaviorPacksDir,
                skinPacksDir = storagePaths.skinPacksDir,
                worldOnly = false,
                progress = { pct -> progress(75 + (pct * 0.25f).toInt().coerceIn(0, 25)) }
            )

            progress(100)

            if (archiveResult.total() == 0 && archiveResult.warnings.isNotEmpty()) {
                return@withContext Result.failure(IOException(archiveResult.warnings.first()))
            }

            Result.success(
                InstallResult(
                    resourcePacks = archiveResult.resourcePacks,
                    behaviorPacks = archiveResult.behaviorPacks,
                    skinPacks = archiveResult.skinPacks,
                    worlds = archiveResult.worlds,
                    warnings = archiveResult.warnings
                )
            )
        } catch (e: CancellationException) {
            Result.failure(e)
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            cancellationToken.clearCall()
            if (cacheFile.exists()) {
                runCatching { cacheFile.delete() }
            }
        }
    }

    private suspend fun resolveDownloadUrl(file: ContentFile): String? {
        file.downloadUrl?.takeIf { it.isNotBlank() }?.let { return it }
        return try {
            curseForgeClient.getFileDownloadUrl(file.modId, file.id)?.takeIf { it.isNotBlank() }
        } catch (_: Exception) {
            null
        }
    }

    private fun downloadFile(
        url: String,
        destination: File,
        expectedBytes: Long,
        progress: (Int) -> Unit,
        cancellationToken: CancellationToken
    ) {
        val request = Request.Builder().url(url).build()
        val call = okHttpClient.newCall(request)
        cancellationToken.attachCall(call)

        call.execute().use { response ->
            if (!response.isSuccessful) {
                if (response.code == HttpURLConnection.HTTP_FORBIDDEN) {
                    throw ThirdPartyDownloadDisabledException(
                        "The mod author has disabled third-party downloads for this file. " +
                            "Open the mod page in your browser to download it manually."
                    )
                }
                throw IOException("Download failed: HTTP ${response.code}")
            }

            val body = response.body ?: throw IOException("Empty response body")
            val contentLength = body.contentLength().takeIf { it > 0 } ?: expectedBytes
            val input = body.byteStream()

            var downloaded = 0L
            var lastProgress = -1
            val buffer = ByteArray(ContentFiles.BUFFER_SIZE)

            FileOutputStream(destination).use { output ->
                while (true) {
                    cancellationToken.throwIfCancelled()
                    val count = input.read(buffer)
                    if (count == -1) break
                    if (Thread.currentThread().isInterrupted) throw IOException("Download interrupted")
                    output.write(buffer, 0, count)
                    downloaded += count

                    if (contentLength > 0) {
                        val currentProgress = ((downloaded * 100) / contentLength).toInt().coerceIn(0, 100)
                        if (currentProgress != lastProgress) {
                            progress(currentProgress)
                            lastProgress = currentProgress
                        }
                    }
                }
            }
        }
    }
}

class ThirdPartyDownloadDisabledException(message: String) : IOException(message)
