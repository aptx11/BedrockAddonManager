package com.bedrock.addonsmanager.data.source

import android.content.Context
import android.net.Uri
import android.util.Log
import com.topjohnwu.superuser.Shell
import com.topjohnwu.superuser.io.SuFile
import com.topjohnwu.superuser.io.SuFileInputStream
import com.topjohnwu.superuser.io.SuFileOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.nio.charset.StandardCharsets

/**
 * Manages file I/O across Root (libsu), Shizuku (run-as / shell), SAF, and Direct File backends.
 */
object ShellProvider {
    private const val TAG = "ShellProvider"

    private val MINECRAFT_COLOR_REGEX = Regex("[§\u00A7][0-9a-zA-Z]")

    @Volatile
    private var activeMode: StorageAccessMode = StorageAccessMode.ROOT

    @Volatile
    private var configuredBasePath: String = StoragePaths.DEFAULT_BASE_PATH

    @Volatile
    private var configuredSafUri: Uri? = null

    @Volatile
    private var appContext: Context? = null

    init {
        Shell.enableVerboseLogging = false
        Shell.setDefaultBuilder(
            Shell.Builder.create()
                .setTimeout(15)
        )
    }

    /**
     * Configures the active non-root/root backend used by subsequent file operations.
     */
    fun configure(
        context: Context,
        mode: StorageAccessMode,
        basePath: String,
        safTreeUri: String?
    ) {
        appContext = context.applicationContext
        activeMode = mode
        configuredBasePath = basePath.trimEnd('/')
        configuredSafUri = safTreeUri?.takeIf { it.isNotBlank() }?.let { Uri.parse(it) }
    }

    fun currentMode(): StorageAccessMode = activeMode

    /**
     * Check whether root access is granted.
     */
    suspend fun isRootAvailable(): Boolean = withContext(Dispatchers.IO) {
        try {
            val shell = Shell.getShell()
            shell.isRoot
        } catch (e: Exception) {
            Log.e(TAG, "Error checking root access", e)
            false
        }
    }

    /**
     * Execute a root shell command and return stdout lines.
     *
     * Each element of [commands] is passed as a separate argv entry, so user-controlled
     * values (folder names, paths) can never break out and inject shell metacharacters.
     */
    suspend fun exec(vararg commands: String): ShellResult = withContext(Dispatchers.IO) {
        try {
            val result = Shell.cmd(*commands).exec()
            ShellResult(
                isSuccess = result.isSuccess,
                code = result.code,
                output = result.out
            )
        } catch (e: Exception) {
            Log.e(TAG, "Command failed: ${commands.joinToString(" ")}", e)
            ShellResult(isSuccess = false, code = -1, output = emptyList(), error = e.message)
        }
    }

    /**
     * Computes byte sizes of immediate child directories under [parentPath] in a single `du` call.
     * Returns a map of `childFolderName -> bytes`, or empty map if unavailable.
     */
    suspend fun getChildDirectorySizes(parentPath: String): Map<String, Long> = withContext(Dispatchers.IO) {
        if (activeMode != StorageAccessMode.ROOT) return@withContext emptyMap()
        try {
            val result = exec("du", "-k", "-d", "1", parentPath)
            if (!result.isSuccess || result.output.isEmpty()) return@withContext emptyMap()
            val normalizedParent = parentPath.trimEnd('/')
            val sizes = mutableMapOf<String, Long>()
            for (line in result.output) {
                val tabIdx = line.indexOf('\t')
                if (tabIdx <= 0) continue
                val kb = line.substring(0, tabIdx).trim().toLongOrNull() ?: continue
                val path = line.substring(tabIdx + 1).trim().trimEnd('/')
                if (path == normalizedParent) continue
                val folderName = path.substringAfterLast('/')
                if (folderName.isNotEmpty()) {
                    sizes[folderName] = kb * 1024L
                }
            }
            sizes
        } catch (_: Exception) {
            emptyMap()
        }
    }

    /**
     * Lists immediate child entries of [dirPath] using the currently configured backend.
     */
    suspend fun listDirectory(dirPath: String): List<RemoteFileEntry> = withContext(Dispatchers.IO) {
        when (activeMode) {
            StorageAccessMode.SHIZUKU_RUN_AS ->
                ShizukuBackend.listDirectory(dirPath, useRunAs = true)
            StorageAccessMode.SHIZUKU_SHELL ->
                ShizukuBackend.listDirectory(dirPath, useRunAs = false)
            StorageAccessMode.SAF -> {
                val ctx = appContext ?: return@withContext emptyList()
                val uri = configuredSafUri ?: return@withContext emptyList()
                val rel = SafBackend.relativePathFromBase(configuredBasePath, dirPath) ?: return@withContext emptyList()
                SafBackend.listDirectory(ctx, uri, rel).map { entry ->
                    entry.copy(fullPath = "${dirPath.trimEnd('/')}/${entry.name}")
                }
            }
            StorageAccessMode.DIRECT_FILE -> {
                val dir = File(dirPath)
                if (!dir.exists() || !dir.isDirectory) return@withContext emptyList()
                dir.listFiles()?.map { child ->
                    RemoteFileEntry(
                        name = child.name,
                        fullPath = child.absolutePath,
                        isDirectory = child.isDirectory,
                        lastModified = child.lastModified(),
                        size = if (child.isFile) child.length() else 0L
                    )
                } ?: emptyList()
            }
            StorageAccessMode.ROOT, StorageAccessMode.AUTO -> {
                val dir = SuFile(dirPath)
                if (!dir.exists() || !dir.isDirectory) return@withContext emptyList()
                dir.listFiles()?.map { child ->
                    RemoteFileEntry(
                        name = child.name,
                        fullPath = child.absolutePath,
                        isDirectory = child.isDirectory,
                        lastModified = child.lastModified(),
                        size = if (child.isFile) child.length() else 0L
                    )
                } ?: emptyList()
            }
        }
    }

    /**
     * Deletes a file or directory using the currently configured backend.
     */
    suspend fun deletePath(targetPath: String): Boolean = withContext(Dispatchers.IO) {
        when (activeMode) {
            StorageAccessMode.SHIZUKU_RUN_AS ->
                ShizukuBackend.deletePath(targetPath, useRunAs = true)
            StorageAccessMode.SHIZUKU_SHELL ->
                ShizukuBackend.deletePath(targetPath, useRunAs = false)
            StorageAccessMode.SAF -> {
                val ctx = appContext ?: return@withContext false
                val uri = configuredSafUri ?: return@withContext false
                val rel = SafBackend.relativePathFromBase(configuredBasePath, targetPath) ?: return@withContext false
                SafBackend.deleteEntry(ctx, uri, rel)
            }
            StorageAccessMode.DIRECT_FILE -> {
                val file = File(targetPath)
                if (!file.exists()) true
                else if (file.isDirectory) file.deleteRecursively()
                else file.delete()
            }
            StorageAccessMode.ROOT, StorageAccessMode.AUTO -> {
                val suFile = SuFile(targetPath)
                if (!suFile.exists()) true
                else {
                    val deleted = if (suFile.isDirectory) suFile.deleteRecursively() else suFile.delete()
                    deleted || exec("rm", "-rf", targetPath).isSuccess
                }
            }
        }
    }

    /**
     * Read the full text of a file using the active backend, with direct File fast path when readable.
     */
    suspend fun readFileText(filePath: String): String? = withContext(Dispatchers.IO) {
        try {
            val regularFile = File(filePath)
            if (regularFile.isFile && regularFile.canRead()) {
                return@withContext regularFile.readText(StandardCharsets.UTF_8)
            }
            when (activeMode) {
                StorageAccessMode.SHIZUKU_RUN_AS ->
                    return@withContext ShizukuBackend.readFileText(filePath, useRunAs = true)
                StorageAccessMode.SHIZUKU_SHELL ->
                    return@withContext ShizukuBackend.readFileText(filePath, useRunAs = false)
                StorageAccessMode.SAF -> {
                    val ctx = appContext ?: return@withContext null
                    val uri = configuredSafUri ?: return@withContext null
                    val rel = SafBackend.relativePathFromBase(configuredBasePath, filePath) ?: return@withContext null
                    return@withContext SafBackend.readFileText(ctx, uri, rel)
                }
                StorageAccessMode.DIRECT_FILE ->
                    return@withContext null
                StorageAccessMode.ROOT, StorageAccessMode.AUTO -> {
                    val suFile = SuFile(filePath)
                    if (!suFile.exists() || !suFile.isFile) return@withContext null
                    SuFileInputStream.open(suFile).bufferedReader(StandardCharsets.UTF_8).use { it.readText() }
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed reading $filePath", e)
            null
        }
    }

    /**
     * Write text to a file using the active backend (Direct File, Shizuku, SAF, or Root SuFile).
     */
    suspend fun writeFileText(
        context: Context,
        targetFilePath: String,
        content: String,
        createBackup: Boolean = true
    ): Boolean = withContext(Dispatchers.IO) {
        try {
            when (activeMode) {
                StorageAccessMode.SHIZUKU_RUN_AS ->
                    return@withContext ShizukuBackend.writeFileText(
                        targetFilePath, content, createBackup, useRunAs = true
                    )
                StorageAccessMode.SHIZUKU_SHELL ->
                    return@withContext ShizukuBackend.writeFileText(
                        targetFilePath, content, createBackup, useRunAs = false
                    )
                StorageAccessMode.SAF -> {
                    val uri = configuredSafUri ?: return@withContext false
                    val rel = SafBackend.relativePathFromBase(configuredBasePath, targetFilePath)
                        ?: return@withContext false
                    return@withContext SafBackend.writeFileText(context, uri, rel, content, createBackup)
                }
                StorageAccessMode.DIRECT_FILE ->
                    return@withContext writeRegularFileText(targetFilePath, content, createBackup)
                StorageAccessMode.ROOT, StorageAccessMode.AUTO -> {
                    // Use direct File when already writable without root
                    val regularTarget = File(targetFilePath)
                    val regularParent = regularTarget.parentFile
                    if ((regularTarget.exists() && regularTarget.canWrite()) ||
                        (regularParent != null && regularParent.exists() && regularParent.canWrite())
                    ) {
                        if (writeRegularFileText(targetFilePath, content, createBackup)) {
                            return@withContext true
                        }
                    }
                }
            }

            // Root (SuFile) path
            val suFile = SuFile(targetFilePath)
            suFile.parentFile?.let { parent ->
                if (!parent.exists()) parent.mkdirs()
            }

            if (createBackup && suFile.exists()) {
                val bakFile = SuFile("$targetFilePath.bak")
                try {
                    SuFileInputStream.open(suFile).use { input ->
                        SuFileOutputStream.open(bakFile).use { output ->
                            input.copyTo(output)
                        }
                    }
                } catch (e: Exception) {
                    Log.w(TAG, "Backup creation failed for $targetFilePath", e)
                }
            }

            val tmpFile = SuFile("$targetFilePath.tmp")
            try {
                SuFileOutputStream.open(tmpFile).bufferedWriter(StandardCharsets.UTF_8).use { it.write(content) }
                try {
                    tmpFile.setReadable(true, false)
                    tmpFile.setWritable(true, false)
                } catch (e: Exception) {
                    Log.w(TAG, "chmod failed for $tmpFile", e)
                }

                val renamed = tmpFile.renameTo(suFile) || exec("mv", "-f", tmpFile.absolutePath, targetFilePath).isSuccess
                if (!renamed) {
                    tmpFile.delete()
                    SuFileOutputStream.open(suFile).bufferedWriter(StandardCharsets.UTF_8).use { it.write(content) }
                }
            } catch (e: Exception) {
                runCatching { if (tmpFile.exists()) tmpFile.delete() }
                throw e
            }

            try {
                suFile.setReadable(true, false)
                suFile.setWritable(true, false)
            } catch (e: Exception) {
                Log.w(TAG, "chmod failed for $targetFilePath", e)
            }
            true
        } catch (e: Exception) {
            Log.e(TAG, "Failed writing to $targetFilePath", e)
            false
        }
    }

    private fun writeRegularFileText(
        targetFilePath: String,
        content: String,
        createBackup: Boolean
    ): Boolean {
        return try {
            val file = File(targetFilePath)
            file.parentFile?.let { parent ->
                if (!parent.exists()) parent.mkdirs()
            }
            if (createBackup && file.exists()) {
                runCatching { file.copyTo(File("$targetFilePath.bak"), overwrite = true) }
            }
            val tmpFile = File("$targetFilePath.tmp")
            tmpFile.writeText(content, StandardCharsets.UTF_8)
            if (!tmpFile.renameTo(file)) {
                tmpFile.delete()
                file.writeText(content, StandardCharsets.UTF_8)
            }
            true
        } catch (e: Exception) {
            Log.e(TAG, "Regular file write failed for $targetFilePath", e)
            false
        }
    }

    /**
     * Copies a local directory tree into [targetDirPath] using SuFile streams or direct File I/O.
     */
    suspend fun copyDirectoryToTarget(sourceDir: File, targetDirPath: String): Boolean = withContext(Dispatchers.IO) {
        try {
            if (activeMode == StorageAccessMode.DIRECT_FILE) {
                val targetDir = File(targetDirPath)
                if (targetDir.exists()) targetDir.deleteRecursively()
                return@withContext sourceDir.copyRecursively(targetDir, overwrite = true)
            }

            val targetDir = SuFile(targetDirPath)
            if (targetDir.exists()) {
                if (!targetDir.deleteRecursively()) {
                    exec("rm", "-rf", targetDirPath)
                }
            }
            if (!targetDir.mkdirs() && !targetDir.isDirectory) {
                return@withContext false
            }
            try {
                targetDir.setReadable(true, false)
                targetDir.setWritable(true, false)
                targetDir.setExecutable(true, false)
            } catch (_: Exception) {}

            val sourceRoot = sourceDir.toPath()
            val buffer = ByteArray(ContentFiles.BUFFER_SIZE)
            sourceDir.walkTopDown().forEach { entry ->
                val rel = sourceRoot.relativize(entry.toPath()).toString().replace(File.separatorChar, '/')
                if (rel.isEmpty()) return@forEach
                val dest = SuFile(targetDirPath, rel)
                if (entry.isDirectory) {
                    if (!dest.exists()) dest.mkdirs()
                    runCatching {
                        dest.setReadable(true, false)
                        dest.setWritable(true, false)
                        dest.setExecutable(true, false)
                    }
                } else if (entry.isFile) {
                    dest.parentFile?.let { if (!it.exists()) it.mkdirs() }
                    FileInputStream(entry).use { input ->
                        SuFileOutputStream.open(dest).use { output ->
                            ContentFiles.copy(input, output, buffer)
                        }
                    }
                    runCatching {
                        dest.setReadable(true, false)
                        dest.setWritable(true, false)
                    }
                }
            }
            true
        } catch (e: Exception) {
            Log.e(TAG, "Failed copying directory to $targetDirPath", e)
            false
        }
    }

    /**
     * Safely copy an image from the target directory into the app's cache using the active backend.
     * Skips copying when [targetCacheFile] is already non-empty and at least as fresh as [sourceLastModified].
     */
    suspend fun copyImageToCache(
        sourcePath: String,
        targetCacheFile: File,
        sourceLastModified: Long = 0L
    ): Boolean = withContext(Dispatchers.IO) {
        try {
            if (targetCacheFile.exists() && targetCacheFile.length() > 0 &&
                (sourceLastModified <= 0L || targetCacheFile.lastModified() >= sourceLastModified)
            ) {
                return@withContext true
            }
            targetCacheFile.parentFile?.mkdirs()

            val regularSource = File(sourcePath)
            if (regularSource.isFile && regularSource.canRead()) {
                val srcLen = regularSource.length()
                val srcMod = regularSource.lastModified()
                if (targetCacheFile.exists() && targetCacheFile.length() == srcLen &&
                    targetCacheFile.lastModified() >= srcMod
                ) {
                    return@withContext true
                }
                regularSource.inputStream().use { input ->
                    targetCacheFile.outputStream().use { output ->
                        input.copyTo(output)
                    }
                }
                targetCacheFile.setReadable(true, false)
                return@withContext true
            }

            when (activeMode) {
                StorageAccessMode.SHIZUKU_RUN_AS ->
                    return@withContext ShizukuBackend.copyFileToLocal(sourcePath, targetCacheFile, useRunAs = true)
                StorageAccessMode.SHIZUKU_SHELL ->
                    return@withContext ShizukuBackend.copyFileToLocal(sourcePath, targetCacheFile, useRunAs = false)
                StorageAccessMode.SAF -> {
                    val ctx = appContext ?: return@withContext false
                    val uri = configuredSafUri ?: return@withContext false
                    val rel = SafBackend.relativePathFromBase(configuredBasePath, sourcePath) ?: return@withContext false
                    return@withContext SafBackend.copyToLocalFile(ctx, uri, rel, targetCacheFile)
                }
                StorageAccessMode.DIRECT_FILE ->
                    return@withContext false
                StorageAccessMode.ROOT, StorageAccessMode.AUTO -> Unit
            }

            val sourceFile = SuFile(sourcePath)
            if (!sourceFile.exists() || !sourceFile.isFile) {
                return@withContext false
            }
            val srcLen = sourceFile.length()
            val srcMod = sourceFile.lastModified()
            if (targetCacheFile.exists() && targetCacheFile.length() == srcLen &&
                targetCacheFile.lastModified() >= srcMod
            ) {
                return@withContext true
            }

            SuFileInputStream.open(sourceFile).use { input ->
                targetCacheFile.outputStream().use { output ->
                    input.copyTo(output)
                }
            }

            targetCacheFile.setReadable(true, false)
            true
        } catch (e: Exception) {
            Log.e(TAG, "Failed caching image $sourcePath", e)
            false
        }
    }

    /**
     * Strip Minecraft Bedrock color/formatting codes (§0-9, §a-z, §A-Z) from text.
     */
    fun stripMinecraftColorCodes(text: String): String {
        if (text.isEmpty()) return text
        return text.replace(MINECRAFT_COLOR_REGEX, "").trim()
    }

    /**
     * Parse a .lang file and return a map of keys to values.
     * Lines starting with # or // are treated as comments and are ignored.
     * Values use the first occurrence of = if duplicates exist.
     *
     * Inline trailing comments ("value # comment") are stripped from values.
     * Minecraft color codes (§a, §l, §r, etc.) are stripped from values.
     */
    fun parseLangFile(content: String): Map<String, String> {
        return content.lines()
            .mapNotNull { line ->
                line.trim().takeIf { it.isNotEmpty() && !it.startsWith('#') && !it.startsWith("//") }
            }
            .mapNotNull { line ->
                val parts = line.split("=", limit = 2)
                if (parts.size == 2) {
                    val key = parts[0].trim().removePrefix("\uFEFF")
                    val rawVal = parts[1]
                    val strippedVal = rawVal.substringBefore('#').substringBefore("//").trim()
                    val value = strippedVal.let {
                        if (it.length >= 2 &&
                            ((it.startsWith('"') && it.endsWith('"')) || (it.startsWith('\'') && it.endsWith('\'')))
                        ) {
                            it.substring(1, it.length - 1).trim()
                        } else {
                            it
                        }
                    }
                    val cleanValue = stripMinecraftColorCodes(value)
                    key to cleanValue
                } else {
                    null
                }
            }
            .toMap()
    }
}

data class ShellResult(
    val isSuccess: Boolean,
    val code: Int,
    val output: List<String>,
    val error: String? = null
)
