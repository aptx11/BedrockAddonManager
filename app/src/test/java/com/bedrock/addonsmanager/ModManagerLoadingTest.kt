package com.bedrock.addonsmanager

import com.bedrock.addonsmanager.data.model.ModPack
import com.bedrock.addonsmanager.data.model.PackType
import com.bedrock.addonsmanager.ui.viewmodel.shouldShowInitialPackLoader
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ModManagerLoadingTest {
    private val pack = ModPack(
        folderName = "example",
        packType = PackType.RESOURCE,
        uuid = "example-uuid",
        name = "Example Pack",
        description = "",
        version = listOf(1, 0, 0),
        versionString = "1.0.0"
    )

    @Test
    fun loaderDisappearsAsSoonAsVisiblePacksArrive() {
        assertTrue(shouldShowInitialPackLoader(isLoading = true, visiblePacks = emptyList()))
        assertFalse(shouldShowInitialPackLoader(isLoading = true, visiblePacks = listOf(pack)))
        assertFalse(shouldShowInitialPackLoader(isLoading = false, visiblePacks = emptyList()))
    }
}
