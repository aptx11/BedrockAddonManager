package com.bedrock.addonsmanager.data.model

import java.util.Locale

/** Sorts a pack list by the selected UI ordering. */
fun List<ModPack>.sortPacks(order: SortOrder): List<ModPack> = when (order) {
    SortOrder.NAME_ASC -> sortedBy { it.name.lowercase(Locale.ROOT) }
    SortOrder.NAME_DESC -> sortedByDescending { it.name.lowercase(Locale.ROOT) }
    SortOrder.NEWEST_FIRST -> sortedWith(
        compareByDescending<ModPack> { it.lastModified }
            .thenBy { it.name.lowercase(Locale.ROOT) }
    )
    SortOrder.OLDEST_FIRST -> sortedWith(
        compareBy<ModPack> { it.lastModified }
            .thenBy { it.name.lowercase(Locale.ROOT) }
    )
    SortOrder.ENABLED_FIRST -> sortedWith(
        compareByDescending<ModPack> { it.isActive }
            .thenBy { it.name.lowercase(Locale.ROOT) }
    )
    SortOrder.SIZE_DESC -> sortedWith(
        compareByDescending<ModPack> { it.fileSize }
            .thenBy { it.name.lowercase(Locale.ROOT) }
    )
}

/** Sorts a world list by the selected UI ordering. */
fun List<MinecraftWorld>.sortWorlds(order: SortOrder): List<MinecraftWorld> = when (order) {
    SortOrder.NAME_ASC -> sortedBy { it.name.lowercase(Locale.ROOT) }
    SortOrder.NAME_DESC -> sortedByDescending { it.name.lowercase(Locale.ROOT) }
    SortOrder.NEWEST_FIRST -> sortedWith(
        compareByDescending<MinecraftWorld> { it.lastModified }
            .thenBy { it.name.lowercase(Locale.ROOT) }
    )
    SortOrder.OLDEST_FIRST -> sortedWith(
        compareBy<MinecraftWorld> { it.lastModified }
            .thenBy { it.name.lowercase(Locale.ROOT) }
    )
    SortOrder.ENABLED_FIRST -> sortedWith(
        compareByDescending<MinecraftWorld> { it.totalActivePacksCount }
            .thenBy { it.name.lowercase(Locale.ROOT) }
    )
    SortOrder.SIZE_DESC -> sortedWith(
        compareByDescending<MinecraftWorld> { it.fileSize }
            .thenBy { it.name.lowercase(Locale.ROOT) }
    )
}
