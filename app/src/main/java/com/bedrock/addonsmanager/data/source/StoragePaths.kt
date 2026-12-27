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

@Immutable
data class StorageAccessState(
    val isRootGranted: Boolean = false,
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
    }

    var basePath: String
        get() = prefs.getString(KEY_BASE_PATH, DEFAULT_BASE_PATH) ?: DEFAULT_BASE_PATH
        set(value) {
            val cleaned = value.trim().trimEnd('/').ifBlank { DEFAULT_BASE_PATH }
            prefs.edit().putString(KEY_BASE_PATH, cleaned).apply()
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

    fun evaluateAccessState(isRootGranted: Boolean): StorageAccessState {
        val currentPath = basePath
        val requiresRoot = currentPath.startsWith("/data/")
        val hasAllFiles = hasExternalStorageAccess()

        val accessible = try {
            if (isRootGranted) {
                val suDir = SuFile(currentPath)
                suDir.exists() && suDir.isDirectory
            } else {
                val regularDir = File(currentPath)
                regularDir.exists() && regularDir.isDirectory && regularDir.canRead()
            }
        } catch (_: Throwable) {
            false
        }

        val reason = when {
            requiresRoot && !isRootGranted ->
                "Root access is required to read protected launcher directory ($currentPath)."
            !requiresRoot && !hasAllFiles && !isRootGranted ->
                "All Files Access permission is required to read shared storage ($currentPath)."
            !accessible ->
                "Target Mojang directory not found or unreadable: $currentPath"
            else -> null
        }

        return StorageAccessState(
            isRootGranted = isRootGranted,
            hasAllFilesAccess = hasAllFiles,
            requiresRoot = requiresRoot,
            isBasePathAccessible = accessible,
            statusReason = reason
        )
    }
}
