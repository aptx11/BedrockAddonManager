package com.bedrock.addonsmanager.data.model

enum class PackType(
    val dirName: String,
    val jsonFileName: String,
    val displayName: String,
    val singularName: String,
    val shortBadge: String
) {
    RESOURCE("resource_packs", "world_resource_packs.json", "Resource Packs", "Resource Pack", "RP"),
    BEHAVIOR("behavior_packs", "world_behavior_packs.json", "Behavior Packs", "Behavior Pack", "BP"),
    SKIN("skin_packs", "", "Skin Packs", "Skin Pack", "SP")
}

/**
 * Filter type for local content list
 */
enum class PackTypeFilter(val displayName: String) {
    ALL("All"),
    BEHAVIOR("Behavior Packs"),
    RESOURCE("Resource Packs"),
    SKIN("Skin Packs"),
    WORLDS("Worlds")
}

/**
 * Sort order for mod packs and worlds list
 */
enum class SortOrder(val label: String) {
    NAME_ASC("Name (A-Z)"),
    NAME_DESC("Name (Z-A)"),
    NEWEST_FIRST("Newest First"),
    OLDEST_FIRST("Oldest First"),
    ENABLED_FIRST("Enabled Mods First"),
    SIZE_DESC("Size (Largest)");

    companion object {
        fun fromOrdinal(value: Int): SortOrder = entries.getOrNull(value) ?: NAME_ASC
    }
}
