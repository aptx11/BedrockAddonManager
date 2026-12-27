package com.bedrock.addonsmanager

import com.bedrock.addonsmanager.data.model.ModPack
import com.bedrock.addonsmanager.data.model.PackType
import com.bedrock.addonsmanager.data.model.SortOrder
import com.bedrock.addonsmanager.data.model.sortPacks
import org.junit.Assert.assertEquals
import org.junit.Test

class ModPackSortingTest {
    private val packs = listOf(
        pack(folderName = "a-folder", name = "Zulu", modified = 100L),
        pack(folderName = "z-folder", name = "Alpha", modified = 300L),
        pack(folderName = "m-folder", name = "Mike", modified = 200L)
    )

    @Test
    fun newestAndOldestSortByModificationTimeNotFolderName() {
        assertEquals(
            listOf("z-folder", "m-folder", "a-folder"),
            packs.sortPacks(SortOrder.NEWEST_FIRST).map { it.folderName }
        )
        assertEquals(
            listOf("a-folder", "m-folder", "z-folder"),
            packs.sortPacks(SortOrder.OLDEST_FIRST).map { it.folderName }
        )
    }

    @Test
    fun enabledPacksSortBeforeInactivePacks() {
        val mixedPacks = listOf(
            pack(folderName = "a-inactive", name = "Alpha", modified = 10L),
            pack(folderName = "z-enabled", name = "Zulu", modified = 40L, isActive = true),
            pack(folderName = "m-enabled", name = "Mike", modified = 20L, isActive = true),
            pack(folderName = "b-inactive", name = "Beta", modified = 30L)
        )

        assertEquals(
            listOf("Mike", "Zulu", "Alpha", "Beta"),
            mixedPacks.sortPacks(SortOrder.ENABLED_FIRST).map { it.name }
        )
    }

    @Test
    fun nameSortsRemainAlphabetical() {
        assertEquals(
            listOf("Alpha", "Mike", "Zulu"),
            packs.sortPacks(SortOrder.NAME_ASC).map { it.name }
        )
        assertEquals(
            listOf("Zulu", "Mike", "Alpha"),
            packs.sortPacks(SortOrder.NAME_DESC).map { it.name }
        )
    }

    @Test
    fun sizeSortOrdersLargestFirst() {
        val sizedPacks = listOf(
            pack(folderName = "small", name = "Small", modified = 1L).copy(fileSize = 1024L),
            pack(folderName = "large", name = "Large", modified = 1L).copy(fileSize = 5_000_000L),
            pack(folderName = "medium", name = "Medium", modified = 1L).copy(fileSize = 50_000L)
        )
        assertEquals(
            listOf("large", "medium", "small"),
            sizedPacks.sortPacks(SortOrder.SIZE_DESC).map { it.folderName }
        )
    }

    private fun pack(
        folderName: String,
        name: String,
        modified: Long,
        isActive: Boolean = false
    ) = ModPack(
        folderName = folderName,
        packType = PackType.RESOURCE,
        uuid = "uuid-$folderName",
        name = name,
        description = "",
        version = listOf(1, 0, 0),
        versionString = "1.0.0",
        lastModified = modified,
        isActive = isActive
    )
}
