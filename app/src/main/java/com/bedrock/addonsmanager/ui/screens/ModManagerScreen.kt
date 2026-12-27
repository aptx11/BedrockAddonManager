package com.bedrock.addonsmanager.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.bedrock.addonsmanager.data.model.MinecraftWorld
import com.bedrock.addonsmanager.data.model.ModPack
import com.bedrock.addonsmanager.data.model.PackType
import com.bedrock.addonsmanager.data.model.PackTypeFilter
import com.bedrock.addonsmanager.data.model.SortOrder
import com.bedrock.addonsmanager.ui.components.ShimmerBox
import com.bedrock.addonsmanager.ui.components.StorageAccessWarningBanner
import com.bedrock.addonsmanager.ui.components.rememberShimmerBrush
import com.bedrock.addonsmanager.ui.theme.*
import com.bedrock.addonsmanager.ui.viewmodel.MainViewModel
import com.bedrock.addonsmanager.ui.viewmodel.UiState
import com.bedrock.addonsmanager.ui.viewmodel.shouldShowInitialPackLoader
import java.io.File
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ModManagerScreen(
    world: MinecraftWorld?,
    viewModel: MainViewModel,
    uiState: UiState,
    onBackToWorlds: () -> Unit,
    onOpenWorld: (MinecraftWorld) -> Unit,
    onBrowseCurseForge: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val filteredPacks by viewModel.filteredPacks.collectAsState()
    val filteredWorlds by viewModel.filteredWorlds.collectAsState()
    val searchQuery by viewModel.searchQuery.collectAsState()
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

    val isSelectionMode = uiState.selectedPackKeys.isNotEmpty()
    val isWorldsFilter = world == null && uiState.packTypeFilter == PackTypeFilter.WORLDS
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()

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
                                text = world?.name ?: "Local Addons",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = if (world != null) {
                                    "${uiState.activeCountTotal} active • ${uiState.allPacks.size} installed"
                                } else {
                                    "${uiState.allPacks.size} packs • ${uiState.worlds.size} worlds"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    },
                    navigationIcon = {
                        if (world != null) {
                            IconButton(onClick = onBackToWorlds) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = "Back to Worlds",
                                    tint = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    },
                    actions = {
                        if (world != null) {
                            TextButton(
                                onClick = { viewModel.selectWorld(null) },
                                contentPadding = PaddingValues(horizontal = 8.dp)
                            ) {
                                Text("All Addons", fontSize = 12.sp)
                            }
                        }

                        IconButton(onClick = { importLauncher.launch(arrayOf("*/*")) }) {
                            Icon(
                                imageVector = Icons.Default.FileOpen,
                                contentDescription = "Import Addon",
                                tint = MaterialTheme.colorScheme.onSurface
                            )
                        }

                        var sortExpanded by remember { mutableStateOf(false) }
                        Box {
                            IconButton(onClick = { sortExpanded = true }) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.Sort,
                                    contentDescription = "Sort Mods",
                                    tint = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            DropdownMenu(
                                expanded = sortExpanded,
                                onDismissRequest = { sortExpanded = false },
                                containerColor = MaterialTheme.colorScheme.surfaceContainer,
                                shape = MaterialTheme.shapes.medium
                            ) {
                                SortOrder.entries.forEach { order ->
                                    val selected = uiState.sortOrder == order
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = order.label,
                                                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
                                            )
                                        },
                                        trailingIcon = if (selected) {
                                            {
                                                Icon(
                                                    imageVector = Icons.Default.Check,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.primary
                                                )
                                            }
                                        } else null,
                                        onClick = {
                                            viewModel.setSortOrder(order)
                                            sortExpanded = false
                                        }
                                    )
                                }
                            }
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface,
                        scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer
                    )
                )

                // Search Bar
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { viewModel.setSearchQuery(it) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    placeholder = {
                        Text(
                            text = "Search addons by name, author, or UUID...",
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                            style = MaterialTheme.typography.bodyMedium
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Default.Search,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                    },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { viewModel.setSearchQuery("") }) {
                                Icon(
                                    imageVector = Icons.Default.Clear,
                                    contentDescription = "Clear search",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    },
                    singleLine = true,
                    shape = MaterialTheme.shapes.extraLarge,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                        focusedTextColor = MaterialTheme.colorScheme.onSurface,
                        unfocusedTextColor = MaterialTheme.colorScheme.onSurface
                    )
                )

                // Filter Chips: All / Behavior Packs / Resource Packs / Skin Packs (/ Worlds)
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
                    uiState = uiState,
                    currentFilter = uiState.packTypeFilter,
                    onFilterChange = { viewModel.setPackTypeFilter(it) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                )

                // Batch Selection Header
                if (!isWorldsFilter) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        val count = filteredPacks.size
                        Text(
                            text = "$count ${if (count == 1) "addon" else "addons"} shown",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            if (filteredPacks.isNotEmpty()) {
                                val allVisibleSelected = filteredPacks.all { uiState.selectedPackKeys.contains(it.uniqueKey) }
                                TextButton(
                                    onClick = {
                                        hapticFeedback.performHapticFeedback(HapticFeedbackType.LongPress)
                                        if (allVisibleSelected) viewModel.clearSelection() else viewModel.selectAllVisible()
                                    },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp)
                                ) {
                                    Text(
                                        text = if (allVisibleSelected) "Deselect All" else "Select All",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }

                            if (isSelectionMode) {
                                TextButton(
                                    onClick = { viewModel.clearSelection() },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                ) {
                                    Text(
                                        text = "Clear (${uiState.selectedPackKeys.size})",
                                        fontSize = 12.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }

                if (LocalIsAmoledBlack.current) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                }
            }
        },
        bottomBar = {
            AnimatedVisibility(
                visible = isSelectionMode,
                enter = slideInVertically(initialOffsetY = { it }),
                exit = slideOutVertically(targetOffsetY = { it })
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    tonalElevation = if (LocalIsAmoledBlack.current) 0.dp else 6.dp,
                    shadowElevation = 8.dp,
                    shape = MaterialTheme.shapes.large,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${uiState.selectedPackKeys.size} selected",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            TextButton(
                                onClick = { viewModel.clearSelection() },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                            ) {
                                Text("Deselect All", fontSize = 12.sp)
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (world != null) {
                                FilledTonalButton(
                                    onClick = {
                                        hapticFeedback.performHapticFeedback(HapticFeedbackType.LongPress)
                                        viewModel.batchActivateSelected()
                                    },
                                    shape = MaterialTheme.shapes.small,
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Enable", fontSize = 12.sp, maxLines = 1)
                                }

                                OutlinedButton(
                                    onClick = {
                                        hapticFeedback.performHapticFeedback(HapticFeedbackType.LongPress)
                                        viewModel.batchDeactivateSelected()
                                    },
                                    shape = MaterialTheme.shapes.small,
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Disable", fontSize = 12.sp, maxLines = 1)
                                }
                            }

                            FilledTonalButton(
                                onClick = {
                                    val selected = viewModel.selectedPacks()
                                    val defaultName = if (selected.size == 1) {
                                        "${selected.first().folderName}.mcpack"
                                    } else {
                                        "bedrock_addons_bundle.mcaddon"
                                    }
                                    exportLauncher.launch(defaultName)
                                },
                                shape = MaterialTheme.shapes.small,
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.IosShare, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Export", fontSize = 12.sp, maxLines = 1)
                            }

                            Button(
                                onClick = { showBatchDeleteConfirm = true },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.error,
                                    contentColor = MaterialTheme.colorScheme.onError
                                ),
                                shape = MaterialTheme.shapes.small,
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Delete", fontSize = 12.sp, maxLines = 1)
                            }
                        }
                    }
                }
            }
        },
        containerColor = MaterialTheme.colorScheme.background
    ) { paddingValues ->
        PullToRefreshBox(
            isRefreshing = uiState.isLoadingMods && (filteredPacks.isNotEmpty() || filteredWorlds.isNotEmpty()),
            onRefresh = {
                viewModel.refreshCurrentAddons()
                viewModel.refreshWorlds()
            },
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                if (uiState.storageAccess.statusReason != null && !uiState.isLoadingMods) {
                    StorageAccessWarningBanner(
                        storageAccess = uiState.storageAccess,
                        onRetry = { viewModel.refreshWorldsAndLocalPacks() },
                        onOpenSettings = onOpenSettings,
                        context = context,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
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
                                title = "No Local Worlds Found",
                                subtitle = "Import a .mcworld file or adjust your search.",
                                hasSearch = searchQuery.isNotBlank(),
                                onClearSearch = { viewModel.setSearchQuery("") },
                                onImport = { importLauncher.launch(arrayOf("*/*")) },
                                onBrowseCurseForge = onBrowseCurseForge
                            )
                        } else {
                            LazyColumn(
                                contentPadding = PaddingValues(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.fillMaxSize()
                            ) {
                                items(matchingWorlds, key = { it.worldPath }) { worldItem ->
                                    WorldCard(
                                        world = worldItem,
                                        onClick = { onOpenWorld(worldItem) },
                                        modifier = Modifier.animateItem()
                                    )
                                }
                            }
                        }
                    }

                    shouldShowInitialPackLoader(uiState.isLoadingMods, filteredPacks) -> {
                        ModPackSkeleton()
                    }

                    filteredPacks.isEmpty() -> {
                        AddonsEmptyState(
                            title = if (searchQuery.isNotEmpty()) "No Matching Addons" else "No ${uiState.packTypeFilter.displayName} Found",
                            subtitle = if (searchQuery.isNotEmpty()) {
                                "Try a different search term or clear filters."
                            } else {
                                "Import a .mcpack / .mcaddon archive from your device or browse CurseForge."
                            },
                            hasSearch = searchQuery.isNotEmpty(),
                            onClearSearch = { viewModel.setSearchQuery("") },
                            onImport = { importLauncher.launch(arrayOf("*/*")) },
                            onBrowseCurseForge = onBrowseCurseForge
                        )
                    }

                    else -> {
                        LazyColumn(
                            contentPadding = PaddingValues(
                                start = 16.dp,
                                end = 16.dp,
                                top = 8.dp,
                                bottom = if (isSelectionMode) 110.dp else 16.dp
                            ),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            items(
                                items = filteredPacks,
                                key = { it.uniqueKey },
                                contentType = { null }
                            ) { pack ->
                                val isSelected = uiState.selectedPackKeys.contains(pack.uniqueKey)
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

            if (uiState.isSaving || uiState.isImporting) {
                Surface(
                    color = MaterialTheme.colorScheme.background.copy(alpha = 0.72f),
                    modifier = Modifier.fillMaxSize()
                ) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
                            shape = MaterialTheme.shapes.medium,
                            border = amoledSurfaceBorder()
                        ) {
                            Row(
                                modifier = Modifier.padding(20.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                CircularProgressIndicator(
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(24.dp)
                                )
                                Spacer(modifier = Modifier.width(16.dp))
                                Text(
                                    text = if (uiState.isImporting) "Importing addon..." else "Updating files...",
                                    color = MaterialTheme.colorScheme.onSurface,
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // Single Delete Confirmation Dialog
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
                Text("Delete Addon Permanently?", color = MaterialTheme.colorScheme.onSurface)
            },
            text = {
                Text(
                    text = "Are you sure you want to delete \"${pack.name}\"? This will permanently remove it from storage and clean up all world references.",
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
                    Text("Delete", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { packToDelete = null }) {
                    Text("Cancel")
                }
            },
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
            shape = MaterialTheme.shapes.extraLarge
        )
    }

    // Batch Delete Confirmation Dialog showing exact item count
    if (showBatchDeleteConfirm) {
        val count = uiState.selectedPackKeys.size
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
                    text = "Delete $count Selected ${if (count == 1) "Addon" else "Addons"}?",
                    color = MaterialTheme.colorScheme.onSurface
                )
            },
            text = {
                Text(
                    text = "This will permanently delete $count ${if (count == 1) "pack" else "packs"} from device storage and remove all references from your Minecraft worlds.",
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
                    Text("Delete $count", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showBatchDeleteConfirm = false }) {
                    Text("Cancel")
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
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier.size(76.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = if (hasSearch) Icons.Default.SearchOff else Icons.Default.ExtensionOff,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(38.dp)
                )
            }
        }
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(22.dp))
        if (hasSearch) {
            FilledTonalButton(onClick = onClearSearch) {
                Icon(Icons.Default.Clear, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Clear Search")
            }
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(
                    onClick = onImport,
                    shape = MaterialTheme.shapes.small
                ) {
                    Icon(Icons.Default.FileOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Import Addon", fontWeight = FontWeight.Bold)
                }
                FilledTonalButton(
                    onClick = onBrowseCurseForge,
                    shape = MaterialTheme.shapes.small
                ) {
                    Icon(Icons.Default.CloudDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Browse CurseForge", fontWeight = FontWeight.SemiBold)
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
    val hapticFeedback = LocalHapticFeedback.current
    var expanded by remember { mutableStateOf(false) }

    Card(
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(
            containerColor = if (isSelected) {
                MaterialTheme.colorScheme.secondaryContainer
            } else {
                MaterialTheme.colorScheme.surfaceContainerLow
            }
        ),
        elevation = CardDefaults.cardElevation(
            defaultElevation = if (isAmoled) 0.dp else if (isSelected) 3.dp else 1.dp,
            pressedElevation = 4.dp
        ),
        border = when {
            isSelected -> BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
            pack.isActive -> BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.55f))
            isAmoled -> BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            else -> BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
        },
        modifier = modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .combinedClickable(
                onClick = {
                    if (isSelectionMode) {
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
                .padding(if (isCompact) 8.dp else 12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Checkbox(
                    checked = isSelected,
                    onCheckedChange = {
                        hapticFeedback.performHapticFeedback(HapticFeedbackType.LongPress)
                        onSelectToggle()
                    },
                    colors = CheckboxDefaults.colors(
                        checkedColor = MaterialTheme.colorScheme.primary,
                        checkmarkColor = MaterialTheme.colorScheme.onPrimary,
                        uncheckedColor = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                )

                val iconSize = if (isCompact) 40.dp else 54.dp
                Box(
                    modifier = Modifier
                        .size(iconSize)
                        .clip(MaterialTheme.shapes.small)
                        .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                    contentAlignment = Alignment.Center
                ) {
                    if (pack.iconLocalPath != null) {
                        AsyncImage(
                            model = ImageRequest.Builder(LocalContext.current)
                                .data(File(pack.iconLocalPath))
                                .size(128, 128)
                                .crossfade(true)
                                .build(),
                            contentDescription = pack.name,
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
                            tint = if (pack.isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(if (isCompact) 22.dp else 26.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.width(if (isCompact) 8.dp else 12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = pack.name,
                        style = if (isCompact) MaterialTheme.typography.titleSmall else MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    Spacer(modifier = Modifier.height(3.dp))

                    // Metadata badges: Pack Type, Version tuple, Size, Active
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val (badgeBg, badgeFg) = when (pack.packType) {
                            PackType.RESOURCE -> MaterialTheme.colorScheme.primaryContainer to MaterialTheme.colorScheme.onPrimaryContainer
                            PackType.BEHAVIOR -> MaterialTheme.colorScheme.tertiaryContainer to MaterialTheme.colorScheme.onTertiaryContainer
                            PackType.SKIN -> MaterialTheme.colorScheme.secondaryContainer to MaterialTheme.colorScheme.onSecondaryContainer
                        }
                        Surface(
                            shape = MaterialTheme.shapes.extraSmall,
                            color = badgeBg
                        ) {
                            Text(
                                text = pack.packTypeDisplayName,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = badgeFg,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                            )
                        }

                        Surface(
                            shape = MaterialTheme.shapes.extraSmall,
                            color = MaterialTheme.colorScheme.surfaceContainerHighest
                        ) {
                            Text(
                                text = pack.formattedVersionArray,
                                fontSize = 10.sp,
                                fontFamily = FontFamily.Monospace,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                            )
                        }

                        if (pack.fileSize > 0) {
                            Text(
                                text = pack.formattedFileSize,
                                fontSize = 10.sp,
                                fontFamily = FontFamily.Monospace,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    if (!isCompact && pack.description.isNotBlank()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = pack.description,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = if (expanded) 8 else 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    // Conflict & dependency warnings
                    if (pack.hasDuplicateUuid || pack.missingDependencies.isNotEmpty() || pack.isActive) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (pack.isActive) {
                                Surface(
                                    shape = MaterialTheme.shapes.extraSmall,
                                    color = MaterialTheme.colorScheme.primaryContainer
                                ) {
                                    Text(
                                        text = "ACTIVE",
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                    )
                                }
                            }
                            if (pack.hasDuplicateUuid) {
                                WarningBadge(
                                    icon = Icons.Default.Warning,
                                    text = "Duplicate UUID"
                                )
                            }
                            if (pack.missingDependencies.isNotEmpty()) {
                                WarningBadge(
                                    icon = Icons.Default.LinkOff,
                                    text = "${pack.missingDependencies.size} missing dep(s)"
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.width(4.dp))

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    if (showActivationSwitch) {
                        Switch(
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
                        },
                        modifier = Modifier.size(if (isCompact) 32.dp else 36.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Delete,
                            contentDescription = "Delete Mod",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(if (isCompact) 18.dp else 20.dp)
                        )
                    }
                }
            }

            // Expandable detail section
            if (expanded) {
                HorizontalDivider(
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                    modifier = Modifier.padding(vertical = 8.dp)
                )
                Column(
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.padding(horizontal = 8.dp)
                ) {
                    if (pack.authors.isNotEmpty()) {
                        Text(
                            text = "Authors: ${pack.authors.joinToString(", ")}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    pack.minEngineVersion?.let { minEng ->
                        Text(
                            text = "Min Engine Version: $minEng",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text(
                        text = "Folder: ${pack.folderName}",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "UUID: ${pack.uuid}",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (pack.hasDuplicateUuid) {
                        Text(
                            text = "Conflict: Another installed pack shares this header UUID.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                    if (pack.missingDependencies.isNotEmpty()) {
                        Text(
                            text = "Missing dependency UUID(s): ${pack.missingDependencies.joinToString(", ")}",
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun WarningBadge(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    text: String
) {
    Surface(
        shape = MaterialTheme.shapes.extraSmall,
        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.45f))
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = text,
                tint = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.size(11.dp)
            )
            Spacer(modifier = Modifier.width(3.dp))
            Text(
                text = text,
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onErrorContainer
            )
        }
    }
}

@Composable
private fun ModPackSkeleton() {
    val brush = rememberShimmerBrush()
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        repeat(6) {
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                shape = MaterialTheme.shapes.medium,
                border = amoledSurfaceBorder(),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(84.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ShimmerBox(shape = MaterialTheme.shapes.small, brush = brush, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(12.dp))
                    ShimmerBox(shape = MaterialTheme.shapes.small, brush = brush, modifier = Modifier.size(52.dp))
                    Spacer(modifier = Modifier.width(12.dp))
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
                    Spacer(modifier = Modifier.width(8.dp))
                    ShimmerBox(shape = MaterialTheme.shapes.small, brush = brush, modifier = Modifier.size(36.dp))
                }
            }
        }
    }
}

@Composable
fun FilterChipGroup(
    filters: List<PackTypeFilter>,
    uiState: UiState,
    currentFilter: PackTypeFilter,
    onFilterChange: (PackTypeFilter) -> Unit,
    modifier: Modifier = Modifier
) {
    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(horizontal = 2.dp),
        modifier = modifier
    ) {
        items(filters, key = { it.name }) { filter ->
            val count = when (filter) {
                PackTypeFilter.ALL -> uiState.allPacks.size
                PackTypeFilter.RESOURCE -> uiState.resourcePacks.size
                PackTypeFilter.BEHAVIOR -> uiState.behaviorPacks.size
                PackTypeFilter.SKIN -> uiState.skinPacks.size
                PackTypeFilter.WORLDS -> uiState.worlds.size
            }
            val selected = currentFilter == filter
            FilterChip(
                selected = selected,
                onClick = { onFilterChange(filter) },
                label = { Text("${filter.displayName} ($count)") },
                leadingIcon = if (selected) {
                    {
                        Icon(
                            imageVector = Icons.Default.Check,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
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
