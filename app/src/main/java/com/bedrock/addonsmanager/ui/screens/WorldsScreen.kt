package com.bedrock.addonsmanager.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.bedrock.addonsmanager.R
import com.bedrock.addonsmanager.data.model.MinecraftWorld
import com.bedrock.addonsmanager.data.model.SortOrder
import com.bedrock.addonsmanager.data.source.StorageAccessState
import com.bedrock.addonsmanager.ui.components.glassNavContentClearance
import com.bedrock.addonsmanager.ui.components.AppEmptyState
import com.bedrock.addonsmanager.ui.components.AppLoadingOverlay
import com.bedrock.addonsmanager.ui.components.AppSearchBar
import com.bedrock.addonsmanager.ui.components.AppSortMenuButton
import com.bedrock.addonsmanager.ui.components.RootStatusBadge
import com.bedrock.addonsmanager.ui.components.ScrollToTopButton
import com.bedrock.addonsmanager.ui.components.ShimmerBox
import com.bedrock.addonsmanager.ui.components.StatusBadge
import com.bedrock.addonsmanager.ui.components.StorageAccessWarningBanner
import com.bedrock.addonsmanager.ui.components.rememberShimmerBrush
import com.bedrock.addonsmanager.ui.theme.*
import com.bedrock.addonsmanager.ui.viewmodel.MainViewModel
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WorldsScreen(
    viewModel: MainViewModel,
    worldsCount: Int,
    isLoadingWorlds: Boolean,
    isImporting: Boolean,
    isRootGranted: Boolean,
    storageAccess: StorageAccessState,
    currentBasePath: String,
    worldSortOrder: SortOrder,
    onWorldSelected: (MinecraftWorld) -> Unit,
    onOpenSettings: () -> Unit,
    onCurseForgeClick: () -> Unit
) {
    val filteredWorlds by viewModel.filteredWorlds.collectAsStateWithLifecycle()
    val worldSearchQuery by viewModel.worldSearchQuery.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()
    val gridState = rememberLazyGridState()
    val coroutineScope = rememberCoroutineScope()
    val showScrollTop by remember { derivedStateOf { gridState.firstVisibleItemIndex > 1 } }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        uri?.let { viewModel.importAddonUri(it) }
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
                                text = stringResource(R.string.worlds_title),
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = pluralStringResource(
                                    R.plurals.worlds_detected_count,
                                    worldsCount,
                                    worldsCount
                                ),
                                style = MaterialTheme.typography.bodySmall.tabular(),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    },
                    actions = {
                        RootStatusBadge(
                            isRootGranted = isRootGranted,
                            modifier = Modifier.padding(end = AppSpacing.xs)
                        )

                        IconButton(onClick = { importLauncher.launch(arrayOf("*/*")) }) {
                            Icon(
                                imageVector = Icons.Default.FileOpen,
                                contentDescription = stringResource(R.string.cd_import_addon_or_world),
                                tint = MaterialTheme.colorScheme.onSurface
                            )
                        }

                        val mostActiveLabel = stringResource(R.string.worlds_sort_most_active)
                        AppSortMenuButton(
                            options = SortOrder.entries,
                            selectedOption = worldSortOrder,
                            optionLabel = { order ->
                                if (order == SortOrder.ENABLED_FIRST) mostActiveLabel else order.label
                            },
                            onOptionSelected = { viewModel.setWorldSortOrder(it) },
                            contentDescription = stringResource(R.string.cd_sort_worlds)
                        )
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface,
                        scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer
                    )
                )

                AppSearchBar(
                    query = worldSearchQuery,
                    onQueryChange = { viewModel.setWorldSearchQuery(it) },
                    placeholder = stringResource(R.string.worlds_search_hint),
                    modifier = Modifier.padding(horizontal = AppSpacing.lg, vertical = 6.dp)
                )

                if (LocalIsAmoledBlack.current) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
                }
            }
        },
        containerColor = MaterialTheme.colorScheme.background
    ) { paddingValues ->
        PullToRefreshBox(
            isRefreshing = isLoadingWorlds && worldsCount > 0,
            onRefresh = { viewModel.refreshWorlds(forceRefresh = true) },
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                if (storageAccess.statusReason != null && !isLoadingWorlds && worldsCount > 0) {
                    StorageAccessWarningBanner(
                        storageAccess = storageAccess,
                        onRetry = { viewModel.refreshWorlds(forceRefresh = true) },
                        onOpenSettings = onOpenSettings,
                        context = context,
                        modifier = Modifier.padding(horizontal = AppSpacing.lg, vertical = AppSpacing.sm)
                    )
                }

                when {
                    isLoadingWorlds && worldsCount == 0 -> {
                        WorldsSkeleton()
                    }

                    filteredWorlds.isEmpty() -> {
                        EmptyWorldsView(
                            isSearchEmpty = worldSearchQuery.isNotBlank() && worldsCount > 0,
                            isRootGranted = isRootGranted,
                            storageReason = storageAccess.statusReason,
                            basePath = currentBasePath,
                            onClearSearch = { viewModel.setWorldSearchQuery("") },
                            onRefresh = { viewModel.refreshWorlds(forceRefresh = true) },
                            onImport = { importLauncher.launch(arrayOf("*/*")) },
                            onBrowseCurseForge = onCurseForgeClick,
                            onOpenSettings = onOpenSettings
                        )
                    }

                    else -> {
                        val density = LocalListDensity.current
                        val gridSpacing = if (density == ListDensity.COMPACT) AppSpacing.sm else AppSpacing.md
                        LazyVerticalGrid(
                            state = gridState,
                            columns = GridCells.Adaptive(minSize = if (density == ListDensity.COMPACT) 280.dp else 320.dp),
                            contentPadding = PaddingValues(
                                start = AppSpacing.lg,
                                end = AppSpacing.lg,
                                top = AppSpacing.lg,
                                bottom = glassNavContentClearance()
                            ),
                            verticalArrangement = Arrangement.spacedBy(gridSpacing),
                            horizontalArrangement = Arrangement.spacedBy(gridSpacing),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            items(
                                items = filteredWorlds,
                                key = { it.worldPath },
                                contentType = { "world_card" }
                            ) { world ->
                                WorldCard(
                                    world = world,
                                    onClick = { onWorldSelected(world) },
                                    modifier = Modifier.animateItem()
                                )
                            }
                        }
                    }
                }
            }

            ScrollToTopButton(
                visible = showScrollTop && filteredWorlds.isNotEmpty(),
                onClick = { coroutineScope.launch { gridState.animateScrollToItem(0) } },
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 16.dp, bottom = glassNavContentClearance())
            )

            if (isImporting) {
                AppLoadingOverlay(message = stringResource(R.string.worlds_importing))
            }
        }
    }
}

@Composable
private fun WorldsSkeleton() {
    val brush = rememberShimmerBrush()
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(AppSpacing.lg),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.md)
    ) {
        repeat(4) {
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                shape = MaterialTheme.shapes.medium,
                border = amoledSurfaceBorder(subtle = true),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(104.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(AppSpacing.lg),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ShimmerBox(
                        shape = MaterialTheme.shapes.small,
                        brush = brush,
                        modifier = Modifier.size(AppDimens.worldIconCozy)
                    )
                    Spacer(modifier = Modifier.width(AppSpacing.lg))
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)
                    ) {
                        ShimmerBox(
                            shape = MaterialTheme.shapes.small,
                            brush = brush,
                            modifier = Modifier
                                .fillMaxWidth(0.65f)
                                .height(18.dp)
                        )
                        ShimmerBox(
                            shape = MaterialTheme.shapes.small,
                            brush = brush,
                            modifier = Modifier
                                .fillMaxWidth(0.45f)
                                .height(12.dp)
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
                            ShimmerBox(
                                shape = MaterialTheme.shapes.small,
                                brush = brush,
                                modifier = Modifier
                                    .height(20.dp)
                                    .width(56.dp)
                            )
                            ShimmerBox(
                                shape = MaterialTheme.shapes.small,
                                brush = brush,
                                modifier = Modifier
                                    .height(20.dp)
                                    .width(56.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun EmptyWorldsView(
    isSearchEmpty: Boolean,
    isRootGranted: Boolean,
    storageReason: String?,
    basePath: String,
    onClearSearch: () -> Unit,
    onRefresh: () -> Unit,
    onImport: () -> Unit,
    onBrowseCurseForge: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val isStorageError = !isSearchEmpty && !isRootGranted && storageReason != null
    AppEmptyState(
        icon = when {
            isSearchEmpty -> Icons.Default.SearchOff
            isStorageError -> Icons.Default.Shield
            else -> Icons.Default.FolderOff
        },
        title = when {
            isSearchEmpty -> stringResource(R.string.worlds_empty_search_title)
            storageReason != null -> stringResource(R.string.worlds_empty_access_title)
            else -> stringResource(R.string.worlds_empty_title)
        },
        subtitle = when {
            isSearchEmpty -> stringResource(R.string.worlds_empty_search_subtitle)
            storageReason != null -> storageReason
            else -> stringResource(R.string.worlds_empty_subtitle, basePath)
        },
        isErrorTone = isStorageError
    ) {
        if (isSearchEmpty) {
            FilledTonalButton(
                onClick = onClearSearch,
                modifier = Modifier.heightIn(min = AppDimens.minTouchTarget)
            ) {
                Icon(Icons.Default.Clear, contentDescription = null, modifier = Modifier.size(AppDimens.iconSm + 2.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(stringResource(R.string.action_clear_search))
            }
        } else {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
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
                        Text(stringResource(R.string.nav_curseforge), fontWeight = FontWeight.SemiBold)
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(
                        onClick = onRefresh,
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier.heightIn(min = AppDimens.minTouchTarget)
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(AppDimens.iconSm + 2.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.action_retry))
                    }

                    OutlinedButton(
                        onClick = onOpenSettings,
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier.heightIn(min = AppDimens.minTouchTarget)
                    ) {
                        Icon(Icons.Default.Settings, contentDescription = null, modifier = Modifier.size(AppDimens.iconSm + 2.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.action_paths_settings))
                    }
                }
            }
        }
    }
}

@Composable
fun WorldCard(
    world: MinecraftWorld,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val density = LocalListDensity.current
    val isCompact = density == ListDensity.COMPACT
    val amoledBorder = amoledSurfaceBorder(subtle = true)
    val cardColorStyle = LocalCardColorStyle.current
    val scheme = MaterialTheme.colorScheme
    val context = LocalContext.current

    val cardContainerColor = when (cardColorStyle) {
        CardColorStyle.DEFAULT -> scheme.surfaceContainerLow
        CardColorStyle.ACCENT -> scheme.primaryContainer.copy(alpha = 0.36f)
        CardColorStyle.GRADIENT -> Color.Transparent
        CardColorStyle.SOLID -> scheme.surfaceContainerHighest
    }
    val cardGradientBrush = if (cardColorStyle == CardColorStyle.GRADIENT) {
        Brush.horizontalGradient(
            listOf(
                scheme.primaryContainer.copy(alpha = 0.42f),
                scheme.tertiaryContainer.copy(alpha = 0.32f)
            )
        )
    } else null

    ElevatedCard(
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.elevatedCardColors(
            containerColor = cardContainerColor
        ),
        elevation = CardDefaults.elevatedCardElevation(
            defaultElevation = if (LocalIsAmoledBlack.current || cardColorStyle == CardColorStyle.GRADIENT) 0.dp else 1.dp,
            pressedElevation = 3.dp
        ),
        modifier = modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onClick)
            .animateContentSize()
    ) {
        Surface(
            color = Color.Transparent,
            shape = MaterialTheme.shapes.medium,
            border = amoledBorder,
            modifier = if (cardGradientBrush != null) {
                Modifier.background(cardGradientBrush)
            } else Modifier
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(if (isCompact) 10.dp else AppSpacing.lg),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val iconSize = if (isCompact) AppDimens.worldIconCompact else AppDimens.worldIconCozy
                val iconPx = if (isCompact) 144 else 204
                Box(
                    modifier = Modifier
                        .size(iconSize)
                        .clip(MaterialTheme.shapes.small)
                        .background(scheme.surfaceContainerHighest),
                    contentAlignment = Alignment.Center
                ) {
                    if (world.iconLocalPath != null) {
                        val iconRequest = remember(world.iconLocalPath, world.lastModified, iconPx) {
                            ImageRequest.Builder(context)
                                .data(File(world.iconLocalPath))
                                .size(iconPx, iconPx)
                                .memoryCacheKey("${world.iconLocalPath}:${world.lastModified}")
                                .diskCacheKey("${world.iconLocalPath}:${world.lastModified}")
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
                            imageVector = Icons.Default.Public,
                            contentDescription = null,
                            tint = scheme.primary,
                            modifier = Modifier.size(if (isCompact) 24.dp else 32.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.width(if (isCompact) 10.dp else AppSpacing.lg))

                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = world.name,
                            style = MaterialTheme.typography.titleMedium,
                            color = scheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        StatusBadge(
                            text = stringResource(R.string.worlds_badge_world),
                            containerColor = scheme.secondaryContainer.copy(alpha = 0.72f),
                            contentColor = scheme.onSecondaryContainer
                        )
                    }

                    Spacer(modifier = Modifier.height(AppSpacing.xxs))

                    Text(
                        text = world.folderName,
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                        color = scheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    Spacer(modifier = Modifier.height(if (isCompact) AppSpacing.xs else AppSpacing.sm))

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        PackCountBadge(
                            label = stringResource(R.string.worlds_badge_rp),
                            count = world.activeResourcePacks.size,
                            color = scheme.primary
                        )
                        PackCountBadge(
                            label = stringResource(R.string.worlds_badge_bp),
                            count = world.activeBehaviorPacks.size,
                            color = scheme.tertiary
                        )
                        if (world.fileSize > 0) {
                            Text(
                                text = world.formattedFileSize,
                                style = MaterialTheme.typography.labelSmall.tabular(),
                                fontWeight = FontWeight.Medium,
                                color = scheme.onSurfaceVariant
                            )
                        }
                    }

                    if (!isCompact && world.lastModified > 0) {
                        Spacer(modifier = Modifier.height(6.dp))
                        val dateStr = remember(world.lastModified) {
                            formatWorldModifiedDate(world.lastModified)
                        }
                        Text(
                            text = stringResource(R.string.worlds_modified, dateStr),
                            style = MaterialTheme.typography.bodySmall.tabular(),
                            color = scheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = scheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = AppSpacing.xs)
                )
            }
        }
    }
}

@Composable
fun PackCountBadge(
    label: String,
    count: Int,
    color: Color
) {
    StatusBadge(
        text = "$label $count",
        containerColor = color.copy(alpha = 0.12f),
        contentColor = color,
        borderColor = color.copy(alpha = 0.28f),
        useTabularNumerals = true
    )
}

private val worldDateFormatters = ConcurrentHashMap<Locale, DateTimeFormatter>()

/** Locale-aware medium date + short time, formatter cached per locale. */
internal fun formatWorldModifiedDate(
    epochMs: Long,
    locale: Locale = Locale.getDefault(),
    zoneId: ZoneId = ZoneId.systemDefault()
): String {
    val formatter = worldDateFormatters.computeIfAbsent(locale) {
        DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT)
            .withLocale(it)
    }
    return formatter.format(Instant.ofEpochMilli(epochMs).atZone(zoneId))
}
