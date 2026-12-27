package com.bedrock.addonsmanager.ui.viewmodel

import com.bedrock.addonsmanager.data.model.ModPack

internal fun shouldShowInitialPackLoader(
    isLoading: Boolean,
    visiblePacks: List<ModPack>
): Boolean = isLoading && visiblePacks.isEmpty()
