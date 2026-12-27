package com.bedrock.addonsmanager.data.source

import android.content.Context
import android.net.Uri
import android.util.Log
import com.bedrock.addonsmanager.data.model.*
import com.google.gson.reflect.TypeToken
import com.topjohnwu.superuser.io.SuFile
import com.topjohnwu.superuser.io.SuFileInputStream
import kotlinx.coroutines.*
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.security.MessageDigest
import java.util.zip.Deflater
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

class ModRepository(private val context: Context) {
    val storagePaths = StoragePaths(context)

    suspend fun isRootAvailable(): Boolean = ShellProvider.isRootAvailable()

    suspend fun evaluateStorageAccess(): StorageAccessState = withContext(Dispatchers.IO) {
        val rootOk = isRootAvailable()
        storagePaths.evaluateAccessState(rootOk)
    }

    /**
     * Load all Minecraft Worlds from the launcher directory using SuFile/File and concurrent coroutines.
     */
    suspend fun loadWorlds(): Result<List<MinecraftWorld>> = withContext(Dispatchers.IO) {
        try {
            val worldsDir = storagePaths.worldsPath
            val worldsDirFile = SuFile(worldsDir)

            if (!worldsDirFile.exists() || !worldsDirFile.isDirectory) {
                Log.w(TAG, "Worlds directory does not exist or not a directory: $worldsDir")
                return@withContext Result.success(emptyList())
            }

            val worldFolders = worldsDirFile.listFiles()
                ?.filter { it.isDirectory && !it.name.startsWith(".") }
                ?: emptyList()
            val cacheBase = File(context.cacheDir, "world_icons")
            val dirSizes = ShellProvider.getChildDirectorySizes(worldsDir)

            val worlds = worldFolders.mapConcurrently(maxConcurrency = IO_CONCURRENCY_LIMIT) { folder ->
                val folderName = folder.name
                val worldFolderPath = folder.absolutePath

                // 1. Read levelname.txt and clean formatting codes
                val levelNamePath = "$worldFolderPath/levelname.txt"
                val levelNameContent = ShellProvider.readFileText(levelNamePath)
                val rawWorldName = levelNameContent?.lineSequence()?.firstOrNull()?.trim()
                    ?.takeIf { it.isNotEmpty() } ?: folderName
                val worldName = ShellProvider.stripMinecraftColorCodes(rawWorldName).ifBlank { folderName }

                // 2. Cache world icon if available (world_icon.jpeg or world_icon.png)
                val iconCacheFile = File(cacheBase, "${hashString(worldFolderPath)}_world_icon.jpeg")
                val iconCached = ShellProvider.copyImageToCache("$worldFolderPath/world_icon.jpeg", iconCacheFile) ||
                    ShellProvider.copyImageToCache("$worldFolderPath/world_icon.png", iconCacheFile)
                val iconPath = if (iconCached && iconCacheFile.exists()) iconCacheFile.absolutePath else null

                // 3. Read active resource and behavior packs concurrently
                val (activeResources, activeBehaviors) = coroutineScope {
                    val resources = async { loadActivePackEntries(worldFolderPath, PackType.RESOURCE) }
                    val behaviors = async { loadActivePackEntries(worldFolderPath, PackType.BEHAVIOR) }
                    resources.await() to behaviors.await()
                }

                val size = dirSizes[folderName] ?: ContentFiles.directorySize(folder)

                MinecraftWorld(
                    folderName = folderName,
                    worldPath = worldFolderPath,
                    name = worldName,
                    iconLocalPath = iconPath,
                    activeResourcePacks = activeResources,
                    activeBehaviorPacks = activeBehaviors,
                    lastModified = folder.lastModified(),
                    fileSize = size
                )
            }

            Result.success(worlds.sortedByDescending { it.lastModified })
        } catch (e: CancellationException) {
            throw e
        } catch (e: SecurityException) {
            Log.e(TAG, "Permission error loading worlds", e)
            Result.failure(IOException("Storage access denied while reading worlds: ${e.localizedMessage}", e))
        } catch (e: Exception) {
            Log.e(TAG, "Error loading worlds", e)
            Result.failure(e)
        }
    }

    /**
     * Load active pack entries from world_resource_packs.json or world_behavior_packs.json
     */
    suspend fun loadActivePackEntries(
        worldFolderPath: String,
        type: PackType
    ): List<WorldPackEntry> = withContext(Dispatchers.IO) {
        if (type.jsonFileName.isBlank()) return@withContext emptyList()
        try {
            val jsonPath = "$worldFolderPath/${type.jsonFileName}"
            val content = ShellProvider.readFileText(jsonPath) ?: return@withContext emptyList()
            val cleaned = ContentFiles.withoutComments(content)
            val typeToken = object : TypeToken<List<WorldPackEntry>>() {}.type
            PackManifest.gson.fromJson<List<WorldPackEntry>>(cleaned, typeToken) ?: emptyList()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Failed to parse active pack entries for ${type.jsonFileName}", e)
            emptyList()
        }
    }

    /**
     * Load available mod packs (Resource Packs, Behavior Packs, or Skin Packs) concurrently.
     */
    suspend fun loadAvailablePacks(
        type: PackType,
        activeUuids: Set<String> = emptySet(),
        knownInstalledUuids: Set<String>? = null
    ): Result<List<ModPack>> = withContext(Dispatchers.IO) {
        try {
            val packsDir = when (type) {
                PackType.RESOURCE -> storagePaths.resourcePacksPath
                PackType.BEHAVIOR -> storagePaths.behaviorPacksPath
                PackType.SKIN -> storagePaths.skinPacksPath
            }

            val packsDirFile = SuFile(packsDir)
            if (!packsDirFile.exists() || !packsDirFile.isDirectory) {
                Log.w(TAG, "Packs directory does not exist or not a directory: $packsDir")
                return@withContext Result.success(emptyList())
            }

            val packEntries = packsDirFile.listFiles()
                ?.filter { entry ->
                    !entry.name.startsWith(".") && (
                        entry.isDirectory ||
                            (entry.isFile && entry.extension.lowercase() in ARCHIVE_EXTENSIONS)
                        )
                }
                ?: emptyList()

            val cacheBase = File(context.cacheDir, "pack_icons/${type.dirName}")
            val dirSizes = ShellProvider.getChildDirectorySizes(packsDir)

            data class ParsedPack(
                val pack: ModPack,
                val dependencyUuids: List<String>
            )

            val parsedPacks = packEntries.mapConcurrently(maxConcurrency = IO_CONCURRENCY_LIMIT) { entry ->
                val folderName = entry.name
                val packPath = entry.absolutePath
                val isArchive = entry.isFile

                val manifestText = if (isArchive) {
                    readTextEntryFromArchive(entry, "manifest.json")
                } else {
                    ShellProvider.readFileText("$packPath/manifest.json")
                } ?: return@mapConcurrently null

                val manifest: PackManifest = try {
                    PackManifest.gson.fromJson(ContentFiles.withoutComments(manifestText), PackManifest::class.java)
                } catch (e: Exception) {
                    Log.w(TAG, "Failed parsing manifest for $folderName", e)
                    return@mapConcurrently null
                } ?: return@mapConcurrently null

                val header = manifest.header
                val uuid = header?.uuidSafe?.takeIf { it.isNotBlank() }
                    ?: manifest.modulesSafe.firstOrNull { it.uuidSafe.isNotBlank() }?.uuidSafe
                    ?: return@mapConcurrently null

                // Resolve translated names & descriptions, then strip Minecraft § codes
                val rawName = header?.nameSafe ?: ""
                val rawDescription = header?.description ?: ""
                val (resolvedName, resolvedDescription) = resolveFromLangFiles(
                    packFolderPath = packPath,
                    originalName = rawName,
                    originalDescription = rawDescription
                )

                val cleanName = ShellProvider.stripMinecraftColorCodes(
                    resolvedName.ifBlank { rawName.ifBlank { folderName } }
                ).ifBlank { folderName }
                val cleanDescription = ShellProvider.stripMinecraftColorCodes(
                    resolvedDescription.ifBlank { rawDescription }
                )

                val version = header?.versionSafe ?: listOf(1, 0, 0)
                val versionString = version.joinToString(".")
                val authors = manifest.metadata?.authorsSafe
                    ?.map { ShellProvider.stripMinecraftColorCodes(it) }
                    ?: emptyList()
                val minEngine = header?.minEngineVersion?.takeIf { it.isNotEmpty() }?.joinToString(".")

                val iconCacheFile = File(cacheBase, "${hashString(packPath)}_pack_icon.png")
                val iconPath = if (iconCacheFile.exists() && iconCacheFile.length() > 0) {
                    iconCacheFile.absolutePath
                } else if (isArchive) {
                    val extracted = extractImageFromArchive(entry, "pack_icon.png", iconCacheFile)
                    if (extracted && iconCacheFile.exists() && iconCacheFile.length() > 0) iconCacheFile.absolutePath else null
                } else {
                    val iconCached = ShellProvider.copyImageToCache("$packPath/pack_icon.png", iconCacheFile) ||
                        ShellProvider.copyImageToCache("$packPath/pack_icon.jpg", iconCacheFile)
                    if (iconCached && iconCacheFile.exists() && iconCacheFile.length() > 0) iconCacheFile.absolutePath else null
                }

                val fileSize = if (isArchive) {
                    entry.length()
                } else {
                    dirSizes[folderName] ?: ContentFiles.directorySize(entry)
                }

                val depUuids = if (type == PackType.BEHAVIOR) {
                    manifest.dependenciesSafe
                        .mapNotNull { it.uuid?.trim()?.takeIf { id -> id.isNotBlank() && id != uuid } }
                        .distinct()
                } else {
                    emptyList()
                }

                ParsedPack(
                    pack = ModPack(
                        folderName = folderName,
                        packType = type,
                        uuid = uuid,
                        name = cleanName,
                        description = cleanDescription,
                        version = version,
                        versionString = versionString,
                        authors = authors,
                        minEngineVersion = minEngine,
                        iconLocalPath = iconPath,
                        isActive = activeUuids.contains(uuid),
                        lastModified = entry.lastModified(),
                        fileSize = fileSize,
                        isArchiveFile = isArchive
                    ),
                    dependencyUuids = depUuids
                )
            }.filterNotNull()

            // Flag duplicate header UUIDs within the scanned packs
            val uuidCounts = parsedPacks.groupingBy { it.pack.uuid }.eachCount()
            val availableUuidSet = knownInstalledUuids ?: parsedPacks.map { it.pack.uuid }.toSet()

            val finalPacks = parsedPacks.map { (pack, deps) ->
                val missingDeps = if (type == PackType.BEHAVIOR && deps.isNotEmpty()) {
                    deps.filterNot { availableUuidSet.contains(it) }
                } else {
                    emptyList()
                }
                pack.copy(
                    hasDuplicateUuid = (uuidCounts[pack.uuid] ?: 0) > 1,
                    missingDependencies = missingDeps
                )
            }.sortedWith(
                compareByDescending<ModPack> { it.isActive }
                    .thenBy { it.name.lowercase() }
            )

            Result.success(finalPacks)
        } catch (e: CancellationException) {
            throw e
        } catch (e: SecurityException) {
            Log.e(TAG, "Permission error loading packs for $type", e)
            Result.failure(IOException("Storage access denied while reading ${type.displayName}: ${e.localizedMessage}", e))
        } catch (e: Exception) {
            Log.e(TAG, "Error loading packs for $type", e)
            Result.failure(e)
        }
    }

    /**
     * Loads Resource, Behavior, and Skin packs in parallel and resolves cross-pack
     * dependencies (Behavior -> Resource) and cross-pack duplicate UUIDs.
     */
    suspend fun loadAllLocalPacks(
        activeResourceUuids: Set<String> = emptySet(),
        activeBehaviorUuids: Set<String> = emptySet()
    ): Triple<Result<List<ModPack>>, Result<List<ModPack>>, Result<List<ModPack>>> = coroutineScope {
        val resDeferred = async { loadAvailablePacks(PackType.RESOURCE, activeResourceUuids) }
        val behDeferred = async { loadAvailablePacks(PackType.BEHAVIOR, activeBehaviorUuids) }
        val skinDeferred = async { loadAvailablePacks(PackType.SKIN) }

        val resResult = resDeferred.await()
        val behResult = behDeferred.await()
        val skinResult = skinDeferred.await()

        val resPacks = resResult.getOrDefault(emptyList())
        val behPacks = behResult.getOrDefault(emptyList())
        val skinPacks = skinResult.getOrDefault(emptyList())

        val installedResourceUuids = resPacks.map { it.uuid }.toSet()
        val allInstalledUuids = (resPacks + behPacks + skinPacks).groupingBy { it.uuid }.eachCount()

        val updatedRes = resResult.map { list ->
            list.map { it.copy(hasDuplicateUuid = (allInstalledUuids[it.uuid] ?: 0) > 1) }
        }
        val updatedBeh = behResult.map { list ->
            list.map { pack ->
                // Check Behavior Pack dependency UUIDs specifically against installed Resource Packs
                // (and any other installed pack if dependency wasn't a resource pack)
                val unresolved = pack.missingDependencies.filterNot { depUuid ->
                    installedResourceUuids.contains(depUuid) || (allInstalledUuids[depUuid] ?: 0) > 0
                }
                pack.copy(
                    hasDuplicateUuid = (allInstalledUuids[pack.uuid] ?: 0) > 1,
                    missingDependencies = unresolved
                )
            }
        }
        val updatedSkin = skinResult.map { list ->
            list.map { it.copy(hasDuplicateUuid = (allInstalledUuids[it.uuid] ?: 0) > 1) }
        }

        Triple(updatedRes, updatedBeh, updatedSkin)
    }

    /**
     * Safely update the world's active pack list (world_resource_packs.json or world_behavior_packs.json).
     */
    suspend fun updateWorldPacks(
        worldFolderPath: String,
        type: PackType,
        packsToActivate: List<ModPack>,
        packsToDeactivate: List<ModPack>
    ): Result<Unit> = withContext(Dispatchers.IO) {
        if (type.jsonFileName.isBlank()) return@withContext Result.success(Unit)
        try {
            val jsonFilePath = "$worldFolderPath/${type.jsonFileName}"
            val existingEntries = loadActivePackEntries(worldFolderPath, type).toMutableList()

            val deactivateUuids = packsToDeactivate.map { it.uuid }.toSet()
            existingEntries.removeAll { deactivateUuids.contains(it.packId) }

            val currentUuids = existingEntries.map { it.packId }.toSet()
            for (pack in packsToActivate) {
                if (!currentUuids.contains(pack.uuid)) {
                    existingEntries.add(
                        WorldPackEntry(
                            packId = pack.uuid,
                            version = pack.version
                        )
                    )
                }
            }

            val jsonOutput = PackManifest.gson.toJson(existingEntries)
            val success = ShellProvider.writeFileText(
                context = context,
                targetFilePath = jsonFilePath,
                content = jsonOutput,
                createBackup = true
            )

            if (success) {
                Result.success(Unit)
            } else {
                Result.failure(IOException("Failed to write updated packs to $jsonFilePath"))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Error updating world packs", e)
            Result.failure(e)
        }
    }

    /**
     * Delete a single mod pack permanently and clean up references from all worlds.
     */
    suspend fun deleteModPack(pack: ModPack): Result<Unit> = deleteModPacks(listOf(pack))

    /**
     * Batch delete multiple mod packs permanently and clean up their references across all worlds.
     */
    suspend fun deleteModPacks(packs: List<ModPack>): Result<Unit> = withContext(Dispatchers.IO) {
        if (packs.isEmpty()) return@withContext Result.success(Unit)
        try {
            for (pack in packs) {
                val packsDir = when (pack.packType) {
                    PackType.RESOURCE -> storagePaths.resourcePacksPath
                    PackType.BEHAVIOR -> storagePaths.behaviorPacksPath
                    PackType.SKIN -> storagePaths.skinPacksPath
                }
                val packPath = "$packsDir/${pack.folderName}"
                val suFile = SuFile(packPath)

                if (suFile.exists()) {
                    val deleted = if (suFile.isDirectory) suFile.deleteRecursively() else suFile.delete()
                    if (!deleted) {
                        val shellResult = ShellProvider.exec("rm", "-rf", packPath)
                        if (!shellResult.isSuccess) {
                            return@withContext Result.failure(IOException("Failed to delete: $packPath"))
                        }
                    }
                }

                val cacheBase = File(context.cacheDir, "pack_icons/${pack.packType.dirName}")
                val iconCacheFile = File(cacheBase, "${hashString(packPath)}_pack_icon.png")
                if (iconCacheFile.exists()) {
                    iconCacheFile.delete()
                }
            }

            // Clean up references from all worlds in one pass per world/packType
            val worldsDirFile = SuFile(storagePaths.worldsPath)
            if (worldsDirFile.exists() && worldsDirFile.isDirectory) {
                val worldFolders = worldsDirFile.listFiles()?.filter { it.isDirectory } ?: emptyList()
                val resDeactivate = packs.filter { it.packType == PackType.RESOURCE }
                val behDeactivate = packs.filter { it.packType == PackType.BEHAVIOR }

                worldFolders.mapConcurrently(maxConcurrency = IO_CONCURRENCY_LIMIT) { worldFolder ->
                    val worldPath = worldFolder.absolutePath
                    if (resDeactivate.isNotEmpty()) {
                        updateWorldPacks(worldPath, PackType.RESOURCE, emptyList(), resDeactivate)
                    }
                    if (behDeactivate.isNotEmpty()) {
                        updateWorldPacks(worldPath, PackType.BEHAVIOR, emptyList(), behDeactivate)
                    }
                }
            }

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Error deleting mod packs", e)
            Result.failure(e)
        }
    }

    /**
     * Exports selected [packs] into a single `.mcpack` (1 pack) or `.mcaddon` (multiple packs) zip
     * written to [outputUri].
     */
    suspend fun exportPacksToUri(packs: List<ModPack>, outputUri: Uri): Result<Unit> = withContext(Dispatchers.IO) {
        if (packs.isEmpty()) return@withContext Result.failure(IllegalArgumentException("No packs selected for export"))
        try {
            val outStream = context.contentResolver.openOutputStream(outputUri)
                ?: return@withContext Result.failure(IOException("Unable to open destination file"))

            outStream.use { rawOut ->
                ZipOutputStream(BufferedOutputStream(rawOut, ContentFiles.BUFFER_SIZE)).use { zip ->
                    zip.setLevel(Deflater.BEST_SPEED)
                    val buffer = ByteArray(ContentFiles.BUFFER_SIZE)
                    val multiPack = packs.size > 1

                    for (pack in packs) {
                        val baseDir = when (pack.packType) {
                            PackType.RESOURCE -> storagePaths.resourcePacksPath
                            PackType.BEHAVIOR -> storagePaths.behaviorPacksPath
                            PackType.SKIN -> storagePaths.skinPacksPath
                        }
                        val source = SuFile("$baseDir/${pack.folderName}")
                        if (!source.exists()) continue

                        val prefix = if (multiPack) "${pack.folderName}/" else ""
                        if (source.isFile) {
                            // Already an archive: if single, copy entries or nest; for multi, include entry
                            val entryName = if (multiPack) pack.folderName else "${pack.name}.mcpack"
                            zip.putNextEntry(ZipEntry(entryName))
                            openPackInputStream(source).use { input ->
                                ContentFiles.copy(input, zip, buffer)
                            }
                            zip.closeEntry()
                        } else {
                            writeSuDirectoryToZip(source, prefix, zip, buffer)
                        }
                    }
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Error exporting packs", e)
            Result.failure(e)
        }
    }

    private fun writeSuDirectoryToZip(
        rootDir: SuFile,
        prefix: String,
        zip: ZipOutputStream,
        buffer: ByteArray
    ) {
        val stack = ArrayDeque<Pair<SuFile, String>>()
        stack.add(rootDir to prefix)
        while (stack.isNotEmpty()) {
            val (dir, relBase) = stack.removeLast()
            val children = dir.listFiles() ?: continue
            for (child in children) {
                val childRel = "$relBase${child.name}"
                if (child.isDirectory) {
                    zip.putNextEntry(ZipEntry("$childRel/"))
                    zip.closeEntry()
                    stack.add(child to "$childRel/")
                } else if (child.isFile) {
                    val entry = ZipEntry(childRel)
                    entry.time = child.lastModified()
                    zip.putNextEntry(entry)
                    openPackInputStream(child).use { input ->
                        ContentFiles.copy(input, zip, buffer)
                    }
                    zip.closeEntry()
                }
            }
        }
    }

    private fun openPackInputStream(file: File): InputStream {
        return try {
            if (file.canRead()) FileInputStream(file) else SuFileInputStream.open(file as? SuFile ?: SuFile(file.absolutePath))
        } catch (_: Throwable) {
            SuFileInputStream.open(file as? SuFile ?: SuFile(file.absolutePath))
        }
    }

    private fun readTextEntryFromArchive(archiveFile: File, targetFileName: String): String? {
        return try {
            openPackInputStream(archiveFile).use { input ->
                ZipInputStream(input).use { zip ->
                    var entry = zip.nextEntry
                    while (entry != null) {
                        if (!entry.isDirectory) {
                            val name = entry.name.replace('\\', '/')
                            if (name.equals(targetFileName, ignoreCase = true) ||
                                name.substringAfterLast('/').equals(targetFileName, ignoreCase = true)
                            ) {
                                return zip.readBytes().toString(Charsets.UTF_8)
                            }
                        }
                        zip.closeEntry()
                        entry = zip.nextEntry
                    }
                }
            }
            null
        } catch (_: Throwable) {
            null
        }
    }

    private fun extractImageFromArchive(archiveFile: File, targetFileName: String, destFile: File): Boolean {
        return try {
            destFile.parentFile?.mkdirs()
            openPackInputStream(archiveFile).use { input ->
                ZipInputStream(input).use { zip ->
                    var entry = zip.nextEntry
                    while (entry != null) {
                        if (!entry.isDirectory) {
                            val name = entry.name.replace('\\', '/')
                            if (name.equals(targetFileName, ignoreCase = true) ||
                                name.substringAfterLast('/').equals(targetFileName, ignoreCase = true)
                            ) {
                                FileOutputStream(destFile).use { output ->
                                    zip.copyTo(output)
                                }
                                destFile.setReadable(true, false)
                                return true
                            }
                        }
                        zip.closeEntry()
                        entry = zip.nextEntry
                    }
                }
            }
            false
        } catch (_: Throwable) {
            false
        }
    }

    fun resolveFromLangFiles(
        packFolderPath: String,
        originalName: String,
        originalDescription: String
    ): Pair<String, String> = Companion.resolveFromLangFiles(packFolderPath, originalName, originalDescription)

    private fun hashString(input: String): String {
        return try {
            val bytes = MessageDigest.getInstance("MD5").digest(input.toByteArray())
            bytes.joinToString("") { "%02x".format(it) }
        } catch (e: Exception) {
            input.hashCode().toString()
        }
    }

    companion object {
        private const val TAG = "ModRepository"
        private const val IO_CONCURRENCY_LIMIT = 8
        private val ARCHIVE_EXTENSIONS = setOf("mcpack", "zip")

        internal fun shouldResolveFromLangFiles(
            originalName: String,
            originalDescription: String
        ): Boolean {
            val nameLooksLikeKey = originalName.isBlank() || originalName.none(Char::isWhitespace)
            val descriptionLooksLikeKey = originalDescription.isBlank() || originalDescription.none(Char::isWhitespace)
            return nameLooksLikeKey || descriptionLooksLikeKey
        }

        fun resolveFromLangFiles(
            packFolderPath: String,
            originalName: String,
            originalDescription: String
        ): Pair<String, String> {
            val cleanOrigName = ShellProvider.stripMinecraftColorCodes(originalName)
            val cleanOrigDesc = ShellProvider.stripMinecraftColorCodes(originalDescription)

            if (!shouldResolveFromLangFiles(originalName, originalDescription)) {
                return cleanOrigName to cleanOrigDesc
            }

            var packFile: File = File(packFolderPath)
            if (!fileExists(packFile)) {
                try {
                    val suFile = SuFile(packFolderPath)
                    if (fileExists(suFile)) {
                        packFile = suFile
                    } else {
                        return cleanOrigName to cleanOrigDesc
                    }
                } catch (_: Throwable) {
                    return cleanOrigName to cleanOrigDesc
                }
            }

            if (isFile(packFile)) {
                val translations = readArchiveLangTranslations(packFile)
                return resolveWithTranslations(originalName, originalDescription, translations)
            }

            val textsDir = File(packFolderPath, "texts")
            val effectiveTextsDir: File? = if (fileExists(textsDir) && isDirectory(textsDir)) {
                textsDir
            } else {
                val suTexts = try { SuFile(packFolderPath, "texts") } catch (_: Throwable) { null }
                if (suTexts != null && fileExists(suTexts) && isDirectory(suTexts)) {
                    suTexts
                } else {
                    val children = listFiles(packFile)
                    children.firstOrNull { isDirectory(it) && it.name.equals("texts", ignoreCase = true) }
                }
            }

            if (effectiveTextsDir == null || !isDirectory(effectiveTextsDir)) {
                return cleanOrigName to cleanOrigDesc
            }

            val allFiles = listFiles(effectiveTextsDir)
            val langFiles = allFiles.filter { isFile(it) && it.extension.equals("lang", ignoreCase = true) }
            if (langFiles.isEmpty()) {
                return cleanOrigName to cleanOrigDesc
            }

            val enUsFile = langFiles.find { it.name.equals("en_US.lang", ignoreCase = true) }
            val fallbackFiles = langFiles.filter { it != enUsFile }.sortedBy { it.name.lowercase() }

            val targetFile = enUsFile ?: fallbackFiles.firstOrNull() ?: return cleanOrigName to cleanOrigDesc
            val content = readFileContent(targetFile) ?: return cleanOrigName to cleanOrigDesc
            val translations = ShellProvider.parseLangFile(content).toMutableMap()

            if (enUsFile != null && fallbackFiles.isNotEmpty()) {
                val needNameFallback = originalName.isNotBlank() &&
                    !translations.containsKey(originalName) && !translations.containsKey(originalName.trim())
                val needDescFallback = originalDescription.isNotBlank() &&
                    !translations.containsKey(originalDescription) && !translations.containsKey(originalDescription.trim())
                if (needNameFallback || needDescFallback) {
                    for (fallback in fallbackFiles) {
                        val fallbackContent = readFileContent(fallback) ?: continue
                        val fallbackMap = ShellProvider.parseLangFile(fallbackContent)
                        fallbackMap.forEach { (k, v) -> translations.putIfAbsent(k, v) }
                        if ((!needNameFallback || translations.containsKey(originalName.trim())) &&
                            (!needDescFallback || translations.containsKey(originalDescription.trim()))
                        ) {
                            break
                        }
                    }
                }
            }

            return resolveWithTranslations(originalName, originalDescription, translations)
        }

        fun resolveWithTranslations(
            originalName: String,
            originalDescription: String,
            translations: Map<String, String>
        ): Pair<String, String> {
            val cleanOrigName = ShellProvider.stripMinecraftColorCodes(originalName)
            val cleanOrigDesc = ShellProvider.stripMinecraftColorCodes(originalDescription)
            if (translations.isEmpty()) {
                return cleanOrigName to cleanOrigDesc
            }

            val resolvedName = when {
                translations.containsKey(originalName) -> translations[originalName] ?: cleanOrigName
                translations.containsKey(originalName.trim()) -> translations[originalName.trim()] ?: cleanOrigName
                originalName.isBlank() && translations.containsKey("pack.name") -> translations["pack.name"] ?: cleanOrigName
                else -> cleanOrigName
            }

            val resolvedDescription = when {
                translations.containsKey(originalDescription) -> translations[originalDescription] ?: cleanOrigDesc
                translations.containsKey(originalDescription.trim()) -> translations[originalDescription.trim()] ?: cleanOrigDesc
                originalDescription.isBlank() && translations.containsKey("pack.description") -> translations["pack.description"] ?: cleanOrigDesc
                else -> cleanOrigDesc
            }

            return ShellProvider.stripMinecraftColorCodes(resolvedName) to
                ShellProvider.stripMinecraftColorCodes(resolvedDescription)
        }

        private fun fileExists(file: File): Boolean = try { file.exists() } catch (_: Throwable) { false }
        private fun isDirectory(file: File): Boolean = try { file.isDirectory } catch (_: Throwable) { false }
        private fun isFile(file: File): Boolean = try { file.isFile } catch (_: Throwable) { false }

        private fun listFiles(dir: File): List<File> {
            val list = try { dir.listFiles()?.toList() } catch (_: Throwable) { null }
            if (list != null) return list
            return try { SuFile(dir.absolutePath).listFiles()?.toList() ?: emptyList() } catch (_: Throwable) { emptyList() }
        }

        private fun readFileContent(file: File): String? {
            try {
                if (file.exists() && file.canRead()) {
                    return file.readText(Charsets.UTF_8)
                }
            } catch (_: Throwable) {
            }
            try {
                val suFile = if (file is SuFile) file else SuFile(file.absolutePath)
                return SuFileInputStream.open(suFile).bufferedReader(Charsets.UTF_8).use { it.readText() }
            } catch (_: Throwable) {
            }
            return null
        }

        private fun readArchiveLangTranslations(archiveFile: File): Map<String, String> {
            val langEntries = mutableMapOf<String, String>()
            try {
                val inputStream = try {
                    if (archiveFile.canRead()) FileInputStream(archiveFile)
                    else SuFileInputStream.open(archiveFile as? SuFile ?: SuFile(archiveFile.absolutePath))
                } catch (_: Throwable) {
                    SuFileInputStream.open(archiveFile as? SuFile ?: SuFile(archiveFile.absolutePath))
                }

                ZipInputStream(inputStream).use { zip ->
                    var entry = zip.nextEntry
                    while (entry != null) {
                        if (!entry.isDirectory) {
                            val name = entry.name.replace('\\', '/')
                            val segments = name.split('/')
                            val textsIndex = segments.indexOfLast { it.equals("texts", ignoreCase = true) }
                            if (textsIndex != -1 && textsIndex == segments.size - 2 && name.endsWith(".lang", ignoreCase = true)) {
                                val fileName = segments.last()
                                val baos = ByteArrayOutputStream()
                                val buffer = ByteArray(4096)
                                var len: Int
                                while (zip.read(buffer).also { len = it } > 0) {
                                    baos.write(buffer, 0, len)
                                }
                                langEntries[fileName] = baos.toString("UTF-8")
                            }
                        }
                        zip.closeEntry()
                        entry = zip.nextEntry
                    }
                }
            } catch (_: Throwable) {
                return emptyMap()
            }

            if (langEntries.isEmpty()) return emptyMap()

            val enUsKey = langEntries.keys.find { it.equals("en_US.lang", ignoreCase = true) }
            val fallbackKeys = langEntries.keys.filter { it != enUsKey }.sortedBy { it.lowercase() }

            val targetKey = enUsKey ?: fallbackKeys.firstOrNull() ?: return emptyMap()
            val content = langEntries[targetKey] ?: return emptyMap()
            val translations = ShellProvider.parseLangFile(content).toMutableMap()

            if (enUsKey != null && fallbackKeys.isNotEmpty()) {
                for (fallbackKey in fallbackKeys) {
                    langEntries[fallbackKey]?.let { fbContent ->
                        val fbMap = ShellProvider.parseLangFile(fbContent)
                        fbMap.forEach { (k, v) -> translations.putIfAbsent(k, v) }
                    }
                }
            }

            return translations
        }
    }
}
