package com.bedrock.addonsmanager.ui.viewmodel

import android.app.Application
import android.net.Uri
import android.util.Log
import androidx.compose.runtime.Immutable
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.bedrock.addonsmanager.data.model.*
import com.bedrock.addonsmanager.data.source.ContentArchive
import com.bedrock.addonsmanager.data.source.ModRepository
import com.bedrock.addonsmanager.data.source.ShizukuBackend
import com.bedrock.addonsmanager.data.source.StorageAccessMode
import com.bedrock.addonsmanager.data.source.StorageAccessState
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

@Immutable
data class UiState(
    val isRootGranted: Boolean = false,
    val storageAccess: StorageAccessState = StorageAccessState(),
    val isLoadingWorlds: Boolean = false,
    val isLoadingMods: Boolean = false,
    val isSaving: Boolean = false,
    val isImporting: Boolean = false,
    val worlds: List<MinecraftWorld> = emptyList(),
    val selectedWorld: MinecraftWorld? = null,
    val resourcePacks: List<ModPack> = emptyList(),
    val behaviorPacks: List<ModPack> = emptyList(),
    val skinPacks: List<ModPack> = emptyList(),
    // Tracks selected packs by uniqueKey ("${packType.name}:$folderName")
    val selectedPackKeys: Set<String> = emptySet(),
    val userMessage: String? = null,
    val retryMessageAction: (() -> Unit)? = null,
    val currentBasePath: String = "",
    val sortOrder: SortOrder = SortOrder.NEWEST_FIRST,
    val worldSortOrder: SortOrder = SortOrder.NEWEST_FIRST,
    val packTypeFilter: PackTypeFilter = PackTypeFilter.ALL
) {
    // Precomputed on construction (zero list allocations on read inside Composables)
    val totalPackCount: Int = resourcePacks.size + behaviorPacks.size + skinPacks.size
    val activeCountTotal: Int = resourcePacks.count { it.isActive } + behaviorPacks.count { it.isActive }
}

@OptIn(FlowPreview::class)
class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = ModRepository(application)

    private val exceptionHandler = CoroutineExceptionHandler { _, throwable ->
        if (throwable is CancellationException) return@CoroutineExceptionHandler
        Log.e("MainViewModel", "Unhandled coroutine error", throwable)
        _uiState.update {
            it.copy(
                isLoadingWorlds = false,
                isLoadingMods = false,
                isSaving = false,
                isImporting = false,
                userMessage = "Unexpected error: ${throwable.localizedMessage ?: "Unknown error"}"
            )
        }
    }

    private val _uiState = MutableStateFlow(
        UiState(currentBasePath = repository.storagePaths.basePath)
    )
    val uiState: StateFlow<UiState> = _uiState.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _worldSearchQuery = MutableStateFlow("")
    val worldSearchQuery: StateFlow<String> = _worldSearchQuery.asStateFlow()

    val filteredWorlds: StateFlow<List<MinecraftWorld>> = combine(
        _worldSearchQuery.debounce(150L),
        _uiState.map { it.worlds }.distinctUntilChanged(),
        _uiState.map { it.worldSortOrder }.distinctUntilChanged()
    ) { query, worlds, sortOrder ->
        val filtered = if (query.isBlank()) {
            worlds
        } else {
            val q = query.trim().lowercase()
            worlds.filter { world ->
                world.name.lowercase().contains(q) ||
                    world.folderName.lowercase().contains(q)
            }
        }
        filtered.sortWorlds(sortOrder)
    }.flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val filteredPacks: StateFlow<List<ModPack>> = combine(
        _searchQuery.debounce(150L),
        _uiState.map { it.resourcePacks }.distinctUntilChanged(),
        _uiState.map { it.behaviorPacks }.distinctUntilChanged(),
        _uiState.map { it.skinPacks }.distinctUntilChanged(),
        _uiState.map { it.packTypeFilter }.distinctUntilChanged(),
        _uiState.map { it.sortOrder }.distinctUntilChanged()
    ) { values ->
        val query = values[0] as String
        @Suppress("UNCHECKED_CAST")
        val resPacks = values[1] as List<ModPack>
        @Suppress("UNCHECKED_CAST")
        val behPacks = values[2] as List<ModPack>
        @Suppress("UNCHECKED_CAST")
        val skinPacks = values[3] as List<ModPack>
        val filter = values[4] as PackTypeFilter
        val sortOrder = values[5] as SortOrder

        val packs = when (filter) {
            PackTypeFilter.ALL -> resPacks + behPacks + skinPacks
            PackTypeFilter.RESOURCE -> resPacks
            PackTypeFilter.BEHAVIOR -> behPacks
            PackTypeFilter.SKIN -> skinPacks
            PackTypeFilter.WORLDS -> emptyList()
        }

        val filtered = if (query.isBlank()) {
            packs
        } else {
            val q = query.trim().lowercase()
            packs.filter { pack ->
                pack.name.lowercase().contains(q) ||
                    pack.description.lowercase().contains(q) ||
                    pack.uuid.lowercase().contains(q) ||
                    pack.folderName.lowercase().contains(q) ||
                    pack.authors.any { it.lowercase().contains(q) }
            }
        }
        filtered.sortPacks(sortOrder)
    }.flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    init {
        refreshWorldsAndLocalPacks()
    }

    fun refreshWorldsAndLocalPacks(forceRefresh: Boolean = false) {
        if (forceRefresh) {
            repository.invalidateCache()
        }
        refreshWorlds(forceRefresh = forceRefresh)
        val world = _uiState.value.selectedWorld
        if (world != null) {
            loadPacksForWorld(world, forceRefresh = forceRefresh)
        } else {
            loadAllLocalPacks(forceRefresh = forceRefresh)
        }
    }

    fun refreshWorlds(forceRefresh: Boolean = false) {
        viewModelScope.launch(exceptionHandler) {
            _uiState.update { it.copy(isLoadingWorlds = true) }
            val accessState = repository.evaluateStorageAccess()
            _uiState.update {
                it.copy(
                    isRootGranted = accessState.isRootGranted,
                    storageAccess = accessState,
                    currentBasePath = repository.storagePaths.basePath
                )
            }

            val worldsResult = repository.loadWorlds(forceRefresh = forceRefresh)
            worldsResult.fold(
                onSuccess = { worlds ->
                    _uiState.update { state ->
                        // Keep selectedWorld synced if it still exists
                        val updatedSelected = state.selectedWorld?.let { prev ->
                            worlds.find { it.worldPath == prev.worldPath }
                        }
                        state.copy(
                            worlds = worlds,
                            selectedWorld = updatedSelected,
                            isLoadingWorlds = false
                        )
                    }
                },
                onFailure = { error ->
                    _uiState.update {
                        it.copy(
                            isLoadingWorlds = false,
                            userMessage = "Failed to load worlds: ${error.localizedMessage}",
                            retryMessageAction = { refreshWorlds() }
                        )
                    }
                }
            )
        }
    }

    fun selectWorld(world: MinecraftWorld?) {
        _uiState.update {
            it.copy(
                selectedWorld = world,
                selectedPackKeys = emptySet(),
                packTypeFilter = if (world != null && it.packTypeFilter == PackTypeFilter.WORLDS) {
                    PackTypeFilter.ALL
                } else {
                    it.packTypeFilter
                }
            )
        }
        _searchQuery.value = ""
        if (world != null) {
            loadPacksForWorld(world)
        } else {
            loadAllLocalPacks()
        }
    }

    fun refreshCurrentAddons(forceRefresh: Boolean = false) {
        val world = _uiState.value.selectedWorld
        if (world != null) {
            loadPacksForWorld(world, forceRefresh = forceRefresh)
        } else {
            loadAllLocalPacks(forceRefresh = forceRefresh)
        }
    }

    fun loadAllLocalPacks(forceRefresh: Boolean = false) {
        viewModelScope.launch(exceptionHandler) {
            _uiState.update { it.copy(isLoadingMods = true) }
            try {
                val accessState = repository.evaluateStorageAccess()
                val (resResult, behResult, skinResult) = repository.loadAllLocalPacks(forceRefresh = forceRefresh)
                _uiState.update {
                    it.copy(
                        isRootGranted = accessState.isRootGranted,
                        storageAccess = accessState,
                        resourcePacks = resResult.getOrDefault(emptyList()),
                        behaviorPacks = behResult.getOrDefault(emptyList()),
                        skinPacks = skinResult.getOrDefault(emptyList()),
                        isLoadingMods = false
                    )
                }
            } finally {
                _uiState.update { it.copy(isLoadingMods = false) }
            }
        }
    }

    fun loadPacksForWorld(world: MinecraftWorld, forceRefresh: Boolean = false) {
        viewModelScope.launch(exceptionHandler) {
            _uiState.update { it.copy(isLoadingMods = true) }
            try {
                val accessState = repository.evaluateStorageAccess()
                val (activeResources, activeBehaviors) = coroutineScope {
                    val resources = async { repository.loadActivePackEntries(world.worldPath, PackType.RESOURCE) }
                    val behaviors = async { repository.loadActivePackEntries(world.worldPath, PackType.BEHAVIOR) }
                    resources.await() to behaviors.await()
                }

                val activeResourceUuids = activeResources.map { it.packId }.toSet()
                val activeBehaviorUuids = activeBehaviors.map { it.packId }.toSet()

                val (resResult, behResult, skinResult) = repository.loadAllLocalPacks(
                    activeResourceUuids = activeResourceUuids,
                    activeBehaviorUuids = activeBehaviorUuids,
                    forceRefresh = forceRefresh
                )

                val firstError = resResult.exceptionOrNull() ?: behResult.exceptionOrNull()
                _uiState.update {
                    it.copy(
                        isRootGranted = accessState.isRootGranted,
                        storageAccess = accessState,
                        resourcePacks = resResult.getOrDefault(emptyList()),
                        behaviorPacks = behResult.getOrDefault(emptyList()),
                        skinPacks = skinResult.getOrDefault(emptyList()),
                        isLoadingMods = false,
                        userMessage = if (firstError != null) {
                            "Failed to scan some packs: ${firstError.localizedMessage}"
                        } else null,
                        retryMessageAction = if (firstError != null) {
                            { loadPacksForWorld(world) }
                        } else null
                    )
                }
            } finally {
                _uiState.update { it.copy(isLoadingMods = false) }
            }
        }
    }

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun setWorldSearchQuery(query: String) {
        _worldSearchQuery.value = query
    }

    fun setSortOrder(order: SortOrder) {
        _uiState.update { it.copy(sortOrder = order) }
    }

    fun setWorldSortOrder(order: SortOrder) {
        _uiState.update { it.copy(worldSortOrder = order) }
    }

    fun setPackTypeFilter(filter: PackTypeFilter) {
        _uiState.update { it.copy(packTypeFilter = filter, selectedPackKeys = emptySet()) }
    }

    fun togglePackSelection(uniqueKey: String) {
        _uiState.update { state ->
            val newSet = state.selectedPackKeys.toMutableSet()
            if (!newSet.add(uniqueKey)) {
                newSet.remove(uniqueKey)
            }
            state.copy(selectedPackKeys = newSet)
        }
    }

    fun selectAllVisible() {
        val visibleKeys = filteredPacks.value.map { it.uniqueKey }
        _uiState.update { state ->
            state.copy(selectedPackKeys = state.selectedPackKeys + visibleKeys)
        }
    }

    fun clearSelection() {
        _uiState.update { it.copy(selectedPackKeys = emptySet()) }
    }

    fun selectedPacks(): List<ModPack> {
        val state = _uiState.value
        val keys = state.selectedPackKeys
        if (keys.isEmpty()) return emptyList()
        return buildList {
            state.resourcePacks.forEach { if (keys.contains(it.uniqueKey)) add(it) }
            state.behaviorPacks.forEach { if (keys.contains(it.uniqueKey)) add(it) }
            state.skinPacks.forEach { if (keys.contains(it.uniqueKey)) add(it) }
        }
    }

    fun togglePackActive(pack: ModPack) {
        val world = _uiState.value.selectedWorld ?: return
        if (pack.packType == PackType.SKIN) return
        viewModelScope.launch(exceptionHandler) {
            _uiState.update { it.copy(isSaving = true) }
            val willBeActive = !pack.isActive
            val activateList = if (willBeActive) listOf(pack) else emptyList()
            val deactivateList = if (!willBeActive) listOf(pack) else emptyList()

            val result = repository.updateWorldPacks(
                worldFolderPath = world.worldPath,
                type = pack.packType,
                packsToActivate = activateList,
                packsToDeactivate = deactivateList
            )

            result.fold(
                onSuccess = {
                    updatePackActiveState(pack.packType, setOf(pack.folderName), willBeActive)
                    val actionName = if (willBeActive) "Activated" else "Deactivated"
                    _uiState.update {
                        it.copy(
                            isSaving = false,
                            userMessage = "$actionName \"${pack.name}\""
                        )
                    }
                    refreshWorlds()
                },
                onFailure = { error ->
                    _uiState.update {
                        it.copy(
                            isSaving = false,
                            userMessage = "Error updating pack: ${error.localizedMessage}",
                            retryMessageAction = { togglePackActive(pack) }
                        )
                    }
                }
            )
        }
    }

    fun batchActivateSelected() {
        applyBatchAction(activate = true)
    }

    fun batchDeactivateSelected() {
        applyBatchAction(activate = false)
    }

    private fun applyBatchAction(activate: Boolean) {
        val world = _uiState.value.selectedWorld ?: return
        val targets = selectedPacks().filter { it.packType != PackType.SKIN }
        if (targets.isEmpty()) return

        viewModelScope.launch(exceptionHandler) {
            _uiState.update { it.copy(isSaving = true) }
            val resTargets = targets.filter { it.packType == PackType.RESOURCE }
            val behTargets = targets.filter { it.packType == PackType.BEHAVIOR }

            val results = coroutineScope {
                listOfNotNull(
                    resTargets.takeIf { it.isNotEmpty() }?.let { list ->
                        async {
                            repository.updateWorldPacks(
                                worldFolderPath = world.worldPath,
                                type = PackType.RESOURCE,
                                packsToActivate = if (activate) list else emptyList(),
                                packsToDeactivate = if (!activate) list else emptyList()
                            )
                        }
                    },
                    behTargets.takeIf { it.isNotEmpty() }?.let { list ->
                        async {
                            repository.updateWorldPacks(
                                worldFolderPath = world.worldPath,
                                type = PackType.BEHAVIOR,
                                packsToActivate = if (activate) list else emptyList(),
                                packsToDeactivate = if (!activate) list else emptyList()
                            )
                        }
                    }
                ).awaitAll()
            }

            val failure = results.firstOrNull { it.isFailure }?.exceptionOrNull()
            if (failure == null) {
                if (resTargets.isNotEmpty()) {
                    updatePackActiveState(PackType.RESOURCE, resTargets.map { it.folderName }.toSet(), activate)
                }
                if (behTargets.isNotEmpty()) {
                    updatePackActiveState(PackType.BEHAVIOR, behTargets.map { it.folderName }.toSet(), activate)
                }
                val action = if (activate) "Activated" else "Deactivated"
                _uiState.update {
                    it.copy(
                        isSaving = false,
                        selectedPackKeys = emptySet(),
                        userMessage = "$action ${targets.size} ${if (targets.size == 1) "pack" else "packs"} in ${world.name}"
                    )
                }
                refreshWorlds()
            } else {
                _uiState.update {
                    it.copy(
                        isSaving = false,
                        userMessage = "Batch operation failed: ${failure.localizedMessage}",
                        retryMessageAction = { applyBatchAction(activate) }
                    )
                }
            }
        }
    }

    fun deletePack(pack: ModPack) {
        deletePacks(listOf(pack))
    }

    fun batchDeleteSelected() {
        val targets = selectedPacks()
        if (targets.isNotEmpty()) {
            deletePacks(targets)
        }
    }

    private fun deletePacks(targets: List<ModPack>) {
        viewModelScope.launch(exceptionHandler) {
            _uiState.update { it.copy(isSaving = true) }
            val result = repository.deleteModPacks(targets)
            result.fold(
                onSuccess = {
                    val deletedKeys = targets.map { it.uniqueKey }.toSet()
                    _uiState.update { state ->
                        state.copy(
                            resourcePacks = state.resourcePacks.filterNot { deletedKeys.contains(it.uniqueKey) },
                            behaviorPacks = state.behaviorPacks.filterNot { deletedKeys.contains(it.uniqueKey) },
                            skinPacks = state.skinPacks.filterNot { deletedKeys.contains(it.uniqueKey) },
                            selectedPackKeys = state.selectedPackKeys - deletedKeys,
                            isSaving = false,
                            userMessage = if (targets.size == 1) {
                                "Deleted \"${targets.first().name}\""
                            } else {
                                "Deleted ${targets.size} addons"
                            }
                        )
                    }
                    refreshWorlds()
                },
                onFailure = { error ->
                    _uiState.update {
                        it.copy(
                            isSaving = false,
                            userMessage = "Failed to delete: ${error.localizedMessage}",
                            retryMessageAction = { deletePacks(targets) }
                        )
                    }
                }
            )
        }
    }

    fun exportSelectedPacks(outputUri: Uri) {
        val targets = selectedPacks()
        if (targets.isEmpty()) return
        viewModelScope.launch(exceptionHandler) {
            _uiState.update { it.copy(isSaving = true) }
            val result = repository.exportPacksToUri(targets, outputUri)
            result.fold(
                onSuccess = {
                    _uiState.update {
                        it.copy(
                            isSaving = false,
                            selectedPackKeys = emptySet(),
                            userMessage = "Exported ${targets.size} ${if (targets.size == 1) "addon" else "addons"}"
                        )
                    }
                },
                onFailure = { error ->
                    _uiState.update {
                        it.copy(
                            isSaving = false,
                            userMessage = "Export failed: ${error.localizedMessage}"
                        )
                    }
                }
            )
        }
    }

    fun importAddonUri(uri: Uri) {
        viewModelScope.launch(exceptionHandler) {
            _uiState.update { it.copy(isImporting = true) }
            val paths = repository.storagePaths
            val result = ContentArchive.importUri(
                context = getApplication(),
                uri = uri,
                worldsDir = paths.worldsDir,
                resourcePacksDir = paths.resourcePacksDir,
                behaviorPacksDir = paths.behaviorPacksDir,
                skinPacksDir = paths.skinPacksDir
            )
            val total = result.total()
            val message = if (total > 0) {
                buildString {
                    append("Imported ")
                    val parts = buildList {
                        if (result.resourcePacks > 0) add("${result.resourcePacks} RP")
                        if (result.behaviorPacks > 0) add("${result.behaviorPacks} BP")
                        if (result.skinPacks > 0) add("${result.skinPacks} SP")
                        if (result.worlds > 0) add("${result.worlds} ${if (result.worlds == 1) "World" else "Worlds"}")
                    }
                    append(parts.joinToString(", "))
                }
            } else {
                result.warnings.firstOrNull() ?: "No valid Bedrock packs or worlds found in archive"
            }
            _uiState.update {
                it.copy(
                    isImporting = false,
                    userMessage = message
                )
            }
            refreshWorldsAndLocalPacks(forceRefresh = true)
        }
    }

    private fun updatePackActiveState(type: PackType, targetFolderNames: Set<String>, active: Boolean) {
        _uiState.update { state ->
            when (type) {
                PackType.RESOURCE -> state.copy(
                    resourcePacks = state.resourcePacks.map { pack ->
                        if (targetFolderNames.contains(pack.folderName)) pack.copy(isActive = active) else pack
                    }
                )
                PackType.BEHAVIOR -> state.copy(
                    behaviorPacks = state.behaviorPacks.map { pack ->
                        if (targetFolderNames.contains(pack.folderName)) pack.copy(isActive = active) else pack
                    }
                )
                PackType.SKIN -> state
            }
        }
    }

    fun setCustomBasePath(newPath: String) {
        repository.storagePaths.basePath = newPath
        _uiState.update { it.copy(currentBasePath = repository.storagePaths.basePath) }
        refreshWorldsAndLocalPacks(forceRefresh = true)
    }

    fun resetBasePath() {
        repository.storagePaths.resetToDefault()
        _uiState.update { it.copy(currentBasePath = repository.storagePaths.basePath) }
        refreshWorldsAndLocalPacks(forceRefresh = true)
    }

    fun setStorageAccessMode(mode: StorageAccessMode) {
        repository.storagePaths.accessMode = mode
        refreshWorldsAndLocalPacks(forceRefresh = true)
    }

    fun setSafTreeUri(uri: Uri) {
        try {
            val flags = android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or
                android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            getApplication<Application>().contentResolver.takePersistableUriPermission(uri, flags)
        } catch (e: Exception) {
            Log.w("MainViewModel", "Failed to persist SAF permission", e)
        }
        repository.storagePaths.safTreeUri = uri.toString()
        refreshWorldsAndLocalPacks(forceRefresh = true)
    }

    fun clearSafTreeUri() {
        repository.storagePaths.safTreeUri = null
        refreshWorldsAndLocalPacks(forceRefresh = true)
    }

    fun requestShizukuPermission() {
        val requested = ShizukuBackend.requestPermission()
        if (!requested) {
            _uiState.update {
                it.copy(userMessage = "Shizuku is not running or permission cannot be requested right now.")
            }
        } else {
            refreshWorldsAndLocalPacks(forceRefresh = true)
        }
    }

    fun clearUserMessage() {
        _uiState.update { it.copy(userMessage = null, retryMessageAction = null) }
    }
}
