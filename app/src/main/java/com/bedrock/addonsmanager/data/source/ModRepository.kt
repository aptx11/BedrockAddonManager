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
import java.util.concurrent.ConcurrentHashMap
import java.util.zip.Deflater
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

class ModRepository(private val context: Context) {
    val storagePaths = StoragePaths(context)

    private data class CachedScan<T>(
        val basePath: String,
        val signature: Long,
        val items: List<T>,
        val timestampMs: Long
    )

    private data class ParsedPackMeta(
        val pack: ModPack,
        val dependencyUuids: List<String>
    )

    @Volatile
    private var worldsCache: CachedScan<MinecraftWorld>? = null
    private val packsMetaCache = ConcurrentHashMap<PackType, CachedScan<ParsedPackMeta>>()

    /** Clears in-memory directory scan caches so the next load rescans storage. */
    fun invalidateCache() {
        worldsCache = null
        packsMetaCache.clear()
    }

    suspend fun isRootAvailable(): Boolean = ShellProvider.isRootAvailable()

    suspend fun evaluateStorageAccess(): StorageAccessState = withContext(Dispatchers.IO) {
        val rootOk = isRootAvailable()
        val state = storagePaths.evaluateAccessState(rootOk)
        ShellProvider.configure(
            context = context,
            mode = state.activeMode,
            basePath = storagePaths.basePath,
            safTreeUri = state.safTreeUri
        )
        state
    }

    // Signature comes from listing metadata only — no per-entry stat calls.
    private fun computeDirectorySignature(entries: List<RemoteFileEntry>): Long =
        Companion.computeDirectorySignature(entries)

    /**
     * Load all Minecraft Worlds from the launcher directory using SuFile/File and concurrent coroutines.
     * Uses a directory signature cache to skip full rescans when world folders haven't changed.
     */
    suspend fun loadWorlds(forceRefresh: Boolean = false): Result<List<MinecraftWorld>> = withContext(Dispatchers.IO) {
        try {
            val basePath = storagePaths.basePath
            val worldsDir = storagePaths.worldsPath
            val worldEntries = ShellProvider.listDirectory(worldsDir)
                .filter { it.isDirectory && !it.name.startsWith(".") }

            if (worldEntries.isEmpty() && ShellProvider.currentMode() == StorageAccessMode.ROOT) {
                val worldsDirFile = SuFile(worldsDir)
                if (!worldsDirFile.exists() || !worldsDirFile.isDirectory) {
                    Log.w(TAG, "Worlds directory does not exist or not a directory: $worldsDir")
                    worldsCache = null
                    return@withContext Result.success(emptyList())
                }
            }

            val signature = computeDirectorySignature(worldEntries)
            val cached = worldsCache
            if (!forceRefresh &&
                cached != null &&
                cached.basePath == basePath &&
                cached.signature == signature &&
                System.currentTimeMillis() - cached.timestampMs < SCAN_CACHE_TTL_MS
            ) {
                return@withContext Result.success(cached.items)
            }

            val cacheBase = File(context.cacheDir, "world_icons")
            val dirSizes = ShellProvider.getChildDirectorySizes(worldsDir)

            val worlds = worldEntries.mapConcurrently(maxConcurrency = IO_CONCURRENCY_LIMIT) { entry ->
                val folderName = entry.name
                val worldFolderPath = entry.fullPath
                val folderLastModified = entry.lastModified

                // 1. Read levelname.txt and clean formatting codes
                val levelNamePath = "$worldFolderPath/levelname.txt"
                val levelNameContent = ShellProvider.readFileText(levelNamePath)
                val rawWorldName = levelNameContent?.lineSequence()?.firstOrNull()?.trim()
                    ?.takeIf { it.isNotEmpty() } ?: folderName
                val worldName = ShellProvider.stripMinecraftColorCodes(rawWorldName).ifBlank { folderName }

                // 2. Cache world icon if missing or stale (avoids redundant su calls)
                val iconCacheFile = File(cacheBase, "${hashString(worldFolderPath)}_world_icon.jpeg")
                val cacheValid = iconCacheFile.exists() &&
                    iconCacheFile.length() > 0 &&
                    (folderLastModified <= 0L || iconCacheFile.lastModified() >= folderLastModified)

                val iconPath = if (cacheValid) {
                    iconCacheFile.absolutePath
                } else {
                    val iconCached = ShellProvider.copyImageToCache(
                        sourcePath = "$worldFolderPath/world_icon.jpeg",
                        targetCacheFile = iconCacheFile,
                        sourceLastModified = folderLastModified
                    ) || ShellProvider.copyImageToCache(
                        sourcePath = "$worldFolderPath/world_icon.png",
                        targetCacheFile = iconCacheFile,
                        sourceLastModified = folderLastModified
                    )
                    if (iconCached && iconCacheFile.exists() && iconCacheFile.length() > 0) {
                        iconCacheFile.absolutePath
                    } else null
                }

                // 3. Read active resource and behavior packs concurrently
                val (activeResources, activeBehaviors) = coroutineScope {
                    val resources = async { loadActivePackEntries(worldFolderPath, PackType.RESOURCE) }
                    val behaviors = async { loadActivePackEntries(worldFolderPath, PackType.BEHAVIOR) }
                    resources.await() to behaviors.await()
                }

                // Recursive size walk only when directly readable; via SuFile it
                // would shell-stat the whole world tree on every scan.
                val size = dirSizes[folderName]
                    ?: File(worldFolderPath).takeIf { it.canRead() }?.let { ContentFiles.directorySize(it) }
                    ?: 0L

                MinecraftWorld(
                    folderName = folderName,
                    worldPath = worldFolderPath,
                    name = worldName,
                    iconLocalPath = iconPath,
                    activeResourcePacks = activeResources,
                    activeBehaviorPacks = activeBehaviors,
                    lastModified = folderLastModified,
                    fileSize = size
                )
            }

            val sorted = worlds.sortedByDescending { it.lastModified }
            worldsCache = CachedScan(basePath, signature, sorted, System.currentTimeMillis())
            Result.success(sorted)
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
     * Archive packs (.mcpack / .zip) are scanned in a single ZipInputStream pass per file.
     * Reuses parsed metadata when the directory signature hasn't changed and [forceRefresh] is false.
     */
    suspend fun loadAvailablePacks(
        type: PackType,
        activeUuids: Set<String> = emptySet(),
        knownInstalledUuids: Set<String>? = null,
        forceRefresh: Boolean = false
    ): Result<List<ModPack>> = withContext(Dispatchers.IO) {
        try {
            val basePath = storagePaths.basePath
            val packsDir = when (type) {
                PackType.RESOURCE -> storagePaths.resourcePacksPath
                PackType.BEHAVIOR -> storagePaths.behaviorPacksPath
                PackType.SKIN -> storagePaths.skinPacksPath
            }

            val listedEntries = ShellProvider.listDirectory(packsDir)
                .filter { entry ->
                    !entry.name.startsWith(".") && (
                        entry.isDirectory ||
                            entry.name.substringAfterLast('.', "").lowercase() in ARCHIVE_EXTENSIONS
                        )
                }
            if (listedEntries.isEmpty() && ShellProvider.currentMode() == StorageAccessMode.ROOT) {
                val packsDirFile = SuFile(packsDir)
                if (!packsDirFile.exists() || !packsDirFile.isDirectory) {
                    Log.w(TAG, "Packs directory does not exist or not a directory: $packsDir")
                    packsMetaCache.remove(type)
                    return@withContext Result.success(emptyList())
                }
            }

            val signature = computeDirectorySignature(listedEntries)
            val cached = packsMetaCache[type]
            val parsedPacks: List<ParsedPackMeta> = if (
                !forceRefresh &&
                cached != null &&
                cached.basePath == basePath &&
                cached.signature == signature &&
                System.currentTimeMillis() - cached.timestampMs < SCAN_CACHE_TTL_MS
            ) {
                cached.items
            } else {
                val cacheBase = File(context.cacheDir, "pack_icons/${type.dirName}")
                val dirSizes = ShellProvider.getChildDirectorySizes(packsDir)

                val freshlyParsed = listedEntries.mapConcurrently(maxConcurrency = IO_CONCURRENCY_LIMIT) { entry ->
                    val folderName = entry.name
                    val packPath = entry.fullPath
                    val isArchive = !entry.isDirectory
                    val entryLastModified = entry.lastModified
                    val iconCacheFile = File(cacheBase, "${hashString(packPath)}_pack_icon.png")
                    val iconCacheValid = iconCacheFile.exists() &&
                        iconCacheFile.length() > 0 &&
                        (entryLastModified <= 0L || iconCacheFile.lastModified() >= entryLastModified)

                    val archiveData = if (isArchive) {
                        // SAF/Shizuku archives are not directly readable and have
                        // no root fallback: copy to cache via the backend first.
                        val mode = ShellProvider.currentMode()
                        val needsBackendCopy = !File(packPath).canRead() && (
                            mode == StorageAccessMode.SAF ||
                                mode == StorageAccessMode.SHIZUKU_RUN_AS ||
                                mode == StorageAccessMode.SHIZUKU_SHELL
                            )
                        if (needsBackendCopy) {
                            val tempArchive = File(
                                File(context.cacheDir, "archive_scan"),
                                "${hashString(packPath)}.tmp"
                            )
                            val copied = ShellProvider.copyImageToCache(
                                sourcePath = packPath,
                                targetCacheFile = tempArchive,
                                sourceLastModified = entryLastModified
                            )
                            if (copied && tempArchive.length() > 0) {
                                try {
                                    readArchivePackSinglePass(tempArchive, iconCacheFile, !iconCacheValid)
                                } finally {
                                    tempArchive.delete()
                                }
                            } else null
                        } else {
                            readArchivePackSinglePass(
                                archiveFile = SuFile(packPath),
                                iconCacheFile = iconCacheFile,
                                extractIcon = !iconCacheValid
                            )
                        }
                    } else null

                    val manifestText = if (isArchive) {
                        archiveData?.manifestText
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
                    val (resolvedName, resolvedDescription) = if (isArchive) {
                        if (!shouldResolveFromLangFiles(rawName, rawDescription)) {
                            ShellProvider.stripMinecraftColorCodes(rawName) to
                                ShellProvider.stripMinecraftColorCodes(rawDescription)
                        } else {
                            val translations = buildTranslationsFromLangEntries(archiveData?.langEntries.orEmpty())
                            resolveWithTranslations(rawName, rawDescription, translations)
                        }
                    } else {
                        resolveFromLangFiles(
                            packFolderPath = packPath,
                            originalName = rawName,
                            originalDescription = rawDescription
                        )
                    }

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

                    val iconPath = if (iconCacheValid) {
                        iconCacheFile.absolutePath
                    } else if (isArchive) {
                        if (archiveData?.iconExtracted == true && iconCacheFile.exists() && iconCacheFile.length() > 0) {
                            iconCacheFile.absolutePath
                        } else null
                    } else {
                        val iconCached = ShellProvider.copyImageToCache(
                            sourcePath = "$packPath/pack_icon.png",
                            targetCacheFile = iconCacheFile,
                            sourceLastModified = entryLastModified
                        ) || ShellProvider.copyImageToCache(
                            sourcePath = "$packPath/pack_icon.jpg",
                            targetCacheFile = iconCacheFile,
                            sourceLastModified = entryLastModified
                        )
                        if (iconCached && iconCacheFile.exists() && iconCacheFile.length() > 0) {
                            iconCacheFile.absolutePath
                        } else null
                    }

                    val fileSize = if (isArchive) {
                        entry.size.takeIf { it > 0 } ?: 0L
                    } else {
                        dirSizes[folderName]
                            ?: File(packPath).takeIf { it.canRead() }?.let { ContentFiles.directorySize(it) }
                            ?: 0L
                    }

                    val depUuids = if (type == PackType.BEHAVIOR) {
                        manifest.dependenciesSafe
                            .mapNotNull { it.uuid?.trim()?.takeIf { id -> id.isNotBlank() && id != uuid } }
                            .distinct()
                    } else {
                        emptyList()
                    }

                    ParsedPackMeta(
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
                            isActive = false,
                            lastModified = entryLastModified,
                            fileSize = fileSize,
                            isArchiveFile = isArchive
                        ),
                        dependencyUuids = depUuids
                    )
                }.filterNotNull()

                packsMetaCache[type] = CachedScan(basePath, signature, freshlyParsed, System.currentTimeMillis())
                freshlyParsed
            }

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
                    isActive = activeUuids.contains(pack.uuid),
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
        activeBehaviorUuids: Set<String> = emptySet(),
        forceRefresh: Boolean = false
    ): Triple<Result<List<ModPack>>, Result<List<ModPack>>, Result<List<ModPack>>> = coroutineScope {
        val resDeferred = async { loadAvailablePacks(PackType.RESOURCE, activeResourceUuids, forceRefresh = forceRefresh) }
        val behDeferred = async { loadAvailablePacks(PackType.BEHAVIOR, activeBehaviorUuids, forceRefresh = forceRefresh) }
        val skinDeferred = async { loadAvailablePacks(PackType.SKIN, forceRefresh = forceRefresh) }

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
            val existingEntries = loadActivePackEntries(worldFolderPath, type)
            val mergedEntries = mergeWorldPackEntries(
                existing = existingEntries,
                packsToActivate = packsToActivate.map { it.uuid to it.version },
                deactivateUuids = packsToDeactivate.map { it.uuid }.toSet()
            )
            if (mergedEntries == existingEntries) {
                // No-op toggle: skip rewrite, backup, chmod and cache invalidation.
                return@withContext Result.success(Unit)
            }

            val jsonOutput = PackManifest.gson.toJson(mergedEntries)
            val success = ShellProvider.writeFileText(
                context = context,
                targetFilePath = jsonFilePath,
                content = jsonOutput,
                createBackup = true
            )

            if (success) {
                worldsCache = null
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
        val deletedPacks = mutableListOf<ModPack>()
        try {
            for (pack in packs) {
                val packsDir = when (pack.packType) {
                    PackType.RESOURCE -> storagePaths.resourcePacksPath
                    PackType.BEHAVIOR -> storagePaths.behaviorPacksPath
                    PackType.SKIN -> storagePaths.skinPacksPath
                }
                val packPath = "$packsDir/${pack.folderName}"
                val deleted = ShellProvider.deletePath(packPath)
                if (!deleted) {
                    // Still clean world references/caches for packs already deleted.
                    cleanupWorldReferences(deletedPacks)
                    invalidateCache()
                    return@withContext Result.failure(IOException("Failed to delete: $packPath"))
                }
                deletedPacks.add(pack)

                val cacheBase = File(context.cacheDir, "pack_icons/${pack.packType.dirName}")
                val iconCacheFile = File(cacheBase, "${hashString(packPath)}_pack_icon.png")
                if (iconCacheFile.exists()) {
                    iconCacheFile.delete()
                }
            }

            cleanupWorldReferences(packs)

            invalidateCache()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Error deleting mod packs", e)
            Result.failure(e)
        }
    }

    /** Removes deleted Resource/Behavior pack UUIDs from every world's pack JSON. */
    private suspend fun cleanupWorldReferences(deletedPacks: List<ModPack>) {
        val resDeactivateUuids = deletedPacks
            .filter { it.packType == PackType.RESOURCE }.map { it.uuid }.toSet()
        val behDeactivateUuids = deletedPacks
            .filter { it.packType == PackType.BEHAVIOR }.map { it.uuid }.toSet()
        if (resDeactivateUuids.isEmpty() && behDeactivateUuids.isEmpty()) return

        val worldFolders = ShellProvider.listDirectory(storagePaths.worldsPath).filter { it.isDirectory }
        worldFolders.mapConcurrently(maxConcurrency = IO_CONCURRENCY_LIMIT) { worldFolder ->
            val worldPath = worldFolder.fullPath
            if (resDeactivateUuids.isNotEmpty()) {
                removeUuidsFromWorldIfPresent(worldPath, PackType.RESOURCE, resDeactivateUuids)
            }
            if (behDeactivateUuids.isNotEmpty()) {
                removeUuidsFromWorldIfPresent(worldPath, PackType.BEHAVIOR, behDeactivateUuids)
            }
        }
    }

    /**
     * Reads a world's pack JSON file and writes it back only if at least one UUID in
     * [uuidsToRemove] is actually present, avoiding redundant writes and `.bak` churn.
     */
    private suspend fun removeUuidsFromWorldIfPresent(
        worldFolderPath: String,
        type: PackType,
        uuidsToRemove: Set<String>
    ) {
        if (type.jsonFileName.isBlank() || uuidsToRemove.isEmpty()) return
        val existingEntries = loadActivePackEntries(worldFolderPath, type)
        if (existingEntries.isEmpty()) return
        val filteredEntries = existingEntries.filterNot { uuidsToRemove.contains(it.packId) }
        if (filteredEntries.size == existingEntries.size) return

        val jsonFilePath = "$worldFolderPath/${type.jsonFileName}"
        val jsonOutput = PackManifest.gson.toJson(filteredEntries)
        ShellProvider.writeFileText(
            context = context,
            targetFilePath = jsonFilePath,
            content = jsonOutput,
            createBackup = true
        )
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
                            // Already compressed: store blocks as-is instead of
                            // recompressing, then restore the level for folders.
                            zip.setLevel(Deflater.NO_COMPRESSION)
                            zip.putNextEntry(ZipEntry(entryName))
                            openPackInputStream(source).use { input ->
                                ContentFiles.copy(input, zip, buffer)
                            }
                            zip.closeEntry()
                            zip.setLevel(Deflater.BEST_SPEED)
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

    private data class ArchivePackData(
        val manifestText: String?,
        val langEntries: Map<String, String>,
        val iconExtracted: Boolean
    )

    /**
     * Reads `manifest.json`, `.lang` files under `texts/`, and `pack_icon.(png|jpg)` from an archive pack
     * in a single ZipInputStream pass so each `.mcpack`/`.zip` is opened only once.
     */
    private fun readArchivePackSinglePass(
        archiveFile: File,
        iconCacheFile: File,
        extractIcon: Boolean
    ): ArchivePackData {
        var manifestText: String? = null
        // Retain only en_US plus the alphabetically-first fallback language;
        // buildTranslationsFromLangEntries never needs the rest.
        var enUsLang: Pair<String, String>? = null
        var fallbackLang: Pair<String, String>? = null
        var iconExtracted = false

        fun readEntryText(zip: ZipInputStream, buffer: ByteArray, maxBytes: Int): String? {
            val baos = ByteArrayOutputStream()
            var len: Int
            while (zip.read(buffer).also { len = it } > 0) {
                if (baos.size() + len > maxBytes) return null
                baos.write(buffer, 0, len)
            }
            return baos.toString("UTF-8")
        }

        try {
            val buffer = ByteArray(8192)
            openPackInputStream(archiveFile).use { input ->
                ZipInputStream(input).use { zip ->
                    var entry = zip.nextEntry
                    while (entry != null) {
                        if (!entry.isDirectory) {
                            val normalizedName = entry.name.replace('\\', '/')
                            val fileName = normalizedName.substringAfterLast('/')
                            when {
                                manifestText == null && fileName.equals("manifest.json", ignoreCase = true) -> {
                                    manifestText = readEntryText(zip, buffer, MAX_MANIFEST_BYTES)
                                }
                                extractIcon && !iconExtracted && (
                                    fileName.equals("pack_icon.png", ignoreCase = true) ||
                                        fileName.equals("pack_icon.jpg", ignoreCase = true)
                                    ) -> {
                                    iconCacheFile.parentFile?.mkdirs()
                                    var total = 0L
                                    var oversized = false
                                    FileOutputStream(iconCacheFile).use { output ->
                                        var len: Int
                                        while (zip.read(buffer).also { len = it } > 0) {
                                            total += len
                                            if (total > MAX_ICON_BYTES) {
                                                oversized = true
                                                break
                                            }
                                            output.write(buffer, 0, len)
                                        }
                                    }
                                    if (oversized) {
                                        iconCacheFile.delete()
                                    } else {
                                        iconCacheFile.setReadable(true, false)
                                        iconExtracted = true
                                    }
                                }
                                fileName.endsWith(".lang", ignoreCase = true) -> {
                                    val segments = normalizedName.split('/')
                                    val textsIndex = segments.indexOfLast { it.equals("texts", ignoreCase = true) }
                                    if (textsIndex != -1 && textsIndex == segments.size - 2) {
                                        val isEnUs = fileName.equals("en_US.lang", ignoreCase = true)
                                        val keep = isEnUs ||
                                            fallbackLang == null ||
                                            fileName.lowercase() < fallbackLang!!.first.lowercase()
                                        if (keep) {
                                            val text = readEntryText(zip, buffer, MAX_LANG_BYTES)
                                            if (text != null) {
                                                if (isEnUs) enUsLang = fileName to text
                                                else fallbackLang = fileName to text
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        zip.closeEntry()
                        entry = zip.nextEntry
                    }
                }
            }
        } catch (_: Throwable) {
            // Return whatever was successfully parsed before the error
        }

        val langEntries = buildMap {
            enUsLang?.let { put(it.first, it.second) }
            fallbackLang?.let { put(it.first, it.second) }
        }
        return ArchivePackData(
            manifestText = manifestText,
            langEntries = langEntries,
            iconExtracted = iconExtracted
        )
    }

    fun resolveFromLangFiles(
        packFolderPath: String,
        originalName: String,
        originalDescription: String
    ): Pair<String, String> = Companion.resolveFromLangFiles(packFolderPath, originalName, originalDescription)

    private fun hashString(input: String): String {
        return try {
            val digest = SHA256_DIGEST.get() ?: MessageDigest.getInstance("SHA-256").also { SHA256_DIGEST.set(it) }
            digest.reset()
            val bytes = digest.digest(input.toByteArray(Charsets.UTF_8))
            // Truncate SHA-256 to 16 bytes (32 hex chars) using a fast lookup table
            val chars = CharArray(32)
            for (i in 0 until 16) {
                val v = bytes[i].toInt() and 0xFF
                chars[i * 2] = HEX_CHARS[v ushr 4]
                chars[i * 2 + 1] = HEX_CHARS[v and 0x0F]
            }
            String(chars)
        } catch (_: Exception) {
            input.hashCode().toUInt().toString(16)
        }
    }

    companion object {
        private const val TAG = "ModRepository"
        private const val IO_CONCURRENCY_LIMIT = 8
        // Signature match is the real freshness check; TTL is only a backstop
        // for in-place edits that do not bump folder mtime/size.
        private const val SCAN_CACHE_TTL_MS = 10 * 60_000L
        private const val MAX_MANIFEST_BYTES = 2 * 1024 * 1024
        private const val MAX_LANG_BYTES = 2 * 1024 * 1024
        private const val MAX_ICON_BYTES = 8L * 1024 * 1024
        private val ARCHIVE_EXTENSIONS = setOf("mcpack", "zip")
        private val HEX_CHARS = "0123456789abcdef".toCharArray()
        private val SHA256_DIGEST: ThreadLocal<MessageDigest> = ThreadLocal.withInitial {
            MessageDigest.getInstance("SHA-256")
        }

        internal fun computeDirectorySignature(entries: List<RemoteFileEntry>): Long {
            var h = entries.size.toLong()
            for (entry in entries) {
                h = 31 * h + entry.name.hashCode()
                h = 31 * h + entry.lastModified
                h = 31 * h + entry.size
                h = 31 * h + if (entry.isDirectory) 1 else 0
            }
            return h
        }

        /**
         * Pure merge for world pack toggles: removes [deactivateUuids], appends
         * activations not already present (preserving existing order/subpack).
         * Returns [existing] unchanged (equal list) for a no-op toggle.
         */
        internal fun mergeWorldPackEntries(
            existing: List<WorldPackEntry>,
            packsToActivate: List<Pair<String, List<Int>>>,
            deactivateUuids: Set<String>
        ): List<WorldPackEntry> {
            val merged = existing.filterNot { deactivateUuids.contains(it.packId) }.toMutableList()
            val currentUuids = merged.map { it.packId }.toMutableSet()
            for ((uuid, version) in packsToActivate) {
                if (currentUuids.add(uuid)) {
                    merged.add(WorldPackEntry(packId = uuid, version = version))
                }
            }
            return merged
        }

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

            return buildTranslationsFromLangEntries(langEntries)
        }

        internal fun buildTranslationsFromLangEntries(langEntries: Map<String, String>): Map<String, String> {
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
