package com.bedrock.addonsmanager.data.source

import android.Manifest
import android.content.Context
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.os.Build
import android.os.Environment
import androidx.compose.runtime.Immutable
import androidx.core.content.ContextCompat
import com.topjohnwu.superuser.io.SuFile
import java.io.File

/**
 * Selectable backend strategy for reading and writing Minecraft Bedrock files.
 */
enum class StorageAccessMode(val displayName: String, val description: String) {
    AUTO("Auto", "Automatically chooses Root, Shizuku, SAF, or Direct File"),
    ROOT("Root (libsu)", "Full access to /data/data via su"),
    SHIZUKU_RUN_AS("Shizuku (run-as)", "Access /data/data if target app is debuggable"),
    SHIZUKU_SHELL("Shizuku (shell)", "Access Android/data or shared paths via Shizuku"),
    SAF("SAF / Provider", "Access a folder granted via Storage Access Framework"),
    DIRECT_FILE("Direct File", "Standard File I/O for shared storage paths")
}

@Immutable
data class StorageAccessState(
    val selectedMode: StorageAccessMode = StorageAccessMode.AUTO,
    val activeMode: StorageAccessMode = StorageAccessMode.ROOT,
    val isRootGranted: Boolean = false,
    val isShizukuAvailable: Boolean = false,
    val isShizukuGranted: Boolean = false,
    val isSafGranted: Boolean = false,
    val safTreeUri: String? = null,
    val hasAllFilesAccess: Boolean = false,
    val requiresRoot: Boolean = true,
    val isBasePathAccessible: Boolean = false,
    val statusReason: String? = null
)

class StoragePaths(private val context: Context) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences("storage_paths_prefs", Context.MODE_PRIVATE)

    companion object {
        const val DEFAULT_BASE_PATH = "/data/data/org.levimc.launcher/games/com.mojang"
        private const val KEY_BASE_PATH = "custom_base_path"
        private const val KEY_ACCESS_MODE = "storage_access_mode"
        private const val KEY_SAF_TREE_URI = "saf_tree_uri"
    }

    var basePath: String
        get() = prefs.getString(KEY_BASE_PATH, DEFAULT_BASE_PATH) ?: DEFAULT_BASE_PATH
        set(value) {
            val cleaned = value.trim().trimEnd('/').ifBlank { DEFAULT_BASE_PATH }
            prefs.edit().putString(KEY_BASE_PATH, cleaned).apply()
        }

    var accessMode: StorageAccessMode
        get() {
            val raw = prefs.getString(KEY_ACCESS_MODE, StorageAccessMode.AUTO.name)
            return runCatching { StorageAccessMode.valueOf(raw ?: StorageAccessMode.AUTO.name) }
                .getOrDefault(StorageAccessMode.AUTO)
        }
        set(value) {
            prefs.edit().putString(KEY_ACCESS_MODE, value.name).apply()
        }

    var safTreeUri: String?
        get() = prefs.getString(KEY_SAF_TREE_URI, null)?.takeIf { it.isNotBlank() }
        set(value) {
            prefs.edit().apply {
                if (value.isNullOrBlank()) remove(KEY_SAF_TREE_URI)
                else putString(KEY_SAF_TREE_URI, value)
            }.apply()
        }

    val resourcePacksDir: File
        get() = File(basePath, "resource_packs")

    val behaviorPacksDir: File
        get() = File(basePath, "behavior_packs")

    val skinPacksDir: File
        get() = File(basePath, "skin_packs")

    val worldsDir: File
        get() = File(basePath, "minecraftWorlds")

    val resourcePacksPath: String
        get() = resourcePacksDir.absolutePath

    val behaviorPacksPath: String
        get() = behaviorPacksDir.absolutePath

    val skinPacksPath: String
        get() = skinPacksDir.absolutePath

    val worldsPath: String
        get() = worldsDir.absolutePath

    fun resetToDefault() {
        prefs.edit().remove(KEY_BASE_PATH).apply()
    }

    fun hasExternalStorageAccess(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Environment.isExternalStorageManager()
        } else {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.READ_EXTERNAL_STORAGE
            ) == PackageManager.PERMISSION_GRANTED
        }
    }

    fun resolveEffectiveMode(
        isRootGranted: Boolean,
        isShizukuGranted: Boolean,
        isSafGranted: Boolean,
        currentPath: String = basePath
    ): StorageAccessMode {
        val selected = accessMode
        if (selected != StorageAccessMode.AUTO) return selected

        val isInternalData = currentPath.startsWith("/data/")
        return when {
            isRootGranted -> StorageAccessMode.ROOT
            isSafGranted -> StorageAccessMode.SAF
            isInternalData && isShizukuGranted -> StorageAccessMode.SHIZUKU_RUN_AS
            isShizukuGranted -> StorageAccessMode.SHIZUKU_SHELL
            else -> StorageAccessMode.DIRECT_FILE
        }
    }

    suspend fun evaluateAccessState(isRootGranted: Boolean): StorageAccessState {
        val currentPath = basePath
        val requiresRoot = currentPath.startsWith("/data/")
        val hasAllFiles = hasExternalStorageAccess()
        val shizukuAvailable = ShizukuBackend.isAvailable()
        val shizukuGranted = shizukuAvailable && ShizukuBackend.hasPermission()
        val currentSafUri = safTreeUri
        val safGranted = SafBackend.isTreeAccessible(context, currentSafUri)
        val selectedMode = accessMode
        val activeMode = resolveEffectiveMode(isRootGranted, shizukuGranted, safGranted, currentPath)

        val accessible = try {
            when (activeMode) {
                StorageAccessMode.ROOT -> if (isRootGranted) {
                    val suDir = SuFile(currentPath)
                    suDir.exists() && suDir.isDirectory
                } else false
                StorageAccessMode.SHIZUKU_RUN_AS ->
                    shizukuGranted && ShizukuBackend.isDirectory(currentPath, useRunAs = true)
                StorageAccessMode.SHIZUKU_SHELL ->
                    shizukuGranted && ShizukuBackend.isDirectory(currentPath, useRunAs = false)
                StorageAccessMode.SAF -> safGranted
                StorageAccessMode.DIRECT_FILE -> {
                    val regularDir = File(currentPath)
                    regularDir.exists() && regularDir.isDirectory && regularDir.canRead()
                }
                StorageAccessMode.AUTO -> false
            }
        } catch (_: Throwable) {
            false
        }

        val reason = when {
            activeMode == StorageAccessMode.ROOT && !isRootGranted ->
                "Root access is not available for $currentPath. Switch to Shizuku, SAF, or Direct File in Settings."
            activeMode == StorageAccessMode.SHIZUKU_RUN_AS && !shizukuAvailable ->
                "Shizuku service is not running. Start Shizuku to use run-as mode."
            activeMode == StorageAccessMode.SHIZUKU_RUN_AS && !shizukuGranted ->
                "Grant Shizuku permission in Settings to try run-as on $currentPath."
            activeMode == StorageAccessMode.SHIZUKU_RUN_AS && !accessible ->
                "run-as cannot access $currentPath. Note: /data/data only works without root if the target app is debuggable."
            activeMode == StorageAccessMode.SHIZUKU_SHELL && !shizukuAvailable ->
                "Shizuku service is not running. Start Shizuku to access Android/data or shared storage."
            activeMode == StorageAccessMode.SHIZUKU_SHELL && !shizukuGranted ->
                "Grant Shizuku permission in Settings."
            activeMode == StorageAccessMode.SHIZUKU_SHELL && !accessible ->
                "Shizuku shell cannot read $currentPath (expected Android/data or shared path)."
            activeMode == StorageAccessMode.SAF && !safGranted ->
                "No SAF folder selected. Pick the games/com.mojang folder in Settings."
            activeMode == StorageAccessMode.DIRECT_FILE && requiresRoot ->
                "Direct File mode cannot read /data/data without root. Use a shared path or switch mode."
            activeMode == StorageAccessMode.DIRECT_FILE && !hasAllFiles ->
                "All Files Access permission is required to read shared storage ($currentPath)."
            !accessible ->
                "Target Mojang directory not found or unreadable: $currentPath"
            else -> null
        }

        return StorageAccessState(
            selectedMode = selectedMode,
            activeMode = activeMode,
            isRootGranted = isRootGranted,
            isShizukuAvailable = shizukuAvailable,
            isShizukuGranted = shizukuGranted,
            isSafGranted = safGranted,
            safTreeUri = currentSafUri,
            hasAllFilesAccess = hasAllFiles,
            requiresRoot = requiresRoot,
            isBasePathAccessible = accessible,
            statusReason = reason
        )
    }
}
