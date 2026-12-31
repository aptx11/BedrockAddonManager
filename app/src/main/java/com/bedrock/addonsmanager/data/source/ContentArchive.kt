package com.bedrock.addonsmanager.data.source

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Log
import com.bedrock.addonsmanager.data.model.PackManifest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.zip.ZipFile
import kotlin.coroutines.coroutineContext

data class ContentArchiveResult(
    val worlds: Int = 0,
    val resourcePacks: Int = 0,
    val behaviorPacks: Int = 0,
    val skinPacks: Int = 0,
    val warnings: List<String> = emptyList()
) {
    fun total(): Int = worlds + resourcePacks + behaviorPacks + skinPacks
}

object ContentArchive {
    private const val TAG = "ContentArchive"
    private const val BUFFER_SIZE = 256 * 1024
    private const val MAX_NESTED_DEPTH = 3
    private val ARCHIVE_EXTENSIONS = setOf("zip", "mcpack", "mcaddon", "mcworld")
    private val UNSAFE_NAME_CHARS = Regex("[/\\\\:*?\"<>|]")

    suspend fun importUri(
        context: Context,
        uri: Uri,
        worldsDir: File,
        resourcePacksDir: File,
        behaviorPacksDir: File,
        skinPacksDir: File,
        worldOnly: Boolean = false,
        progress: (Int) -> Unit = {}
    ): ContentArchiveResult = withContext(Dispatchers.IO) {
        val tempDir = Files.createTempDirectory("curseforge_import_").toFile()
        var tempCopiedFile: File? = null
        var resourcePacks = 0
        var behaviorPacks = 0
        var skinPacks = 0
        var worlds = 0
        val warnings = mutableListOf<String>()

        try {
            val sourceFile = if (uri.scheme == "file") {
                File(uri.path ?: "")
            } else {
                val displayName = resolveDisplayName(context, uri)
                val ext = displayName?.substringAfterLast('.', "")?.lowercase()
                    ?.takeIf { it in ARCHIVE_EXTENSIONS } ?: "zip"
                val cacheFile = File(context.cacheDir, "import_${System.currentTimeMillis()}.$ext")
                tempCopiedFile = cacheFile
                context.contentResolver.openInputStream(uri)?.use { input ->
                    FileOutputStream(cacheFile).use { output ->
                        input.copyTo(output)
                    }
                } ?: return@withContext ContentArchiveResult(warnings = listOf("Failed to read source file"))
                cacheFile
            }
            if (!sourceFile.exists()) {
                return@withContext ContentArchiveResult(warnings = listOf("Source file not found"))
            }

            progress(10)
            coroutineContext.ensureActive()

            // Extract main archive & any nested .mcpack / .mcaddon / .mcworld / .zip archives
            extractArchiveRecursively(sourceFile, tempDir, depth = 0)
            progress(45)
            coroutineContext.ensureActive()

            val packsFound = processExtractedContent(
                rootDir = tempDir,
                sourceNameHint = sourceFile.nameWithoutExtension,
                resourcePacksDir = resourcePacksDir,
                behaviorPacksDir = behaviorPacksDir,
                skinPacksDir = skinPacksDir,
                worldsDir = worldsDir,
                worldOnly = worldOnly,
                warnings = warnings
            )

            resourcePacks = packsFound.resourcePacks
            behaviorPacks = packsFound.behaviorPacks
            skinPacks = packsFound.skinPacks
            worlds = packsFound.worlds

            progress(100)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Failed to import archive", e)
            warnings.add("Import failed: ${e.message}")
        } finally {
            deleteRecursively(tempDir)
            tempCopiedFile?.let { if (it.exists()) it.delete() }
        }

        ContentArchiveResult(
            worlds = worlds,
            resourcePacks = resourcePacks,
            behaviorPacks = behaviorPacks,
            skinPacks = skinPacks,
            warnings = warnings
        )
    }

    private fun resolveDisplayName(context: Context, uri: Uri): String? {
        return try {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) cursor.getString(0) else null
                }
        } catch (_: Exception) {
            uri.lastPathSegment
        }
    }

    private suspend fun extractArchiveRecursively(archiveFile: File, destDir: File, depth: Int) {
        if (depth > MAX_NESTED_DEPTH) return
        val extension = archiveFile.extension.lowercase()
        if (extension !in ARCHIVE_EXTENSIONS) {
            throw IOException("Unsupported archive format: $extension")
        }
        extractZip(archiveFile, destDir)

        // Check for nested archive files inside destDir
        val nestedArchives = destDir.walkTopDown()
            .filter { it.isFile && it.extension.lowercase() in ARCHIVE_EXTENSIONS }
            .toList()

        for (nested in nestedArchives) {
            coroutineContext.ensureActive()
            val nestedTarget = File(nested.parentFile, nested.nameWithoutExtension.ifBlank { "nested_${System.nanoTime()}" })
            nestedTarget.mkdirs()
            runCatching {
                extractArchiveRecursively(nested, nestedTarget, depth + 1)
                nested.delete()
            }
        }
    }

    private suspend fun extractZip(zipFile: File, destDir: File) {
        val destNormalized = destDir.toPath().toAbsolutePath().normalize()
        ZipFile(zipFile).use { zip ->
            val buffer = ByteArray(BUFFER_SIZE)
            val entries = zip.entries()
            while (entries.hasMoreElements()) {
                coroutineContext.ensureActive()
                val entry = entries.nextElement()
                val entryName = entry.name.replace('\\', '/')
                val entryPath = destNormalized.resolve(entryName).normalize()
                // Zip Slip protection
                if (!entryPath.startsWith(destNormalized)) {
                    throw IOException("Blocked unsafe zip entry path: ${entry.name}")
                }

                if (entry.isDirectory) {
                    Files.createDirectories(entryPath)
                } else {
                    Files.createDirectories(entryPath.parent)
                    zip.getInputStream(entry).use { input ->
                        FileOutputStream(entryPath.toFile()).use { output ->
                            var len: Int
                            while (input.read(buffer).also { len = it } != -1) {
                                output.write(buffer, 0, len)
                            }
                        }
                    }
                }
            }
        }
    }

    private data class PackCounts(
        var resourcePacks: Int = 0,
        var behaviorPacks: Int = 0,
        var skinPacks: Int = 0,
        var worlds: Int = 0
    )

    private suspend fun processExtractedContent(
        rootDir: File,
        sourceNameHint: String,
        resourcePacksDir: File,
        behaviorPacksDir: File,
        skinPacksDir: File,
        worldsDir: File,
        worldOnly: Boolean,
        warnings: MutableList<String>
    ): PackCounts {
        val counts = PackCounts()
        val processedUuids = mutableSetOf<String>()

        // 1. Detect Minecraft Bedrock Worlds (folders containing level.dat or levelname.txt)
        val worldFolders = findWorldDirectories(rootDir)
        for (worldFolder in worldFolders) {
            coroutineContext.ensureActive()
            val folderName = if (worldFolder == rootDir) {
                sanitizeFolderName(sourceNameHint.ifBlank { "Imported_World_${System.currentTimeMillis()}" })
            } else {
                sanitizeFolderName(worldFolder.name)
            }
            val destWorld = File(worldsDir, folderName)
            if (copyDirectorySmart(worldFolder, destWorld)) {
                counts.worlds++
            } else {
                warnings.add("Failed to copy world: $folderName")
            }
        }

        if (worldOnly) return counts

        // 2. Detect Resource, Behavior, and Skin Packs via manifest.json (skipping packs nested inside worlds if already copied with world, unless standalone)
        val worldRoots = worldFolders.map { it.toPath().toAbsolutePath().normalize() }
        val manifests = findManifestFiles(rootDir).filter { manifestFile ->
            val manifestPath = manifestFile.toPath().toAbsolutePath().normalize()
            worldRoots.none { worldRoot -> manifestPath.startsWith(worldRoot) }
        }

        for (manifestFile in manifests) {
            coroutineContext.ensureActive()
            val packFolder = manifestFile.parentFile ?: continue
            try {
                val manifestContent = ContentFiles.withoutComments(manifestFile.readText())
                val manifest = PackManifest.gson.fromJson(manifestContent, PackManifest::class.java)
                val header = manifest?.header
                val modules = manifest?.modulesSafe.orEmpty()

                if (header == null || modules.isEmpty()) {
                    warnings.add("Skipping ${packFolder.name}: missing header or modules")
                    continue
                }

                val uuid = header.uuidSafe.ifBlank { modules.firstOrNull()?.uuidSafe.orEmpty() }
                if (uuid.isNotBlank() && !processedUuids.add(uuid)) {
                    continue
                }

                val rawName = header.nameSafe
                val cleanName = ShellProvider.stripMinecraftColorCodes(rawName).ifBlank { packFolder.name }
                val targetFolderName = if (packFolder == rootDir) {
                    sanitizeFolderName(cleanName.ifBlank { sourceNameHint }.ifBlank { "pack_${uuid.take(8)}" })
                } else {
                    sanitizeFolderName(packFolder.name)
                }

                val hasResource = modules.any { it.typeSafe.equals("resources", ignoreCase = true) }
                val hasBehavior = modules.any {
                    it.typeSafe.equals("data", ignoreCase = true) ||
                        it.typeSafe.equals("script", ignoreCase = true)
                }
                val hasSkin = modules.any { it.typeSafe.equals("skin_pack", ignoreCase = true) }

                when {
                    hasSkin -> {
                        val destDir = File(skinPacksDir, targetFolderName)
                        if (copyDirectorySmart(packFolder, destDir)) counts.skinPacks++
                        else warnings.add("Failed to copy skin pack: $cleanName")
                    }
                    hasResource -> {
                        val destDir = File(resourcePacksDir, targetFolderName)
                        if (copyDirectorySmart(packFolder, destDir)) counts.resourcePacks++
                        else warnings.add("Failed to copy resource pack: $cleanName")
                    }
                    hasBehavior -> {
                        val destDir = File(behaviorPacksDir, targetFolderName)
                        if (copyDirectorySmart(packFolder, destDir)) counts.behaviorPacks++
                        else warnings.add("Failed to copy behavior pack: $cleanName")
                    }
                    else -> {
                        warnings.add("Unknown pack type for $cleanName (modules: ${modules.joinToString { it.typeSafe }})")
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Failed to process pack at ${packFolder.name}", e)
                warnings.add("Failed to parse ${packFolder.name}: ${e.message}")
            }
        }

        return counts
    }

    private fun findWorldDirectories(dir: File): List<File> {
        val results = mutableListOf<File>()
        fun walk(current: File) {
            val children = current.listFiles() ?: return
            val hasWorldMarker = children.any {
                it.isFile && (it.name.equals("level.dat", ignoreCase = true) ||
                    it.name.equals("levelname.txt", ignoreCase = true))
            }
            if (hasWorldMarker) {
                results.add(current)
                return
            }
            for (child in children) {
                if (child.isDirectory) walk(child)
            }
        }
        walk(dir)
        return results
    }

    private fun findManifestFiles(dir: File): List<File> {
        val results = mutableListOf<File>()
        fun walk(current: File) {
            current.listFiles()?.forEach { file ->
                if (file.isDirectory) {
                    walk(file)
                } else if (file.name.equals("manifest.json", ignoreCase = true)) {
                    results.add(file)
                }
            }
        }
        walk(dir)
        return results
    }

    private fun sanitizeFolderName(name: String): String {
        val sanitized = name.replace(UNSAFE_NAME_CHARS, "_").trim()
        return sanitized.ifBlank { "imported_${System.currentTimeMillis()}" }
    }

    /**
     * Copies [sourceDir] into [destDir] using standard NIO when writable,
     * falling back to root [ShellProvider.copyDirectoryToTarget] for protected paths.
     */
    private suspend fun copyDirectorySmart(sourceDir: File, destDir: File): Boolean {
        return try {
            copyPackDirect(sourceDir, destDir)
            true
        } catch (_: Exception) {
            ShellProvider.copyDirectoryToTarget(sourceDir, destDir.absolutePath)
        }
    }

    private fun copyPackDirect(sourceDir: File, destDir: File) {
        if (destDir.exists()) {
            deleteRecursively(destDir)
        }
        destDir.parentFile?.mkdirs()
        if (destDir.parentFile?.canWrite() != true) {
            throw IOException("Destination parent not writable directly: ${destDir.parentFile}")
        }

        Files.walk(sourceDir.toPath()).use { stream ->
            stream.forEach { sourcePath ->
                val relativePath = sourceDir.toPath().relativize(sourcePath)
                val destPath = destDir.toPath().resolve(relativePath)
                if (Files.isDirectory(sourcePath)) {
                    Files.createDirectories(destPath)
                } else {
                    Files.copy(sourcePath, destPath, StandardCopyOption.REPLACE_EXISTING)
                }
            }
        }

        Files.walk(destDir.toPath()).use { stream ->
            stream.forEach { path ->
                runCatching {
                    path.toFile().setReadable(true, false)
                    path.toFile().setWritable(true, false)
                }
            }
        }
    }

    private fun deleteRecursively(file: File?) {
        file?.let {
            if (it.isDirectory) {
                it.listFiles()?.forEach { child -> deleteRecursively(child) }
            }
            runCatching { it.delete() }
        }
    }
}
