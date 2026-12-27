package com.bedrock.addonsmanager.data.model

import androidx.compose.runtime.Immutable
import java.util.Locale

@Immutable
data class MinecraftWorld(
    val folderName: String,
    val worldPath: String,
    val name: String,
    val iconLocalPath: String? = null,
    val activeResourcePacks: List<WorldPackEntry> = emptyList(),
    val activeBehaviorPacks: List<WorldPackEntry> = emptyList(),
    val lastModified: Long = 0L,
    val fileSize: Long = 0L
) {
    val totalActivePacksCount: Int
        get() = activeResourcePacks.size + activeBehaviorPacks.size

    val formattedFileSize: String
        get() = formatByteSize(fileSize)
}

internal fun formatByteSize(bytes: Long): String = when {
    bytes >= 1_073_741_824L -> String.format(Locale.US, "%.1f GB", bytes / 1_073_741_824.0)
    bytes >= 1_048_576L -> String.format(Locale.US, "%.1f MB", bytes / 1_048_576.0)
    bytes >= 1_024L -> String.format(Locale.US, "%.1f KB", bytes / 1_024.0)
    else -> "$bytes B"
}
