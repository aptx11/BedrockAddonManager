package com.bedrock.addonsmanager.core.curseforge.model

import androidx.compose.runtime.Immutable
import com.google.gson.annotations.SerializedName

@Immutable
data class ContentFile(
    @SerializedName("id") val id: Int,
    @SerializedName("modId") val modId: Int,
    @SerializedName("displayName") val displayName: String?,
    @SerializedName("fileName") val fileName: String?,
    @SerializedName("hashes") val hashes: List<FileHash>? = null,
    @SerializedName("fileDate") val fileDate: String?,
    @SerializedName("downloadUrl") val downloadUrl: String?,
    @SerializedName("gameVersions") val gameVersions: List<String>? = null,
    @SerializedName("dependencies") val dependencies: List<FileDependency>? = null,
    @SerializedName("modules") val modules: List<FileModule>? = null,
    @SerializedName("fileLength") val fileLength: Long = 0,
    @SerializedName("fileSizeOnDisk") val fileSizeOnDisk: Long = 0
) {
    val fileSize: Long
        get() = if (fileLength > 0) fileLength else fileSizeOnDisk

    val formattedFileSize: String
        get() = formatFileSize(fileSize)

    val hashesSafe: List<FileHash>
        get() = hashes.orEmpty()
    val gameVersionsSafe: List<String>
        get() = gameVersions.orEmpty()
    val dependenciesSafe: List<FileDependency>
        get() = dependencies.orEmpty()
    val modulesSafe: List<FileModule>
        get() = modules.orEmpty()
}

data class FileHash(
    @SerializedName("value") val value: String,
    @SerializedName("algo") val algo: Int
)

data class FileDependency(
    @SerializedName("modId") val modId: Int
)

data class FileModule(
    @SerializedName("name") val name: String?,
    @SerializedName("fingerprint") val fingerprint: Long
)

private fun formatFileSize(size: Long): String {
    return when {
        size >= 1_073_741_824 -> String.format(java.util.Locale.US, "%.1f GB", size / 1_073_741_824.0)
        size >= 1_048_576 -> String.format(java.util.Locale.US, "%.1f MB", size / 1_048_576.0)
        size >= 1_024 -> String.format(java.util.Locale.US, "%.1f KB", size / 1_024.0)
        else -> "$size B"
    }
}