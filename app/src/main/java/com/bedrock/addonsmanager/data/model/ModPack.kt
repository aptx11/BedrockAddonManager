package com.bedrock.addonsmanager.data.model

import androidx.compose.runtime.Immutable

@Immutable
data class ModPack(
    val folderName: String,
    val packType: PackType,
    val uuid: String,
    val name: String,
    val description: String,
    val version: List<Int>,
    val versionString: String,
    val authors: List<String> = emptyList(),
    val minEngineVersion: String? = null,
    val iconLocalPath: String? = null,
    val isSelected: Boolean = false,
    val isActive: Boolean = false,
    val lastModified: Long = 0L,
    val fileSize: Long = 0L,
    val hasDuplicateUuid: Boolean = false,
    val missingDependencies: List<String> = emptyList(),
    val isArchiveFile: Boolean = false
) {
    /** Stable key guaranteed unique across all pack types and directories. */
    val uniqueKey: String
        get() = "${packType.name}:$folderName"

    val formattedVersionArray: String
        get() = "[${version.joinToString(", ")}]"

    val displaySubtitle: String
        get() = buildString {
            append("v").append(versionString)
            if (authors.isNotEmpty()) {
                append(" • by ").append(authors.joinToString(", "))
            }
        }

    val formattedFileSize: String
        get() = formatByteSize(fileSize)

    val packTypeDisplayName: String
        get() = packType.singularName
}
