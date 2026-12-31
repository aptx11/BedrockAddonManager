package com.bedrock.addonsmanager.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.bedrock.addonsmanager.R
import com.bedrock.addonsmanager.data.model.MinecraftWorld
import com.bedrock.addonsmanager.data.model.ModPack
import com.bedrock.addonsmanager.data.model.PackType
import com.bedrock.addonsmanager.data.model.PackTypeFilter
import com.bedrock.addonsmanager.data.model.SortOrder
import com.bedrock.addonsmanager.data.source.StorageAccessState
import com.bedrock.addonsmanager.ui.components.glassNavContentClearance
import com.bedrock.addonsmanager.ui.components.AppEmptyState
import com.bedrock.addonsmanager.ui.components.AppLoadingOverlay
import com.bedrock.addonsmanager.ui.components.AppSearchBar
import com.bedrock.addonsmanager.ui.components.AppSortMenuButton
import com.bedrock.addonsmanager.ui.components.ScrollToTopButton
import com.bedrock.addonsmanager.ui.components.ShimmerBox
import com.bedrock.addonsmanager.ui.components.StatusBadge
import com.bedrock.addonsmanager.ui.components.StorageAccessWarningBanner
import com.bedrock.addonsmanager.ui.components.rememberShimmerBrush
import com.bedrock.addonsmanager.ui.theme.*
import com.bedrock.addonsmanager.ui.viewmodel.MainViewModel
import com.bedrock.addonsmanager.ui.viewmodel.shouldShowInitialPackLoader
import java.io.File
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ModManagerScreen(
    world: MinecraftWorld?,
    viewModel: MainViewModel,
    isLoadingMods: Boolean,
    isSaving: Boolean,
    isImporting: Boolean,
    storageAccess: StorageAccessState,
    resourcePackCount: Int,
    behaviorPackCount: Int,
    skinPackCount: Int,
    worldCount: Int,
    totalPackCount: Int,
    activeCountTotal: Int,
    selectedPackKeys: Set<String>,
    sortOrder: SortOrder,
    packTypeFilter: PackTypeFilter,
    onBackToWorlds: () -> Unit,
    onOpenWorld: (MinecraftWorld) -> Unit,
    onBrowseCurseForge: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val filteredPacks by viewModel.filteredPacks.collectAsStateWithLifecycle()
    val filteredWorlds by viewModel.filteredWorlds.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val hapticFeedback = LocalHapticFeedback.current
    val context = LocalContext.current

    var packToDelete by remember { mutableStateOf<ModPack?>(null) }
    var showBatchDeleteConfirm by remember { mutableStateOf(false) }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        uri?.let { viewModel.importAddonUri(it) }
    }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/zip")
    ) { uri: Uri? ->
        uri?.let { viewModel.exportSelectedPacks(it) }
    }

    val isSelectionMode = selectedPackKeys.isNotEmpty()
    val isWorldsFilter = world == null && packTypeFilter == PackTypeFilter.WORLDS
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()
    val useGlassNavBar = LocalGlassNavBar.current
    val packsListState = rememberLazyListState()
    val worldsListState = rememberLazyListState()
    val coroutineScope = rememberCoroutineScope()
    val showScrollTop by remember(isWorldsFilter) {
        derivedStateOf {
            if (isWorldsFilter) worldsListState.firstVisibleItemIndex > 1
            else packsListState.firstVisibleItemIndex > 1
        }
    }

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surface)
            ) {
                TopAppBar(
                    scrollBehavior = scrollBehavior,
                    title = {
                        Column {
                            Text(
                                text = world?.name ?: stringResource(R.string.addons_title_local),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = if (world != null) {
                                    stringResource(R.string.addons_subtitle_world, activeCountTotal, totalPackCount)
                                } else {
                                    stringResource(R.string.addons_subtitle_local, totalPackCount, worldCount)
                                },
                                style = MaterialTheme.typography.bodySmall.tabular(),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    },
                    navigationIcon = {
                        if (world != null) {
                            IconButton(onClick = onBackToWorlds) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = stringResource(R.string.cd_back_to_worlds),
                                    tint = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    },
                    actions = {
                        if (world != null) {
                            TextButton(
                                onClick = { viewModel.selectWorld(null) },
                                contentPadding = PaddingValues(horizontal = AppSpacing.sm)
                            ) {
                                Text(
                                    text = stringResource(R.string.action_all_addons),
                                    style = MaterialTheme.typography.labelMedium
                                )
                            }
                        }

                        IconButton(onClick = { importLauncher.launch(arrayOf("*/*")) }) {
                            Icon(
                                imageVector = Icons.Default.FileOpen,
                                contentDescription = stringResource(R.string.cd_import_addon),
                                tint = MaterialTheme.colorScheme.onSurface
                            )
                        }

                        AppSortMenuButton(
                            options = SortOrder.entries,
                            selectedOption = sortOrder,
                            optionLabel = { it.label },
                            onOptionSelected = { viewModel.setSortOrder(it) },
                            contentDescription = stringResource(R.string.cd_sort_mods)
                        )
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface,
                        scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer
                    )
                )

                AppSearchBar(
                    query = searchQuery,
                    onQueryChange = { viewModel.setSearchQuery(it) },
                    placeholder = stringResource(R.string.addons_search_hint),
                    modifier = Modifier.padding(horizontal = AppSpacing.lg, vertical = AppSpacing.xs)
                )

                val availableFilters = remember(world) {
                    if (world != null) {
                        listOf(
                            PackTypeFilter.ALL,
                            PackTypeFilter.RESOURCE,
                            PackTypeFilter.BEHAVIOR,
                            PackTypeFilter.SKIN
                        )
                    } else {
                        PackTypeFilter.entries
                    }
                }
                FilterChipGroup(
                    filters = availableFilters,
                    totalPackCount = totalPackCount,
                    resourcePackCount = resourcePackCount,
                    behaviorPackCount = behaviorPackCount,
                    skinPackCount = skinPackCount,
                    worldCount = worldCount,
                    currentFilter = packTypeFilter,
                    onFilterChange = { viewModel.setPackTypeFilter(it) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = AppSpacing.lg, vertical = 6.dp)
                )

                if (!isWorldsFilter) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = AppSpacing.lg, vertical = AppSpacing.xxs),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        val count = filteredPacks.size
                        Text(
                            text = pluralStringResource(R.plurals.addons_shown_count, count, count),
                            style = MaterialTheme.typography.labelMedium.tabular(),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Row(horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
                            if (filteredPacks.isNotEmpty()) {
                                val allVisibleSelected = remember(filteredPacks, selectedPackKeys) {
                                    filteredPacks.all { selectedPackKeys.contains(it.uniqueKey) }
                                }
                                TextButton(
                                    onClick = {
                                        hapticFeedback.performHapticFeedback(HapticFeedbackType.LongPress)
                                        if (allVisibleSelected) viewModel.clearSelection() else viewModel.selectAllVisible()
                                    },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp)
                                ) {
                                    Text(
                                        text = stringResource(
                                            if (allVisibleSelected) R.string.action_deselect_all else R.string.action_select_all
                                        ),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }

                            AnimatedVisibility(visible = isSelectionMode) {
                                TextButton(
                                    onClick = { viewModel.clearSelection() },
                                    contentPadding = PaddingValues(horizontal = AppSpacing.sm, vertical = 2.dp)
                                ) {
                                    Text(
                                        text = stringResource(R.string.action_clear_count, selectedPackKeys.size),
                                        style = MaterialTheme.typography.labelMedium.tabular(),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }

                if (LocalIsAmoledBlack.current) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
                }
            }
        },
        containerColor = MaterialTheme.colorScheme.background
    ) { paddingValues ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
        ) {
            PullToRefreshBox(
                isRefreshing = isLoadingMods && (filteredPacks.isNotEmpty() || filteredWorlds.isNotEmpty()),
                onRefresh = {
                    viewModel.refreshCurrentAddons(forceRefresh = true)
                    viewModel.refreshWorlds(forceRefresh = true)
                },
                modifier = Modifier.fillMaxSize()
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    if (storageAccess.statusReason != null && !isLoadingMods) {
                        StorageAccessWarningBanner(
                            storageAccess = storageAccess,
                            onRetry = { viewModel.refreshWorldsAndLocalPacks(forceRefresh = true) },
                            onOpenSettings = onOpenSettings,
                            context = context,
                            modifier = Modifier.padding(horizontal = AppSpacing.lg, vertical = 6.dp)
                        )
                    }

                    when {
                        isWorldsFilter -> {
                            val matchingWorlds = remember(filteredWorlds, searchQuery) {
                                if (searchQuery.isBlank()) filteredWorlds
                                else filteredWorlds.filter {
                                    it.name.contains(searchQuery, ignoreCase = true) ||
                                        it.folderName.contains(searchQuery, ignoreCase = true)
                                }
                            }
                            if (matchingWorlds.isEmpty()) {
                                AddonsEmptyState(
                                    title = stringResource(R.string.addons_empty_worlds_title),
                                    subtitle = stringResource(R.string.addons_empty_worlds_subtitle),
                                    hasSearch = searchQuery.isNotBlank(),
                                    onClearSearch = { viewModel.setSearchQuery("") },
                                    onImport = { importLauncher.launch(arrayOf("*/*")) },
                                    onBrowseCurseForge = onBrowseCurseForge
                                )
                            } else {
                                LazyColumn(
                                    state = worldsListState,
                                    contentPadding = PaddingValues(
                                        start = AppSpacing.lg,
                                        end = AppSpacing.lg,
                                        top = AppSpacing.lg,
                                        bottom = glassNavContentClearance()
                                    ),
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.fillMaxSize()
                                ) {
                                    items(
                                        items = matchingWorlds,
                                        key = { it.worldPath },
                                        contentType = { "world_card" }
                                    ) { worldItem ->
                                        WorldCard(
                                            world = worldItem,
                                            onClick = { onOpenWorld(worldItem) },
                                            modifier = Modifier.animateItem()
                                        )
                                    }
                                }
                            }
                        }

                        shouldShowInitialPackLoader(isLoadingMods, filteredPacks) -> {
                            ModPackSkeleton()
                        }

                        filteredPacks.isEmpty() -> {
                            AddonsEmptyState(
                                title = if (searchQuery.isNotEmpty()) {
                                    stringResource(R.string.addons_empty_search_title)
                                } else {
                                    stringResource(R.string.addons_empty_type_title, packTypeFilter.displayName)
                                },
                                subtitle = if (searchQuery.isNotEmpty()) {
                                    stringResource(R.string.addons_empty_search_subtitle)
                                } else {
                                    stringResource(R.string.addons_empty_type_subtitle)
                                },
                                hasSearch = searchQuery.isNotEmpty(),
                                onClearSearch = { viewModel.setSearchQuery("") },
                                onImport = { importLauncher.launch(arrayOf("*/*")) },
                                onBrowseCurseForge = onBrowseCurseForge
                            )
                        }

                        else -> {
                            LazyColumn(
                                state = packsListState,
                                contentPadding = PaddingValues(
                                    start = AppSpacing.lg,
                                    end = AppSpacing.lg,
                                    top = AppSpacing.sm,
                                    bottom = when {
                                        isSelectionMode && useGlassNavBar -> 208.dp
                                        isSelectionMode -> 124.dp
                                        useGlassNavBar -> glassNavContentClearance()
                                        else -> AppSpacing.lg
                                    }
                                ),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.fillMaxSize()
                            ) {
                                items(
                                    items = filteredPacks,
                                    key = { it.uniqueKey },
                                    contentType = { "mod_pack_card" }
                                ) { pack ->
                                    val isSelected = selectedPackKeys.contains(pack.uniqueKey)
                                    ModPackCard(
                                        pack = pack,
                                        showActivationSwitch = world != null && pack.packType != PackType.SKIN,
                                        isSelected = isSelected,
                                        isSelectionMode = isSelectionMode,
                                        onSelectToggle = { viewModel.togglePackSelection(pack.uniqueKey) },
                                        onActiveToggle = { viewModel.togglePackActive(pack) },
                                        onDeleteClick = { packToDelete = pack },
                                        modifier = Modifier.animateItem()
                                    )
                                }
                            }
                        }
                    }
                }
            }

            ScrollToTopButton(
                visible = showScrollTop,
                onClick = {
                    coroutineScope.launch {
                        if (isWorldsFilter) worldsListState.animateScrollToItem(0)
                        else packsListState.animateScrollToItem(0)
                    }
                },
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(
                        end = 16.dp,
                        bottom = when {
                            isSelectionMode && useGlassNavBar -> glassNavContentClearance(extra = 88.dp)
                            isSelectionMode -> 112.dp
                            useGlassNavBar -> glassNavContentClearance()
                            else -> 16.dp
                        }
                    )
            )

            // Floating multi-select action bar
            AnimatedVisibility(
                visible = isSelectionMode,
                enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
                exit = slideOutVertically(targetOffsetY = { it }) + fadeOut(),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(
                        start = AppSpacing.md,
                        end = AppSpacing.md,
                        top = AppSpacing.sm,
                        bottom = if (useGlassNavBar) glassNavContentClearance(extra = 8.dp) else AppSpacing.sm
                    )
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    tonalElevation = if (LocalIsAmoledBlack.current) 0.dp else 6.dp,
                    shadowElevation = 8.dp,
                    shape = MaterialTheme.shapes.large,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = stringResource(R.string.addons_selected_count, selectedPackKeys.size),
                                style = MaterialTheme.typography.titleSmall.tabular(),
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            TextButton(
                                onClick = {
                                    hapticFeedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    viewModel.clearSelection()
                                },
                                contentPadding = PaddingValues(horizontal = AppSpacing.sm, vertical = 0.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.action_deselect_all),
                                    style = MaterialTheme.typography.labelMedium
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)
                        ) {
                            if (world != null) {
                                FilledTonalButton(
                                    onClick = {
                                        hapticFeedback.performHapticFeedback(HapticFeedbackType.LongPress)
                                        viewModel.batchActivateSelected()
                                    },
                                    shape = MaterialTheme.shapes.small,
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = AppDimens.minTouchTarget)
                                ) {
                                    Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(AppDimens.iconSm))
                                    Spacer(modifier = Modifier.width(AppSpacing.xs))
                                    Text(
                                        text = stringResource(R.string.action_enable),
                                        style = MaterialTheme.typography.labelMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                OutlinedButton(
                                    onClick = {
                                        hapticFeedback.performHapticFeedback(HapticFeedbackType.LongPress)
                                        viewModel.batchDeactivateSelected()
                                    },
                                    shape = MaterialTheme.shapes.small,
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = AppDimens.minTouchTarget)
                                ) {
                                    Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(AppDimens.iconSm))
                                    Spacer(modifier = Modifier.width(AppSpacing.xs))
                                    Text(
                                        text = stringResource(R.string.action_disable),
                                        style = MaterialTheme.typography.labelMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            FilledTonalButton(
                                onClick = {
                                    hapticFeedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    val selected = viewModel.selectedPacks()
                                    val defaultName = if (selected.size == 1) {
                                        "${selected.first().folderName}.mcpack"
                                    } else {
                                        "bedrock_addons_bundle.mcaddon"
                                    }
                                    exportLauncher.launch(defaultName)
                                },
                                shape = MaterialTheme.shapes.small,
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = AppDimens.minTouchTarget)
                            ) {
                                Icon(Icons.Default.IosShare, contentDescription = null, modifier = Modifier.size(AppDimens.iconSm))
                                Spacer(modifier = Modifier.width(AppSpacing.xs))
                                Text(
                                    text = stringResource(R.string.action_export),
                                    style = MaterialTheme.typography.labelMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            Button(
                                onClick = {
                                    hapticFeedback.performHapticFeedback(HapticFeedbackType.LongPress)
                                    showBatchDeleteConfirm = true
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.error,
                                    contentColor = MaterialTheme.colorScheme.onError
                                ),
                                shape = MaterialTheme.shapes.small,
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = AppDimens.minTouchTarget)
                            ) {
                                Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(AppDimens.iconSm))
                                Spacer(modifier = Modifier.width(AppSpacing.xs))
                                Text(
                                    text = stringResource(R.string.action_delete),
                                    style = MaterialTheme.typography.labelMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            if (isSaving || isImporting) {
                AppLoadingOverlay(
                    message = stringResource(
                        if (isImporting) R.string.addons_importing else R.string.addons_updating
                    )
                )
            }
        }
    }

    packToDelete?.let { pack ->
        AlertDialog(
            onDismissRequest = { packToDelete = null },
            icon = {
                Icon(
                    imageVector = Icons.Default.DeleteForever,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error
                )
            },
            title = {
                Text(stringResource(R.string.addons_delete_title), color = MaterialTheme.colorScheme.onSurface)
            },
            text = {
                Text(
                    text = stringResource(R.string.addons_delete_body, pack.name),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        hapticFeedback.performHapticFeedback(HapticFeedbackType.LongPress)
                        val target = pack
                        packToDelete = null
                        viewModel.deletePack(target)
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    )
                ) {
                    Text(stringResource(R.string.action_delete), fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { packToDelete = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
            shape = MaterialTheme.shapes.extraLarge
        )
    }

    if (showBatchDeleteConfirm) {
        val count = selectedPackKeys.size
        AlertDialog(
            onDismissRequest = { showBatchDeleteConfirm = false },
            icon = {
                Icon(
                    imageVector = Icons.Default.DeleteSweep,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error
                )
            },
            title = {
                Text(
                    text = pluralStringResource(R.plurals.addons_batch_delete_title, count, count),
                    color = MaterialTheme.colorScheme.onSurface
                )
            },
            text = {
                Text(
                    text = pluralStringResource(R.plurals.addons_batch_delete_body, count, count),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        hapticFeedback.performHapticFeedback(HapticFeedbackType.LongPress)
                        showBatchDeleteConfirm = false
                        viewModel.batchDeleteSelected()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    )
                ) {
                    Text(stringResource(R.string.action_delete_count, count), fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showBatchDeleteConfirm = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
            shape = MaterialTheme.shapes.extraLarge
        )
    }
}

@Composable
private fun AddonsEmptyState(
    title: String,
    subtitle: String,
    hasSearch: Boolean,
    onClearSearch: () -> Unit,
    onImport: () -> Unit,
    onBrowseCurseForge: () -> Unit
) {
    AppEmptyState(
        icon = if (hasSearch) Icons.Default.SearchOff else Icons.Default.ExtensionOff,
        title = title,
        subtitle = subtitle
    ) {
        if (hasSearch) {
            FilledTonalButton(
                onClick = onClearSearch,
                modifier = Modifier.heightIn(min = AppDimens.minTouchTarget)
            ) {
                Icon(Icons.Default.Clear, contentDescription = null, modifier = Modifier.size(AppDimens.iconSm + 2.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(stringResource(R.string.action_clear_search))
            }
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(AppSpacing.md)) {
                Button(
                    onClick = onImport,
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.heightIn(min = AppDimens.minTouchTarget)
                ) {
                    Icon(Icons.Default.FileOpen, contentDescription = null, modifier = Modifier.size(AppDimens.iconSm + 2.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.action_import_addon), fontWeight = FontWeight.Bold)
                }
                FilledTonalButton(
                    onClick = onBrowseCurseForge,
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.heightIn(min = AppDimens.minTouchTarget)
                ) {
                    Icon(Icons.Default.CloudDownload, contentDescription = null, modifier = Modifier.size(AppDimens.iconSm + 2.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.action_browse_curseforge), fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ModPackCard(
    pack: ModPack,
    showActivationSwitch: Boolean,
    isSelected: Boolean,
    isSelectionMode: Boolean,
    onSelectToggle: () -> Unit,
    onActiveToggle: () -> Unit,
    onDeleteClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val density = LocalListDensity.current
    val isCompact = density == ListDensity.COMPACT
    val isAmoled = LocalIsAmoledBlack.current
    val showOutlines = LocalShowOutlines.current
    val cardColorStyle = LocalCardColorStyle.current
    val scheme = MaterialTheme.colorScheme
    val hapticFeedback = LocalHapticFeedback.current
    val context = LocalContext.current
    var expanded by remember { mutableStateOf(false) }
    val selectPackDescription = stringResource(R.string.cd_select_pack, pack.name)
    val togglePackDescription = stringResource(R.string.cd_toggle_pack_active, pack.name)

    val cardContainerColor = when {
        isSelected -> scheme.secondaryContainer.copy(alpha = 0.85f)
        cardColorStyle == CardColorStyle.ACCENT -> scheme.primaryContainer.copy(alpha = 0.34f)
        cardColorStyle == CardColorStyle.GRADIENT -> Color.Transparent
        cardColorStyle == CardColorStyle.SOLID -> scheme.surfaceContainerHighest
        else -> scheme.surfaceContainerLow
    }
    val cardGradientBrush = if (!isSelected && cardColorStyle == CardColorStyle.GRADIENT) {
        Brush.horizontalGradient(
            listOf(
                scheme.primaryContainer.copy(alpha = 0.40f),
                scheme.tertiaryContainer.copy(alpha = 0.30f)
            )
        )
    } else null

    Card(
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(
            containerColor = cardContainerColor
        ),
        elevation = CardDefaults.cardElevation(
            defaultElevation = if (isAmoled || cardColorStyle == CardColorStyle.GRADIENT) 0.dp else if (isSelected) 2.dp else 1.dp,
            pressedElevation = 3.dp
        ),
        border = when {
            isSelected -> BorderStroke(1.5.dp, scheme.primary)
            pack.isActive -> BorderStroke(1.dp, scheme.primary.copy(alpha = 0.5f))
            !showOutlines -> null
            isAmoled -> BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.72f))
            else -> BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.35f))
        },
        modifier = modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .combinedClickable(
                onClickLabel = stringResource(
                    when {
                        isSelectionMode -> R.string.cd_select_pack
                        expanded -> R.string.cd_collapse_pack
                        else -> R.string.cd_expand_pack
                    },
                    pack.name
                ),
                onLongClickLabel = stringResource(R.string.cd_select_pack_long_press, pack.name),
                onClick = {
                    if (isSelectionMode) {
                        hapticFeedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSelectToggle()
                    } else {
                        expanded = !expanded
                    }
                },
                onLongClick = {
                    hapticFeedback.performHapticFeedback(HapticFeedbackType.LongPress)
                    onSelectToggle()
                }
            )
            .animateContentSize()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .then(if (cardGradientBrush != null) Modifier.background(cardGradientBrush) else Modifier)
                .padding(if (isCompact) AppSpacing.sm else AppSpacing.md)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Checkbox(
                    modifier = Modifier.semantics {
                        contentDescription = selectPackDescription
                    },
                    checked = isSelected,
                    onCheckedChange = {
                        hapticFeedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSelectToggle()
                    },
                    colors = CheckboxDefaults.colors(
                        checkedColor = scheme.primary,
                        checkmarkColor = scheme.onPrimary,
                        uncheckedColor = scheme.onSurfaceVariant
                    )
                )

                val iconSize = if (isCompact) AppDimens.packIconCompact else AppDimens.packIconCozy
                val iconPx = if (isCompact) 126 else 162
                Box(
                    modifier = Modifier
                        .size(iconSize)
                        .clip(MaterialTheme.shapes.small)
                        .background(scheme.surfaceContainerHighest),
                    contentAlignment = Alignment.Center
                ) {
                    if (pack.iconLocalPath != null) {
                        val iconRequest = remember(pack.iconLocalPath, pack.lastModified, iconPx) {
                            ImageRequest.Builder(context)
                                .data(File(pack.iconLocalPath))
                                .size(iconPx, iconPx)
                                .memoryCacheKey("${pack.iconLocalPath}:${pack.lastModified}")
                                .diskCacheKey("${pack.iconLocalPath}:${pack.lastModified}")
                                .crossfade(true)
                                .build()
                        }
                        AsyncImage(
                            model = iconRequest,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Icon(
                            imageVector = when (pack.packType) {
                                PackType.RESOURCE -> Icons.Default.Palette
                                PackType.BEHAVIOR -> Icons.Default.Code
                                PackType.SKIN -> Icons.Default.Face
                            },
                            contentDescription = null,
                            tint = if (pack.isActive) scheme.primary else scheme.onSurfaceVariant,
                            modifier = Modifier.size(if (isCompact) 22.dp else 26.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.width(if (isCompact) AppSpacing.sm else AppSpacing.md))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = pack.name,
                        style = if (isCompact) MaterialTheme.typography.titleSmall else MaterialTheme.typography.titleMedium,
                        color = scheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    Spacer(modifier = Modifier.height(3.dp))

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val (badgeBg, badgeFg) = when (pack.packType) {
                            PackType.RESOURCE -> scheme.primaryContainer.copy(alpha = 0.72f) to scheme.onPrimaryContainer
                            PackType.BEHAVIOR -> scheme.tertiaryContainer.copy(alpha = 0.72f) to scheme.onTertiaryContainer
                            PackType.SKIN -> scheme.secondaryContainer.copy(alpha = 0.72f) to scheme.onSecondaryContainer
                        }
                        StatusBadge(
                            text = pack.packType.shortBadge,
                            containerColor = badgeBg,
                            contentColor = badgeFg
                        )
                        StatusBadge(
                            text = "v${pack.versionString}",
                            containerColor = scheme.surfaceContainerHighest,
                            contentColor = scheme.onSurfaceVariant,
                            useTabularNumerals = true
                        )
                        if (pack.fileSize > 0) {
                            Text(
                                text = pack.formattedFileSize,
                                style = MaterialTheme.typography.labelSmall.tabular(),
                                fontWeight = FontWeight.Normal,
                                color = scheme.onSurfaceVariant,
                                maxLines = 1
                            )
                        }
                    }

                    if (!isCompact && pack.description.isNotBlank()) {
                        Spacer(modifier = Modifier.height(AppSpacing.xs))
                        Text(
                            text = pack.description,
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurfaceVariant,
                            maxLines = if (expanded) 8 else 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    if (pack.hasDuplicateUuid || pack.missingDependencies.isNotEmpty() || pack.isActive) {
                        Spacer(modifier = Modifier.height(AppSpacing.xs))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (pack.isActive) {
                                StatusBadge(
                                    text = stringResource(R.string.status_active),
                                    containerColor = scheme.primaryContainer.copy(alpha = 0.65f),
                                    contentColor = scheme.onPrimaryContainer,
                                    leadingDotColor = scheme.primary
                                )
                            }
                            if (pack.hasDuplicateUuid) {
                                StatusBadge(
                                    text = stringResource(R.string.addons_duplicate_uuid),
                                    containerColor = scheme.errorContainer.copy(alpha = 0.68f),
                                    contentColor = scheme.onErrorContainer,
                                    leadingIcon = Icons.Default.Warning,
                                    borderColor = scheme.error.copy(alpha = 0.35f)
                                )
                            }
                            if (pack.missingDependencies.isNotEmpty()) {
                                StatusBadge(
                                    text = stringResource(R.string.addons_missing_deps, pack.missingDependencies.size),
                                    containerColor = scheme.errorContainer.copy(alpha = 0.68f),
                                    contentColor = scheme.onErrorContainer,
                                    leadingIcon = Icons.Default.LinkOff,
                                    borderColor = scheme.error.copy(alpha = 0.35f),
                                    useTabularNumerals = true
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.width(AppSpacing.xs))

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    if (showActivationSwitch) {
                        Switch(
                            modifier = Modifier.semantics {
                                contentDescription = togglePackDescription
                            },
                            checked = pack.isActive,
                            onCheckedChange = {
                                hapticFeedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onActiveToggle()
                            }
                        )
                    }

                    IconButton(
                        onClick = {
                            hapticFeedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onDeleteClick()
                        }
                    ) {
                        Icon(
                            imageVector = Icons.Default.Delete,
                            contentDescription = stringResource(R.string.cd_delete_pack_named, pack.name),
                            tint = scheme.onSurfaceVariant,
                            modifier = Modifier.size(AppDimens.iconMd)
                        )
                    }
                }
            }

            if (expanded) {
                HorizontalDivider(
                    color = scheme.outlineVariant.copy(alpha = 0.5f),
                    modifier = Modifier.padding(vertical = AppSpacing.sm)
                )
                Column(
                    verticalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                    modifier = Modifier.padding(horizontal = AppSpacing.sm)
                ) {
                    if (pack.authors.isNotEmpty()) {
                        Text(
                            text = stringResource(R.string.addons_authors, pack.authors.joinToString(", ")),
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurface
                        )
                    }
                    pack.minEngineVersion?.let { minEng ->
                        Text(
                            text = stringResource(R.string.addons_min_engine, minEng),
                            style = MaterialTheme.typography.bodySmall.tabular(),
                            color = scheme.onSurfaceVariant
                        )
                    }
                    Text(
                        text = stringResource(R.string.addons_folder, pack.folderName),
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                        color = scheme.onSurfaceVariant
                    )
                    Text(
                        text = stringResource(R.string.addons_uuid, pack.uuid),
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                        color = scheme.onSurfaceVariant
                    )
                    if (pack.hasDuplicateUuid) {
                        Text(
                            text = stringResource(R.string.addons_conflict_uuid),
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.error
                        )
                    }
                    if (pack.missingDependencies.isNotEmpty()) {
                        Text(
                            text = stringResource(
                                R.string.addons_missing_deps_detail,
                                pack.missingDependencies.joinToString(", ")
                            ),
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                            color = scheme.error
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ModPackSkeleton() {
    val brush = rememberShimmerBrush()
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(AppSpacing.lg),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        repeat(6) {
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                shape = MaterialTheme.shapes.medium,
                border = amoledSurfaceBorder(subtle = true),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(84.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(AppSpacing.md),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ShimmerBox(shape = MaterialTheme.shapes.small, brush = brush, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(AppSpacing.md))
                    ShimmerBox(shape = MaterialTheme.shapes.small, brush = brush, modifier = Modifier.size(52.dp))
                    Spacer(modifier = Modifier.width(AppSpacing.md))
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        ShimmerBox(
                            shape = MaterialTheme.shapes.small,
                            brush = brush,
                            modifier = Modifier
                                .fillMaxWidth(0.65f)
                                .height(15.dp)
                        )
                        ShimmerBox(
                            shape = MaterialTheme.shapes.small,
                            brush = brush,
                            modifier = Modifier
                                .fillMaxWidth(0.45f)
                                .height(12.dp)
                        )
                        ShimmerBox(
                            shape = MaterialTheme.shapes.small,
                            brush = brush,
                            modifier = Modifier
                                .fillMaxWidth(0.8f)
                                .height(11.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(AppSpacing.sm))
                    ShimmerBox(shape = MaterialTheme.shapes.small, brush = brush, modifier = Modifier.size(36.dp))
                }
            }
        }
    }
}

@Composable
fun FilterChipGroup(
    filters: List<PackTypeFilter>,
    totalPackCount: Int,
    resourcePackCount: Int,
    behaviorPackCount: Int,
    skinPackCount: Int,
    worldCount: Int,
    currentFilter: PackTypeFilter,
    onFilterChange: (PackTypeFilter) -> Unit,
    modifier: Modifier = Modifier
) {
    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
        contentPadding = PaddingValues(horizontal = AppSpacing.xxs),
        modifier = modifier
    ) {
        items(
            items = filters,
            key = { it.name },
            contentType = { "filter_chip" }
        ) { filter ->
            val count = when (filter) {
                PackTypeFilter.ALL -> totalPackCount
                PackTypeFilter.RESOURCE -> resourcePackCount
                PackTypeFilter.BEHAVIOR -> behaviorPackCount
                PackTypeFilter.SKIN -> skinPackCount
                PackTypeFilter.WORLDS -> worldCount
            }
            val selected = currentFilter == filter
            FilterChip(
                selected = selected,
                onClick = { onFilterChange(filter) },
                label = {
                    Text(
                        text = "${filter.displayName} ($count)",
                        style = MaterialTheme.typography.labelMedium.tabular()
                    )
                },
                leadingIcon = if (selected) {
                    {
                        Icon(
                            imageVector = Icons.Default.Check,
                            contentDescription = null,
                            modifier = Modifier.size(AppDimens.iconSm)
                        )
                    }
                } else null,
                shape = MaterialTheme.shapes.small,
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    containerColor = MaterialTheme.colorScheme.surfaceContainer,
                    labelColor = MaterialTheme.colorScheme.onSurfaceVariant
                ),
                border = FilterChipDefaults.filterChipBorder(
                    enabled = true,
                    selected = selected,
                    borderColor = MaterialTheme.colorScheme.outlineVariant,
                    selectedBorderColor = MaterialTheme.colorScheme.primary
                )
            )
        }
    }
}
