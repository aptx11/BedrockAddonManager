package com.bedrock.addonsmanager.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.runtime.saveable.rememberSaveable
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.bedrock.addonsmanager.R
import com.bedrock.addonsmanager.core.curseforge.CurseForgeErrorKind
import com.bedrock.addonsmanager.core.curseforge.model.Content
import com.bedrock.addonsmanager.core.curseforge.model.ContentCategory
import com.bedrock.addonsmanager.ui.components.glassNavContentClearance
import com.bedrock.addonsmanager.ui.components.AppEmptyState
import com.bedrock.addonsmanager.ui.components.AppErrorState
import com.bedrock.addonsmanager.ui.components.AppSearchBar
import com.bedrock.addonsmanager.ui.components.AppSortMenuButton
import com.bedrock.addonsmanager.ui.components.ScrollToTopButton
import com.bedrock.addonsmanager.ui.components.ShimmerBox
import com.bedrock.addonsmanager.ui.components.rememberShimmerBrush
import com.bedrock.addonsmanager.ui.theme.AppDimens
import com.bedrock.addonsmanager.ui.theme.AppSpacing
import com.bedrock.addonsmanager.ui.theme.LocalIsAmoledBlack
import com.bedrock.addonsmanager.ui.theme.amoledSurfaceBorder
import com.bedrock.addonsmanager.ui.theme.tabular
import com.bedrock.addonsmanager.ui.viewmodel.CurseForgeBrowseViewModel
import com.bedrock.addonsmanager.ui.viewmodel.SORT_LAST_UPDATED
import com.bedrock.addonsmanager.ui.viewmodel.SORT_NAME
import com.bedrock.addonsmanager.ui.viewmodel.SORT_POPULARITY
import com.bedrock.addonsmanager.ui.viewmodel.SORT_TOTAL_DOWNLOADS
import android.icu.text.CompactDecimalFormat
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale
import kotlinx.coroutines.launch

private data class QuickClassOption(val id: Int, val labelRes: Int)

private val QUICK_CLASS_OPTIONS = listOf(
    QuickClassOption(0, R.string.cf_filter_all),
    QuickClassOption(4984, R.string.cf_filter_addons),
    QuickClassOption(6913, R.string.cf_filter_worlds),
    QuickClassOption(6929, R.string.cf_filter_textures),
    QuickClassOption(6925, R.string.cf_filter_skins),
    QuickClassOption(6940, R.string.cf_filter_scripts)
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CurseForgeBrowseScreen(
    viewModel: CurseForgeBrowseViewModel,
    onContentClick: (Int) -> Unit,
    onBack: (() -> Unit)? = null
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var searchText by rememberSaveable { mutableStateOf(uiState.query) }

    LaunchedEffect(searchText) {
        kotlinx.coroutines.delay(350)
        if (searchText != uiState.query) {
            viewModel.setQuery(searchText)
        }
    }

    val gridScrollState = rememberLazyGridState()
    val coroutineScope = rememberCoroutineScope()
    val showScrollTop by remember { derivedStateOf { gridScrollState.firstVisibleItemIndex > 1 } }

    LaunchedEffect(uiState.scrollToTopTrigger) {
        if (uiState.scrollToTopTrigger > 0) {
            gridScrollState.animateScrollToItem(0)
        }
    }

    val sortPopularityLabel = stringResource(R.string.cf_sort_popularity)
    val sortDownloadsLabel = stringResource(R.string.cf_sort_downloads)
    val sortUpdatedLabel = stringResource(R.string.cf_sort_updated)
    val sortNameLabel = stringResource(R.string.cf_sort_name)
    val sortDefaultLabel = stringResource(R.string.cf_sort_default)

    val sortOptions = remember {
        listOf(SORT_POPULARITY, SORT_TOTAL_DOWNLOADS, SORT_LAST_UPDATED, SORT_NAME)
    }

    val sortLabelFor: (String) -> String = { field ->
        when (field) {
            SORT_POPULARITY -> sortPopularityLabel
            SORT_TOTAL_DOWNLOADS -> sortDownloadsLabel
            SORT_LAST_UPDATED -> sortUpdatedLabel
            SORT_NAME -> sortNameLabel
            else -> sortDefaultLabel
        }
    }

    val activeFilterCount = uiState.categoryIds.size + uiState.gameVersions.size + (if (uiState.classId > 0) 1 else 0)
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                scrollBehavior = scrollBehavior,
                title = {
                    Column {
                        Text(
                            text = stringResource(R.string.cf_title),
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = stringResource(R.string.cf_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                },
                navigationIcon = {
                    if (onBack != null) {
                        IconButton(onClick = onBack) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = stringResource(R.string.action_back),
                                tint = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                },
                actions = {
                    AppSortMenuButton(
                        options = sortOptions,
                        selectedOption = uiState.sortField,
                        optionLabel = sortLabelFor,
                        onOptionSelected = { viewModel.setSort(it) },
                        contentDescription = stringResource(R.string.cd_sort_by, sortLabelFor(uiState.sortField)),
                        tonal = true
                    )

                    Spacer(modifier = Modifier.width(6.dp))

                    BadgedBox(
                        badge = {
                            if (activeFilterCount > 0) {
                                Badge(
                                    containerColor = MaterialTheme.colorScheme.primary,
                                    contentColor = MaterialTheme.colorScheme.onPrimary
                                ) {
                                    Text(
                                        text = activeFilterCount.toString(),
                                        style = MaterialTheme.typography.labelSmall.tabular(),
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    ) {
                        FilledTonalIconButton(
                            onClick = { viewModel.openFilterDialog() },
                            colors = IconButtonDefaults.filledTonalIconButtonColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                            )
                        ) {
                            Icon(
                                imageVector = Icons.Default.Tune,
                                contentDescription = if (activeFilterCount > 0) {
                                    stringResource(R.string.cd_filters_count, activeFilterCount)
                                } else {
                                    stringResource(R.string.cd_filters)
                                },
                                tint = if (activeFilterCount > 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(AppSpacing.sm))
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer
                )
            )
        },
        containerColor = MaterialTheme.colorScheme.background
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
        ) {
            Surface(
                color = MaterialTheme.colorScheme.background,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = AppSpacing.lg, vertical = 6.dp)
                ) {
                    AppSearchBar(
                        query = searchText,
                        onQueryChange = { searchText = it },
                        placeholder = stringResource(R.string.cf_search_hint)
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                        contentPadding = PaddingValues(horizontal = AppSpacing.xxs),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        items(
                            items = QUICK_CLASS_OPTIONS,
                            key = { it.id },
                            contentType = { "quick_class_chip" }
                        ) { option ->
                            val isSelected = uiState.classId == option.id
                            FilterChip(
                                selected = isSelected,
                                onClick = {
                                    viewModel.applyFilters(
                                        classId = option.id,
                                        categoryIds = uiState.categoryIds,
                                        gameVersions = uiState.gameVersions
                                    )
                                },
                                label = {
                                    Text(
                                        text = stringResource(option.labelRes),
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                    )
                                },
                                leadingIcon = if (isSelected) {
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
                                    selected = isSelected,
                                    borderColor = MaterialTheme.colorScheme.outlineVariant,
                                    selectedBorderColor = MaterialTheme.colorScheme.primary
                                )
                            )
                        }

                        item(key = "more_filters", contentType = "more_filters_chip") {
                            AssistChip(
                                onClick = { viewModel.openFilterDialog() },
                                label = {
                                    Text(
                                        text = if (activeFilterCount > 0) {
                                            stringResource(R.string.cf_more_filters_count, activeFilterCount)
                                        } else {
                                            stringResource(R.string.cf_more_filters)
                                        },
                                        style = MaterialTheme.typography.labelMedium.tabular()
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Default.FilterList,
                                        contentDescription = null,
                                        modifier = Modifier.size(AppDimens.iconSm),
                                        tint = if (activeFilterCount > 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                },
                                shape = MaterialTheme.shapes.small,
                                colors = AssistChipDefaults.assistChipColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceContainer,
                                    labelColor = if (activeFilterCount > 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                ),
                                border = AssistChipDefaults.assistChipBorder(
                                    enabled = true,
                                    borderColor = MaterialTheme.colorScheme.outlineVariant
                                )
                            )
                        }
                    }
                }
            }

            HorizontalDivider(
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                thickness = 1.dp
            )

            PullToRefreshBox(
                isRefreshing = uiState.isRefreshing,
                onRefresh = { viewModel.clearCacheAndRefresh() },
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                when {
                    uiState.apiKeyMissing || uiState.errorKind == CurseForgeErrorKind.API_KEY_MISSING -> {
                        AppErrorState(
                            icon = Icons.Default.KeyOff,
                            title = stringResource(R.string.cf_error_api_key_title),
                            message = stringResource(R.string.cf_error_api_key_body),
                            retryLabel = stringResource(R.string.action_check_again),
                            onRetry = { viewModel.retry() },
                            containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                            iconTint = MaterialTheme.colorScheme.onTertiaryContainer
                        )
                    }

                    uiState.isLoading && uiState.contents.isEmpty() -> {
                        CurseForgeSkeleton()
                    }

                    uiState.error != null && uiState.contents.isEmpty() -> {
                        BrowseErrorStateContent(
                            errorKind = uiState.errorKind,
                            errorMessage = uiState.error.orEmpty(),
                            retryAfterSeconds = uiState.retryAfterSeconds,
                            onRetry = { viewModel.retry() }
                        )
                    }

                    uiState.contents.isEmpty() -> {
                        AppEmptyState(
                            icon = Icons.Default.SearchOff,
                            title = stringResource(R.string.cf_empty_title),
                            subtitle = stringResource(R.string.cf_empty_subtitle)
                        ) {
                            FilledTonalButton(
                                onClick = {
                                    searchText = ""
                                    viewModel.clearFilters()
                                },
                                shape = MaterialTheme.shapes.small,
                                modifier = Modifier.heightIn(min = AppDimens.minTouchTarget)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.FilterAltOff,
                                    contentDescription = null,
                                    modifier = Modifier.size(AppDimens.iconSm + 2.dp)
                                )
                                Spacer(modifier = Modifier.width(AppSpacing.sm))
                                Text(stringResource(R.string.action_clear_filters), fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }

                    else -> {
                        val hasPagination = uiState.totalPages > 1 && uiState.contents.isNotEmpty()
                        LazyVerticalGrid(
                            columns = GridCells.Adaptive(minSize = 175.dp),
                            contentPadding = PaddingValues(
                                start = AppSpacing.lg,
                                end = AppSpacing.lg,
                                top = AppSpacing.lg,
                                bottom = if (!hasPagination) glassNavContentClearance() else AppSpacing.lg
                            ),
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                            state = gridScrollState,
                            modifier = Modifier.fillMaxSize()
                        ) {
                            items(
                                items = uiState.contents,
                                key = { it.id },
                                contentType = { "cf_content_card" }
                            ) { content ->
                                CurseForgeContentCard(
                                    content = content,
                                    onClick = { onContentClick(content.id) },
                                    modifier = Modifier.animateItem()
                                )
                            }
                        }
                    }
                }

                // Progressive top loading indicator while switching pages/filters with existing results
                if (uiState.isLoading && uiState.contents.isNotEmpty()) {
                    LinearProgressIndicator(
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .align(Alignment.TopCenter)
                    )
                }

                if (uiState.error != null && uiState.contents.isNotEmpty()) {
                    val inlineMessage = if (uiState.errorKind == CurseForgeErrorKind.RATE_LIMITED) {
                        stringResource(R.string.cf_error_rate_limit_body, uiState.retryAfterSeconds ?: 60)
                    } else if (uiState.errorKind == CurseForgeErrorKind.NO_INTERNET) {
                        stringResource(R.string.cf_error_offline_title)
                    } else {
                        uiState.error.orEmpty()
                    }
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = MaterialTheme.shapes.medium,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.4f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(AppSpacing.lg)
                            .align(Alignment.BottomCenter)
                    ) {
                        Row(
                            modifier = Modifier.padding(AppSpacing.md),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = if (uiState.errorKind == CurseForgeErrorKind.NO_INTERNET) {
                                    Icons.Default.WifiOff
                                } else {
                                    Icons.Default.ErrorOutline
                                },
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.size(AppDimens.iconMd)
                            )
                            Spacer(modifier = Modifier.width(AppSpacing.sm))
                            Text(
                                text = inlineMessage,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(
                                onClick = { viewModel.retry() },
                                colors = ButtonDefaults.textButtonColors(
                                    contentColor = MaterialTheme.colorScheme.onErrorContainer
                                )
                            ) {
                                Text(stringResource(R.string.action_retry), fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                val hasPagination = uiState.totalPages > 1 && uiState.contents.isNotEmpty()
                ScrollToTopButton(
                    visible = showScrollTop && uiState.contents.isNotEmpty(),
                    onClick = { coroutineScope.launch { gridScrollState.animateScrollToItem(0) } },
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(
                            end = 16.dp,
                            bottom = when {
                                uiState.error != null && uiState.contents.isNotEmpty() -> 78.dp
                                !hasPagination -> glassNavContentClearance()
                                else -> 16.dp
                            }
                        )
                )
            }

            if (uiState.totalPages > 1 && uiState.contents.isNotEmpty()) {
                Box(
                    modifier = Modifier.padding(bottom = glassNavContentClearance(extra = 0.dp))
                ) {
                    PaginationFooter(
                        currentPage = uiState.currentPage,
                        totalPages = uiState.totalPages,
                        isLoading = uiState.isLoading,
                        onPrev = { viewModel.prevPage() },
                        onNext = { viewModel.nextPage() }
                    )
                }
            }
        }
    }

    if (uiState.filterDialogOpen) {
        FilterBottomSheet(
            categories = uiState.categories,
            gameVersions = uiState.gameVersionList,
            selectedClassId = uiState.classId,
            selectedCategoryIds = uiState.categoryIds,
            selectedGameVersions = uiState.gameVersions,
            onApply = { classId, categoryIds, gameVersions ->
                viewModel.applyFilters(classId, categoryIds, gameVersions)
            },
            onClear = { viewModel.clearFilters() },
            onDismiss = { viewModel.closeFilterDialog() }
        )
    }
}

@Composable
private fun BrowseErrorStateContent(
    errorKind: CurseForgeErrorKind?,
    errorMessage: String,
    retryAfterSeconds: Int?,
    onRetry: () -> Unit
) {
    when (errorKind) {
        CurseForgeErrorKind.NO_INTERNET -> AppErrorState(
            icon = Icons.Default.WifiOff,
            title = stringResource(R.string.cf_error_offline_title),
            message = stringResource(R.string.cf_error_offline_body),
            retryLabel = stringResource(R.string.action_retry),
            onRetry = onRetry
        )
        CurseForgeErrorKind.RATE_LIMITED -> AppErrorState(
            icon = Icons.Default.HourglassTop,
            title = stringResource(R.string.cf_error_rate_limit_title),
            message = stringResource(R.string.cf_error_rate_limit_body, retryAfterSeconds ?: 60),
            retryLabel = stringResource(R.string.action_try_again),
            onRetry = onRetry,
            containerColor = MaterialTheme.colorScheme.tertiaryContainer,
            iconTint = MaterialTheme.colorScheme.onTertiaryContainer
        )
        CurseForgeErrorKind.AUTH_REJECTED -> AppErrorState(
            icon = Icons.Default.KeyOff,
            title = stringResource(R.string.cf_error_auth_title),
            message = errorMessage,
            retryLabel = stringResource(R.string.action_try_again),
            onRetry = onRetry
        )
        else -> AppErrorState(
            icon = Icons.Default.CloudOff,
            title = stringResource(R.string.cf_error_connect_title),
            message = errorMessage,
            retryLabel = stringResource(R.string.action_try_again),
            onRetry = onRetry
        )
    }
}

@Composable
fun CurseForgeContentCard(
    content: Content,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isAmoled = LocalIsAmoledBlack.current
    val amoledBorder = amoledSurfaceBorder(subtle = true)
    val scheme = MaterialTheme.colorScheme
    val context = LocalContext.current

    ElevatedCard(
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.elevatedCardColors(
            containerColor = scheme.surfaceContainerLow
        ),
        elevation = CardDefaults.elevatedCardElevation(
            defaultElevation = if (isAmoled) 0.dp else 1.dp,
            pressedElevation = 3.dp
        ),
        modifier = modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onClick)
    ) {
        Surface(
            color = Color.Transparent,
            shape = MaterialTheme.shapes.medium,
            border = amoledBorder
        ) {
            Column {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(130.dp)
                        .background(scheme.surfaceContainerHigh),
                    contentAlignment = Alignment.Center
                ) {
                    if (content.logo?.thumbnailUrl != null) {
                        AsyncImage(
                            model = remember(content.logo.thumbnailUrl) {
                                ImageRequest.Builder(context)
                                    .data(content.logo.thumbnailUrl)
                                    .size(380, 280)
                                    .crossfade(true)
                                    .build()
                            },
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Default.Extension,
                            contentDescription = null,
                            tint = scheme.primary.copy(alpha = 0.6f),
                            modifier = Modifier.size(44.dp)
                        )
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(
                                        Color.Transparent,
                                        Color.Black.copy(alpha = 0.52f)
                                    ),
                                    startY = 60f
                                )
                            )
                    )

                    val firstCategory = content.categoriesSafe.firstOrNull()?.name
                    if (!firstCategory.isNullOrBlank()) {
                        Surface(
                            shape = MaterialTheme.shapes.small,
                            color = Color.Black.copy(alpha = 0.72f),
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(AppSpacing.sm)
                        ) {
                            Text(
                                text = firstCategory,
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(AppSpacing.md)
                ) {
                    Text(
                        text = content.name ?: stringResource(R.string.cf_unknown_mod),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = scheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    Spacer(modifier = Modifier.height(AppSpacing.xxs))

                    val authorName = content.authorsSafe.firstOrNull()?.name ?: stringResource(R.string.cf_unknown_author)
                    Text(
                        text = stringResource(R.string.cf_by_author, authorName),
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    content.summary?.let { summary ->
                        if (summary.isNotBlank()) {
                            Spacer(modifier = Modifier.height(AppSpacing.xs))
                            Text(
                                text = summary,
                                style = MaterialTheme.typography.bodySmall,
                                color = scheme.onSurfaceVariant.copy(alpha = 0.85f),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Download,
                                contentDescription = null,
                                tint = scheme.primary,
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = formatDownloadCount(content.downloadCount),
                                style = MaterialTheme.typography.labelSmall.tabular(),
                                fontWeight = FontWeight.Medium,
                                color = scheme.onSurfaceVariant
                            )
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs)
                        ) {
                            Icon(
                                imageVector = Icons.Default.ThumbUp,
                                contentDescription = null,
                                tint = scheme.tertiary,
                                modifier = Modifier.size(12.dp)
                            )
                            Text(
                                text = formatDownloadCount(content.thumbsUpCount),
                                style = MaterialTheme.typography.labelSmall.tabular(),
                                fontWeight = FontWeight.Medium,
                                color = scheme.onSurfaceVariant
                            )
                        }

                        content.dateModified?.let { date ->
                            val shortDate = remember(date) { formatIsoDateShort(date) }
                            Text(
                                text = shortDate,
                                style = MaterialTheme.typography.labelSmall.tabular(),
                                fontWeight = FontWeight.Normal,
                                color = scheme.onSurfaceVariant,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun PaginationFooter(
    currentPage: Int,
    totalPages: Int,
    isLoading: Boolean,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        tonalElevation = if (LocalIsAmoledBlack.current) 0.dp else 3.dp,
        modifier = modifier.fillMaxWidth()
    ) {
        Column {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = AppSpacing.lg, vertical = AppSpacing.sm),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilledTonalButton(
                    onClick = onPrev,
                    enabled = currentPage > 0 && !isLoading,
                    shape = MaterialTheme.shapes.small,
                    contentPadding = PaddingValues(horizontal = AppSpacing.md, vertical = 6.dp),
                    modifier = Modifier.heightIn(min = AppDimens.minTouchTarget)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                        contentDescription = null,
                        modifier = Modifier.size(AppDimens.iconSm + 2.dp)
                    )
                    Spacer(modifier = Modifier.width(AppSpacing.xs))
                    Text(stringResource(R.string.action_previous), style = MaterialTheme.typography.labelMedium)
                }

                Text(
                    text = stringResource(R.string.cf_page_indicator, currentPage + 1, totalPages),
                    style = MaterialTheme.typography.bodyMedium.tabular(),
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )

                FilledTonalButton(
                    onClick = onNext,
                    enabled = currentPage < totalPages - 1 && !isLoading,
                    shape = MaterialTheme.shapes.small,
                    contentPadding = PaddingValues(horizontal = AppSpacing.md, vertical = 6.dp),
                    modifier = Modifier.heightIn(min = AppDimens.minTouchTarget)
                ) {
                    Text(stringResource(R.string.action_next), style = MaterialTheme.typography.labelMedium)
                    Spacer(modifier = Modifier.width(AppSpacing.xs))
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = null,
                        modifier = Modifier.size(AppDimens.iconSm + 2.dp)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun FilterBottomSheet(
    categories: List<ContentCategory>,
    gameVersions: List<String>,
    selectedClassId: Int,
    selectedCategoryIds: Set<Int>,
    selectedGameVersions: Set<String>,
    onApply: (Int, Set<Int>, Set<String>) -> Unit,
    onClear: () -> Unit,
    onDismiss: () -> Unit
) {
    var localClassId by remember { mutableIntStateOf(selectedClassId) }
    var localCategoryIds by remember { mutableStateOf(selectedCategoryIds) }
    var localGameVersions by remember { mutableStateOf(selectedGameVersions) }
    var showAllVersions by remember { mutableStateOf(false) }

    val filteredCategories = remember(categories, localClassId) {
        if (localClassId == 0) categories.filter { it.classId == 0 || it.parentCategoryId == 0 }
        else categories.filter { it.parentCategoryId == localClassId }
    }

    val displayedVersions = if (showAllVersions) gameVersions else gameVersions.take(16)
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        shape = MaterialTheme.shapes.extraLarge
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = AppSpacing.xl)
                .padding(bottom = AppSpacing.xl)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.lg)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.cf_filter_sheet_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )

                TextButton(
                    onClick = {
                        localClassId = 0
                        localCategoryIds = emptySet()
                        localGameVersions = emptySet()
                        onClear()
                    }
                ) {
                    Text(stringResource(R.string.action_reset_all), color = MaterialTheme.colorScheme.primary)
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
                Text(
                    text = stringResource(R.string.cf_filter_content_type),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                    verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)
                ) {
                    QUICK_CLASS_OPTIONS.forEach { option ->
                        val isSelected = localClassId == option.id
                        FilterChip(
                            selected = isSelected,
                            onClick = { localClassId = option.id },
                            label = {
                                Text(
                                    text = stringResource(option.labelRes),
                                    style = MaterialTheme.typography.labelMedium
                                )
                            },
                            leadingIcon = if (isSelected) {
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
                                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                            )
                        )
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            if (gameVersions.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
                    Text(
                        text = stringResource(R.string.cf_filter_mc_version),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                        verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)
                    ) {
                        displayedVersions.forEach { version ->
                            val isSelected = localGameVersions.contains(version)
                            FilterChip(
                                selected = isSelected,
                                onClick = {
                                    localGameVersions = if (isSelected) {
                                        localGameVersions - version
                                    } else {
                                        localGameVersions + version
                                    }
                                },
                                label = {
                                    Text(
                                        text = version,
                                        style = MaterialTheme.typography.labelSmall.tabular()
                                    )
                                },
                                leadingIcon = if (isSelected) {
                                    {
                                        Icon(
                                            imageVector = Icons.Default.Check,
                                            contentDescription = null,
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                } else null,
                                shape = MaterialTheme.shapes.small,
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                                )
                            )
                        }
                    }

                    if (gameVersions.size > 16 && !showAllVersions) {
                        TextButton(
                            onClick = { showAllVersions = true },
                            contentPadding = PaddingValues(0.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.cf_show_all_versions, gameVersions.size),
                                style = MaterialTheme.typography.labelMedium.tabular(),
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }

            if (filteredCategories.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
                    Text(
                        text = stringResource(R.string.cf_filter_categories),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                        verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)
                    ) {
                        filteredCategories.take(30).forEach { category ->
                            category.name?.let { name ->
                                val isSelected = localCategoryIds.contains(category.id)
                                FilterChip(
                                    selected = isSelected,
                                    onClick = {
                                        localCategoryIds = if (isSelected) {
                                            localCategoryIds - category.id
                                        } else {
                                            localCategoryIds + category.id
                                        }
                                    },
                                    label = {
                                        Text(
                                            text = name,
                                            style = MaterialTheme.typography.labelSmall
                                        )
                                    },
                                    leadingIcon = if (isSelected) {
                                        {
                                            Icon(
                                                imageVector = Icons.Default.Check,
                                                contentDescription = null,
                                                modifier = Modifier.size(14.dp)
                                            )
                                        }
                                    } else null,
                                    shape = MaterialTheme.shapes.small,
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                                    )
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(AppSpacing.sm))

            Button(
                onClick = { onApply(localClassId, localCategoryIds, localGameVersions) },
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = AppDimens.minTouchTarget),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                )
            ) {
                Text(stringResource(R.string.action_apply_filters), style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

private fun formatDownloadCount(count: Long): String =
    CompactDecimalFormat.getInstance(Locale.getDefault(), CompactDecimalFormat.CompactStyle.SHORT)
        .apply { maximumFractionDigits = 1 }
        .format(count)

/** Localized short date from an ISO-8601 timestamp; raw value on parse failure. */
internal fun formatIsoDateShort(isoDate: String, locale: Locale = Locale.getDefault()): String =
    runCatching {
        DateTimeFormatter.ofLocalizedDate(FormatStyle.SHORT)
            .withLocale(locale)
            .format(LocalDate.parse(isoDate.take(10)))
    }.getOrDefault(isoDate.substringBefore('T'))

@Composable
private fun CurseForgeSkeleton() {
    val brush = rememberShimmerBrush()
    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 175.dp),
        contentPadding = PaddingValues(AppSpacing.lg),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        items(
            count = 6,
            key = { "cf_skeleton_$it" },
            contentType = { "cf_skeleton" }
        ) {
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                shape = MaterialTheme.shapes.medium,
                border = amoledSurfaceBorder(subtle = true),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column {
                    ShimmerBox(
                        shape = MaterialTheme.shapes.medium,
                        brush = brush,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(130.dp)
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(AppSpacing.md),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        ShimmerBox(
                            shape = MaterialTheme.shapes.small,
                            brush = brush,
                            modifier = Modifier
                                .fillMaxWidth(0.75f)
                                .height(16.dp)
                        )
                        ShimmerBox(
                            shape = MaterialTheme.shapes.small,
                            brush = brush,
                            modifier = Modifier
                                .fillMaxWidth(0.5f)
                                .height(12.dp)
                        )
                        ShimmerBox(
                            shape = MaterialTheme.shapes.small,
                            brush = brush,
                            modifier = Modifier
                                .fillMaxWidth(0.9f)
                                .height(12.dp)
                        )
                    }
                }
            }
        }
    }
}
