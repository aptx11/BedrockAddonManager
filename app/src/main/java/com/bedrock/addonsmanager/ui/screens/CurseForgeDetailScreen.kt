package com.bedrock.addonsmanager.ui.screens

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.bedrock.addonsmanager.R
import com.bedrock.addonsmanager.core.curseforge.model.Content
import com.bedrock.addonsmanager.core.curseforge.model.ContentFile
import com.bedrock.addonsmanager.core.curseforge.model.ContentScreenshot
import com.bedrock.addonsmanager.ui.components.AppErrorState
import com.bedrock.addonsmanager.ui.components.ShimmerBox
import com.bedrock.addonsmanager.ui.components.rememberShimmerBrush
import com.bedrock.addonsmanager.ui.theme.AppDimens
import com.bedrock.addonsmanager.ui.theme.AppSpacing
import com.bedrock.addonsmanager.ui.theme.LocalIsAmoledBlack
import com.bedrock.addonsmanager.ui.theme.amoledSurfaceBorder
import com.bedrock.addonsmanager.ui.theme.tabular
import com.bedrock.addonsmanager.ui.viewmodel.CurseForgeDetailViewModel
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CurseForgeDetailScreen(
    viewModel: CurseForgeDetailViewModel,
    contentId: Int,
    onBack: () -> Unit,
    onInstallComplete: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val hapticFeedback = LocalHapticFeedback.current
    var showFilePicker by remember { mutableStateOf(false) }
    var showDownloadDisabledDialog by remember { mutableStateOf(false) }
    var selectedFile by remember { mutableStateOf<ContentFile?>(null) }
    var selectedVideoId by remember { mutableStateOf<String?>(null) }
    var showVideoDialog by remember { mutableStateOf(false) }
    var isHeroExpanded by remember { mutableStateOf(true) }
    val installSuccessPrefix = stringResource(R.string.cf_detail_install_success_prefix)

    LaunchedEffect(uiState.installResult) {
        val result = uiState.installResult ?: return@LaunchedEffect
        hapticFeedback.performHapticFeedback(HapticFeedbackType.LongPress)
        val message = buildString {
            append(installSuccessPrefix)
            if (result.resourcePacks > 0) append(" ${result.resourcePacks} RP")
            if (result.behaviorPacks > 0) append(" ${result.behaviorPacks} BP")
            if (result.skinPacks > 0) append(" ${result.skinPacks} SP")
            if (result.worlds > 0) append(" ${result.worlds} worlds")
        }
        snackbarHostState.showSnackbar(message)
        viewModel.clearInstallState()
        onInstallComplete()
    }

    LaunchedEffect(uiState.installError) {
        val error = uiState.installError ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(error)
        viewModel.clearInstallState()
    }

    LaunchedEffect(uiState.thirdPartyDownloadDisabled) {
        if (uiState.thirdPartyDownloadDisabled) {
            showDownloadDisabledDialog = true
            viewModel.clearInstallState()
        }
    }

    LaunchedEffect(contentId) {
        viewModel.loadContent(contentId)
    }

    val content = uiState.content
    val descriptionHtml = uiState.descriptionHtml
    val files = uiState.files
    val screenshots = remember(content) { content?.screenshotsSafe?.distinctBy { it.id } ?: emptyList() }
    val videoIds = uiState.videoIds
    val downloadingFileId = uiState.downloadingFileId
    val downloadProgressState = viewModel.downloadProgress.collectAsStateWithLifecycle()
    var selectedTab by rememberSaveable(contentId) { mutableIntStateOf(0) }

    val onVideoClick = { videoId: String ->
        selectedVideoId = videoId
        showVideoDialog = true
    }

    val onFileClick = { file: ContentFile ->
        selectedFile = file
        showFilePicker = true
    }

    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            TopAppBar(
                scrollBehavior = scrollBehavior,
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.action_back),
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                },
                title = {
                    Text(
                        text = content?.name ?: stringResource(R.string.cf_detail_title_fallback),
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                actions = {
                    content?.links?.websiteUrl?.let { url ->
                        IconButton(onClick = { openInBrowser(url, context) }) {
                            Icon(
                                imageVector = Icons.Default.OpenInBrowser,
                                contentDescription = stringResource(R.string.cd_open_in_browser),
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer
                )
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            AnimatedVisibility(
                visible = uiState.installInProgress,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    tonalElevation = if (LocalIsAmoledBlack.current) 0.dp else 6.dp,
                    border = amoledSurfaceBorder(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = AppSpacing.lg, vertical = AppSpacing.md),
                        verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = stringResource(
                                    if (downloadProgressState.value >= 75) R.string.cf_detail_extracting
                                    else R.string.cf_detail_downloading
                                ),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)
                            ) {
                                Text(
                                    text = "${downloadProgressState.value}%",
                                    style = MaterialTheme.typography.bodyMedium.tabular(),
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                TextButton(
                                    onClick = { viewModel.cancelDownload() },
                                    contentPadding = PaddingValues(horizontal = AppSpacing.sm, vertical = 0.dp)
                                ) {
                                    Text(
                                        text = stringResource(R.string.action_cancel),
                                        color = MaterialTheme.colorScheme.error,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                        LinearProgressIndicator(
                            progress = { (downloadProgressState.value / 100f).coerceIn(0f, 1f) },
                            color = MaterialTheme.colorScheme.primary,
                            trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(CircleShape)
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        when {
            uiState.isLoading && content == null -> {
                DetailSkeleton(modifier = Modifier.padding(innerPadding))
            }
            content == null && uiState.error != null -> {
                AppErrorState(
                    icon = Icons.Default.CloudOff,
                    title = stringResource(R.string.cf_detail_load_error),
                    message = when (uiState.errorKind) {
                        com.bedrock.addonsmanager.core.curseforge.CurseForgeErrorKind.NO_INTERNET ->
                            stringResource(R.string.cf_error_offline_body)
                        com.bedrock.addonsmanager.core.curseforge.CurseForgeErrorKind.RATE_LIMITED ->
                            stringResource(
                                R.string.cf_error_rate_limit_body,
                                uiState.retryAfterSeconds ?: 60
                            )
                        com.bedrock.addonsmanager.core.curseforge.CurseForgeErrorKind.API_KEY_MISSING ->
                            stringResource(R.string.cf_error_api_key_body)
                        else -> uiState.error ?: stringResource(R.string.cf_detail_load_error)
                    },
                    onRetry = { viewModel.retry() },
                    modifier = Modifier.padding(innerPadding)
                )
            }
            content != null -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    ModHeroCard(
                        content = content,
                        files = files,
                        isExpanded = isHeroExpanded,
                        installInProgress = uiState.installInProgress,
                        onToggleExpand = { isHeroExpanded = !isHeroExpanded },
                        onInstallLatest = {
                            val latest = content.latestFilesSafe.firstOrNull() ?: files.firstOrNull()
                            if (latest != null) {
                                onFileClick(latest)
                            } else {
                                selectedTab = 1
                            }
                        },
                        onViewFiles = { selectedTab = 1 }
                    )

                    SingleChoiceSegmentedButtonRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = AppSpacing.lg, vertical = AppSpacing.sm)
                    ) {
                        val mediaCount = screenshots.size + videoIds.size
                        val tabs = listOf(
                            Triple(0, stringResource(R.string.cf_detail_tab_overview), Icons.Default.Description),
                            Triple(
                                1,
                                if (files.isNotEmpty()) stringResource(R.string.cf_detail_tab_files_count, files.size)
                                else stringResource(R.string.cf_detail_tab_files),
                                Icons.Default.FolderZip
                            ),
                            Triple(
                                2,
                                if (mediaCount > 0) stringResource(R.string.cf_detail_tab_media_count, mediaCount)
                                else stringResource(R.string.cf_detail_tab_media),
                                Icons.Default.PhotoLibrary
                            )
                        )
                        tabs.forEachIndexed { index, (tabIndex, label, icon) ->
                            SegmentedButton(
                                selected = selectedTab == tabIndex,
                                onClick = { selectedTab = tabIndex },
                                shape = SegmentedButtonDefaults.itemShape(index = index, count = tabs.size),
                                icon = {
                                    SegmentedButtonDefaults.Icon(active = selectedTab == tabIndex) {
                                        Icon(icon, contentDescription = null, modifier = Modifier.size(AppDimens.iconSm))
                                    }
                                },
                                label = {
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelMedium.tabular(),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                    ) {
                        when (selectedTab) {
                            0 -> DescriptionTab(html = descriptionHtml)
                            1 -> FilesTab(
                                files = files,
                                downloadingFileId = downloadingFileId,
                                downloadProgress = { downloadProgressState.value },
                                onFileClick = onFileClick
                            )
                            2 -> GalleryTab(
                                screenshots = screenshots,
                                videoIds = videoIds,
                                onVideoClick = onVideoClick
                            )
                        }
                    }
                }
            }
            else -> {
                AppErrorState(
                    icon = Icons.Default.CloudOff,
                    title = stringResource(R.string.cf_detail_load_error),
                    message = stringResource(R.string.cf_detail_not_found),
                    onRetry = { viewModel.retry() },
                    modifier = Modifier.padding(innerPadding)
                )
            }
        }
    }

    if (showDownloadDisabledDialog) {
        val fallbackUrl = content?.links?.websiteUrl ?: "https://www.curseforge.com/minecraft-bedrock"
        AlertDialog(
            onDismissRequest = { showDownloadDisabledDialog = false },
            icon = {
                Icon(
                    imageVector = Icons.Default.Lock,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(28.dp)
                )
            },
            title = {
                Text(
                    stringResource(R.string.cf_detail_third_party_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            },
            text = {
                Text(
                    text = stringResource(R.string.cf_detail_third_party_body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDownloadDisabledDialog = false
                        openInBrowser(fallbackUrl, context)
                    },
                    shape = MaterialTheme.shapes.small
                ) {
                    Icon(Icons.Default.OpenInBrowser, contentDescription = null, modifier = Modifier.size(AppDimens.iconSm))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.action_open_in_browser), fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDownloadDisabledDialog = false }) {
                    Text(stringResource(R.string.action_cancel), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            },
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
            shape = MaterialTheme.shapes.extraLarge
        )
    }

    if (showVideoDialog) {
        selectedVideoId?.let { videoId ->
            YouTubeVideoDialog(videoId = videoId, onDismiss = { showVideoDialog = false })
        }
    }

    if (showFilePicker) {
        selectedFile?.let { file ->
            FilePickerBottomSheet(
                file = file,
                onDismiss = { showFilePicker = false },
                onDownload = { viewModel.downloadAndInstall(file) }
            )
        }
    }
}

@Composable
fun ModHeroCard(
    content: Content,
    files: List<ContentFile>,
    isExpanded: Boolean,
    installInProgress: Boolean,
    onToggleExpand: () -> Unit,
    onInstallLatest: () -> Unit,
    onViewFiles: () -> Unit
) {
    val context = LocalContext.current
    val heroShape = MaterialTheme.shapes.large.copy(
        topStart = CornerSize(0.dp),
        topEnd = CornerSize(0.dp)
    )
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = heroShape,
        border = amoledSurfaceBorder(),
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceContainerHighest,
                    modifier = Modifier.size(if (isExpanded) 68.dp else 48.dp)
                ) {
                    if (content.logo?.thumbnailUrl != null) {
                        AsyncImage(
                            model = remember(content.logo.thumbnailUrl) {
                                ImageRequest.Builder(context)
                                    .data(content.logo.thumbnailUrl)
                                    .size(204, 204)
                                    .crossfade(true)
                                    .build()
                            },
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.Extension,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(if (isExpanded) 36.dp else 26.dp)
                            )
                        }
                    }
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(AppSpacing.xxs)
                ) {
                    Text(
                        text = content.name ?: stringResource(R.string.cf_unknown_mod),
                        style = if (isExpanded) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = if (isExpanded) 2 else 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    val author = content.authorsSafe.firstOrNull()?.name ?: stringResource(R.string.cf_unknown_author)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Person,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = author,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                IconButton(onClick = onToggleExpand) {
                    Icon(
                        imageVector = if (isExpanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                        contentDescription = stringResource(
                            if (isExpanded) R.string.cd_collapse_header else R.string.cd_expand_header
                        ),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (isExpanded) {
                val heroCategories = remember(content.categoriesSafe) {
                    content.categoriesSafe.distinctBy { it.id }.take(4)
                }
                if (heroCategories.isNotEmpty()) {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        items(
                            items = heroCategories,
                            key = { it.id },
                            contentType = { "category_badge" }
                        ) { cat ->
                            cat.name?.let { name ->
                                Surface(
                                    shape = MaterialTheme.shapes.extraSmall,
                                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                                ) {
                                    Text(
                                        text = name,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                content.summary?.let { summary ->
                    if (summary.isNotBlank()) {
                        Text(
                            text = summary,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)
                ) {
                    MetricTile(
                        modifier = Modifier.weight(1f),
                        icon = Icons.Default.Download,
                        label = stringResource(R.string.cf_detail_metric_downloads),
                        value = formatCount(content.downloadCount)
                    )
                    MetricTile(
                        modifier = Modifier.weight(1f),
                        icon = Icons.Default.ThumbUp,
                        label = stringResource(R.string.cf_detail_metric_likes),
                        value = formatCount(content.thumbsUpCount)
                    )
                    MetricTile(
                        modifier = Modifier.weight(1f),
                        icon = Icons.Default.FolderZip,
                        label = stringResource(R.string.cf_detail_metric_files),
                        value = files.size.toString()
                    )
                    content.dateModified?.let { date ->
                        val shortDate = remember(date) {
                            formatIsoDateShort(date)
                        }
                        MetricTile(
                            modifier = Modifier.weight(1f),
                            icon = Icons.Default.Schedule,
                            label = stringResource(R.string.cf_detail_metric_updated),
                            value = shortDate
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = onInstallLatest,
                    enabled = !installInProgress,
                    shape = MaterialTheme.shapes.small,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = AppDimens.minTouchTarget)
                ) {
                    Icon(
                        imageVector = Icons.Default.Download,
                        contentDescription = null,
                        modifier = Modifier.size(AppDimens.iconSm + 2.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(if (installInProgress) R.string.action_installing else R.string.action_install_latest),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                }

                OutlinedButton(
                    onClick = onViewFiles,
                    shape = MaterialTheme.shapes.small,
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = MaterialTheme.colorScheme.primary
                    ),
                    border = ButtonDefaults.outlinedButtonBorder(enabled = true).copy(
                        brush = SolidColor(MaterialTheme.colorScheme.outlineVariant)
                    ),
                    modifier = Modifier.heightIn(min = AppDimens.minTouchTarget)
                ) {
                    Text(
                        text = stringResource(R.string.cf_detail_tab_files_count, files.size),
                        style = MaterialTheme.typography.labelLarge.tabular(),
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

@Composable
fun MetricTile(
    modifier: Modifier = Modifier,
    icon: ImageVector,
    label: String,
    value: String
) {
    Surface(
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = amoledSurfaceBorder(subtle = true),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(vertical = AppSpacing.sm, horizontal = AppSpacing.xs),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(15.dp)
            )
            Spacer(modifier = Modifier.height(AppSpacing.xxs))
            Text(
                text = value,
                style = MaterialTheme.typography.labelSmall.tabular(),
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Normal,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun DescriptionTab(html: String?) {
    val colorScheme = MaterialTheme.colorScheme
    val backgroundColor = colorScheme.background
    val surfaceColor = colorScheme.surfaceContainer
    val textColor = colorScheme.onBackground
    val headingColor = colorScheme.onSurface
    val linkColor = colorScheme.primary
    val borderColor = colorScheme.outlineVariant

    if (html.isNullOrBlank()) {
        Card(
            shape = MaterialTheme.shapes.large,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
            border = amoledSurfaceBorder(),
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Info,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(36.dp)
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    stringResource(R.string.cf_detail_no_description),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        }
    } else {
        val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
        val fontScale = LocalDensity.current.fontScale
        val themedHtml = remember(html, backgroundColor, surfaceColor, textColor, headingColor, linkColor, borderColor, isRtl) {
            processHtmlForTheme(
                html = html,
                bgColor = backgroundColor.toHexString(),
                surfaceColor = surfaceColor.toHexString(),
                textColor = textColor.toHexString(),
                headingColor = headingColor.toHexString(),
                linkColor = linkColor.toHexString(),
                borderColor = borderColor.toHexString(),
                isRtl = isRtl
            )
        }
        // Guard against AndroidView.update reloading (and resetting scroll)
        // on every recomposition; only reload when the HTML actually changes.
        val lastLoadedHtml = remember { mutableStateOf<String?>(null) }

        AndroidView(
            factory = { ctx ->
                WebView(ctx).apply {
                    settings.javaScriptEnabled = false
                    settings.loadWithOverviewMode = true
                    settings.useWideViewPort = false
                    settings.setSupportZoom(true)
                    settings.builtInZoomControls = true
                    settings.displayZoomControls = false
                    settings.textZoom = (fontScale * 100).toInt().coerceIn(50, 300)
                    settings.domStorageEnabled = true
                    setBackgroundColor(0)

                    webViewClient = object : WebViewClient() {
                        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                            val url = request.url?.toString() ?: return false
                            if (url.startsWith("http://") || url.startsWith("https://")) {
                                openInBrowser(url, ctx)
                                return true
                            }
                            return false
                        }
                    }
                    lastLoadedHtml.value = themedHtml
                    loadDataWithBaseURL("https://www.curseforge.com", themedHtml, "text/html", "UTF-8", null)
                }
            },
            update = { webView ->
                webView.settings.textZoom = (fontScale * 100).toInt().coerceIn(50, 300)
                if (lastLoadedHtml.value != themedHtml) {
                    lastLoadedHtml.value = themedHtml
                    webView.loadDataWithBaseURL("https://www.curseforge.com", themedHtml, "text/html", "UTF-8", null)
                }
            },
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
        )
    }
}

@Composable
fun FilesTab(
    files: List<ContentFile>,
    downloadingFileId: Int?,
    downloadProgress: () -> Int,
    onFileClick: (ContentFile) -> Unit
) {
    if (files.isEmpty()) {
        Card(
            shape = MaterialTheme.shapes.large,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
            border = amoledSurfaceBorder(),
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(32.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(
                    imageVector = Icons.Default.FolderOff,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(36.dp)
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = stringResource(R.string.cf_detail_no_files),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        }
    } else {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = AppSpacing.lg, vertical = AppSpacing.md),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(
                items = files,
                key = { it.id },
                contentType = { "cf_file_item" }
            ) { file ->
                FileItemCard(
                    file = file,
                    isDownloading = downloadingFileId == file.id,
                    downloadProgress = if (downloadingFileId == file.id) downloadProgress() else 0,
                    onClick = { onFileClick(file) },
                    modifier = Modifier.animateItem()
                )
            }
        }
    }
}

@Composable
fun FileItemCard(
    file: ContentFile,
    isDownloading: Boolean,
    downloadProgress: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    ElevatedCard(
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.elevatedCardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ),
        elevation = CardDefaults.elevatedCardElevation(
            defaultElevation = if (LocalIsAmoledBlack.current) 0.dp else 1.dp,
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
            border = amoledSurfaceBorder()
        ) {
            ListItem(
                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                leadingContent = {
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.size(44.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.FolderZip,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }
                },
                headlineContent = {
                    Text(
                        text = file.displayName ?: file.fileName ?: stringResource(R.string.cf_detail_file_fallback, file.id),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                supportingContent = {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (file.fileSize > 0) {
                                Text(
                                    text = file.formattedFileSize,
                                    style = MaterialTheme.typography.bodySmall.tabular(),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            file.fileDate?.let { date ->
                                val shortDate = remember(date) {
                                    formatIsoDateShort(date)
                                }
                                Text(
                                    text = shortDate,
                                    style = MaterialTheme.typography.bodySmall.tabular(),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        if (file.gameVersionsSafe.isNotEmpty()) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                file.gameVersionsSafe.take(3).forEach { ver ->
                                    Surface(
                                        shape = MaterialTheme.shapes.extraSmall,
                                        color = MaterialTheme.colorScheme.surfaceContainerHighest
                                    ) {
                                        Text(
                                            text = ver,
                                            style = MaterialTheme.typography.labelSmall.tabular(),
                                            fontWeight = FontWeight.Normal,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                                        )
                                    }
                                }
                                if (file.gameVersionsSafe.size > 3) {
                                    Text(
                                        text = "+${file.gameVersionsSafe.size - 3}",
                                        style = MaterialTheme.typography.labelSmall.tabular(),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                },
                trailingContent = {
                    when {
                        isDownloading -> {
                            CircularProgressIndicator(
                                progress = { (downloadProgress / 100f).coerceIn(0f, 1f) },
                                color = MaterialTheme.colorScheme.primary,
                                strokeWidth = 3.dp,
                                modifier = Modifier.size(32.dp)
                            )
                        }
                        file.downloadUrl.isNullOrBlank() -> {
                            FilledTonalIconButton(
                                onClick = onClick,
                                colors = IconButtonDefaults.filledTonalIconButtonColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                                )
                            ) {
                                Icon(
                                    imageVector = Icons.Default.DownloadForOffline,
                                    contentDescription = stringResource(R.string.cd_try_install),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(AppDimens.iconSm + 2.dp)
                                )
                            }
                        }
                        else -> {
                            FilledTonalButton(
                                onClick = onClick,
                                shape = MaterialTheme.shapes.small,
                                colors = ButtonDefaults.filledTonalButtonColors(
                                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                                ),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                                modifier = Modifier.heightIn(min = AppDimens.minTouchTarget)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Download,
                                    contentDescription = null,
                                    modifier = Modifier.size(AppDimens.iconSm)
                                )
                                Spacer(modifier = Modifier.width(AppSpacing.xs))
                                Text(
                                    text = stringResource(R.string.action_install),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            )
        }
    }
}

@Composable
fun GalleryTab(
    screenshots: List<ContentScreenshot>,
    videoIds: List<String>,
    onVideoClick: (String) -> Unit
) {
    if (screenshots.isEmpty() && videoIds.isEmpty()) {
        Card(
            shape = MaterialTheme.shapes.large,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
            border = amoledSurfaceBorder(),
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(32.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(
                    imageVector = Icons.Default.ImageNotSupported,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(36.dp)
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(stringResource(R.string.cf_detail_no_media), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    } else {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = AppSpacing.lg, vertical = AppSpacing.md),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.lg)
        ) {
            if (screenshots.isNotEmpty()) {
                item(key = "screenshots_header", contentType = "gallery_header") {
                    Text(
                        text = stringResource(R.string.cf_detail_screenshots),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                item(key = "screenshots_row", contentType = "gallery_row") {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(AppSpacing.md),
                        contentPadding = PaddingValues(horizontal = AppSpacing.xxs)
                    ) {
                        items(
                            items = screenshots,
                            key = { it.id },
                            contentType = { "screenshot_item" }
                        ) { screenshot ->
                            ScreenshotItem(
                                imageUrl = screenshot.fullUrl() ?: screenshot.thumbnailUrl ?: "",
                                title = screenshot.title
                            )
                        }
                    }
                }
            }

            if (videoIds.isNotEmpty()) {
                item(key = "videos_header", contentType = "gallery_header") {
                    Text(
                        text = stringResource(R.string.cf_detail_video_previews),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                item(key = "videos_row", contentType = "gallery_row") {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(AppSpacing.md),
                        contentPadding = PaddingValues(horizontal = AppSpacing.xxs)
                    ) {
                        items(
                            items = videoIds,
                            key = { it },
                            contentType = { "video_item" }
                        ) { videoId ->
                            VideoThumbnail(videoId = videoId, onClick = { onVideoClick(videoId) })
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ScreenshotItem(imageUrl: String, title: String?) {
    Card(
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = amoledSurfaceBorder(subtle = true),
        modifier = Modifier
            .width(280.dp)
            .height(170.dp)
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            if (imageUrl.isNotBlank()) {
                val context = LocalContext.current
                AsyncImage(
                    model = remember(imageUrl) {
                        ImageRequest.Builder(context)
                            .data(imageUrl)
                            .size(560, 340)
                            .crossfade(true)
                            .build()
                    },
                    contentDescription = title ?: stringResource(R.string.cd_screenshot),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }

            if (!title.isNullOrBlank()) {
                Surface(
                    color = Color.Black.copy(alpha = 0.7f),
                    shape = MaterialTheme.shapes.extraSmall,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(AppSpacing.sm)
                ) {
                    Text(
                        text = title,
                        color = Color.White,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(horizontal = AppSpacing.sm, vertical = AppSpacing.xs),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
fun VideoThumbnail(videoId: String, onClick: () -> Unit) {
    Card(
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = amoledSurfaceBorder(subtle = true),
        modifier = Modifier
            .width(280.dp)
            .height(170.dp)
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onClick)
    ) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            val context = LocalContext.current
            AsyncImage(
                model = remember(videoId) {
                    ImageRequest.Builder(context)
                        .data("https://img.youtube.com/vi/$videoId/hqdefault.jpg")
                        .size(560, 340)
                        .crossfade(true)
                        .build()
                },
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )

            Surface(
                shape = CircleShape,
                color = Color.Black.copy(alpha = 0.72f),
                modifier = Modifier.size(52.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Default.PlayArrow,
                        contentDescription = stringResource(R.string.cd_play_video),
                        tint = Color.White,
                        modifier = Modifier.size(32.dp)
                    )
                }
            }

            Surface(
                color = Color.Black.copy(alpha = 0.72f),
                shape = MaterialTheme.shapes.extraSmall,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(AppSpacing.sm)
            ) {
                Text(
                    text = stringResource(R.string.cf_detail_watch_youtube),
                    color = Color.White,
                    style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.padding(horizontal = AppSpacing.sm, vertical = 3.dp)
                )
            }
        }
    }
}

@Composable
fun YouTubeVideoDialog(videoId: String, onDismiss: () -> Unit) {
    val context = LocalContext.current
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Default.PlayCircle,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(28.dp)
            )
        },
        title = {
            Text(
                stringResource(R.string.cf_detail_youtube_dialog_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
        },
        text = {
            Text(
                stringResource(R.string.cf_detail_youtube_dialog_body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        },
        confirmButton = {
            Button(
                onClick = {
                    openInBrowser("https://www.youtube.com/watch?v=$videoId", context)
                    onDismiss()
                },
                shape = MaterialTheme.shapes.small
            ) {
                Text(stringResource(R.string.action_open_in_youtube), fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        shape = MaterialTheme.shapes.extraLarge
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FilePickerBottomSheet(
    file: ContentFile,
    onDismiss: () -> Unit,
    onDownload: () -> Unit
) {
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
                .padding(bottom = AppSpacing.xl),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.lg)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.md)
            ) {
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.size(44.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.Download,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(AppDimens.iconLg)
                        )
                    }
                }
                Column {
                    Text(
                        stringResource(R.string.cf_detail_file_sheet_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = file.displayName ?: file.fileName ?: stringResource(R.string.cf_detail_file_fallback, file.id),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                border = amoledSurfaceBorder(subtle = true),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)
                ) {
                    if (file.fileSize > 0) {
                        Row(horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm), verticalAlignment = Alignment.CenterVertically) {
                            Icon(imageVector = Icons.Default.DataObject, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(AppDimens.iconSm))
                            Text(
                                text = stringResource(R.string.cf_detail_file_size, file.formattedFileSize),
                                style = MaterialTheme.typography.bodySmall.tabular(),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }

                    if (file.gameVersionsSafe.isNotEmpty()) {
                        Row(horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm), verticalAlignment = Alignment.CenterVertically) {
                            Icon(imageVector = Icons.Default.VideogameAsset, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(AppDimens.iconSm))
                            Text(
                                text = stringResource(R.string.cf_detail_file_mc, file.gameVersionsSafe.joinToString(", ")),
                                style = MaterialTheme.typography.bodySmall.tabular(),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }

                    if (file.dependenciesSafe.isNotEmpty()) {
                        Row(horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm), verticalAlignment = Alignment.CenterVertically) {
                            Icon(imageVector = Icons.Default.Link, contentDescription = null, tint = MaterialTheme.colorScheme.tertiary, modifier = Modifier.size(AppDimens.iconSm))
                            Text(
                                text = stringResource(R.string.cf_detail_file_deps, file.dependenciesSafe.size),
                                style = MaterialTheme.typography.bodySmall.tabular(),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.md)
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = AppDimens.minTouchTarget),
                    shape = MaterialTheme.shapes.small
                ) {
                    Text(stringResource(R.string.action_cancel))
                }

                Button(
                    onClick = {
                        onDownload()
                        onDismiss()
                    },
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = AppDimens.minTouchTarget),
                    shape = MaterialTheme.shapes.small
                ) {
                    Text(stringResource(R.string.action_download_and_install), fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun DetailSkeleton(modifier: Modifier = Modifier) {
    val brush = rememberShimmerBrush()
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ShimmerBox(shape = MaterialTheme.shapes.medium, brush = brush, modifier = Modifier.size(68.dp))
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ShimmerBox(shape = MaterialTheme.shapes.small, brush = brush, modifier = Modifier.fillMaxWidth(0.7f).height(20.dp))
                ShimmerBox(shape = MaterialTheme.shapes.small, brush = brush, modifier = Modifier.fillMaxWidth(0.4f).height(14.dp))
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            repeat(4) {
                ShimmerBox(shape = MaterialTheme.shapes.small, brush = brush, modifier = Modifier.weight(1f).height(58.dp))
            }
        }
        ShimmerBox(shape = MaterialTheme.shapes.small, brush = brush, modifier = Modifier.fillMaxWidth().height(44.dp))
        ShimmerBox(shape = MaterialTheme.shapes.medium, brush = brush, modifier = Modifier.fillMaxWidth().weight(1f))
    }
}

@Composable
fun DetailErrorView(error: String, onRetry: () -> Unit, modifier: Modifier = Modifier) {
    AppErrorState(
        icon = Icons.Default.CloudOff,
        title = stringResource(R.string.cf_detail_load_error),
        message = error,
        onRetry = onRetry,
        modifier = modifier
    )
}

fun openInBrowser(url: String, context: Context) {
    runCatching {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }
}

private fun formatCount(count: Long): String {
    return when {
        count >= 1_000_000 -> String.format(Locale.US, "%.1fM", count / 1_000_000.0)
        count >= 1_000 -> String.format(Locale.US, "%.1fK", count / 1_000.0)
        else -> count.toString()
    }
}

private fun Color.toHexString(): String {
    val argb = this.toArgb()
    return String.format("#%06X", argb and 0xFFFFFF)
}

/**
 * Wraps HTML content with theme-aware CSS and turns YouTube iframes or bare YouTube links
 * into crisp clickable video preview cards without double-matching nested attributes.
 */
private val YOUTUBE_IFRAME_REGEX = Regex(
    """<iframe[^>]*src=["'][^"']*youtube(?:-nocookie)?\.com/embed/([a-zA-Z0-9_-]{11})[^"']*["'][^>]*>.*?</iframe>""",
    RegexOption.IGNORE_CASE
)
private val YOUTUBE_BARE_URL_REGEX = Regex(
    """(?<![="'/])https?://(?:www\.)?(?:youtube\.com/watch\?v=|youtu\.be/)([a-zA-Z0-9_-]{11})[^\s<"']*"""
)

private fun processHtmlForTheme(
    html: String,
    bgColor: String,
    surfaceColor: String,
    textColor: String,
    headingColor: String,
    linkColor: String,
    borderColor: String,
    isRtl: Boolean = false
): String {
    fun buildVideoCardHtml(videoId: String): String = """
        <div class="youtube-card">
            <a href="https://www.youtube.com/watch?v=$videoId" class="youtube-link">
                <div class="youtube-thumb-wrap">
                    <img src="https://img.youtube.com/vi/$videoId/hqdefault.jpg" alt="YouTube Video Preview" class="youtube-thumb"/>
                    <div class="youtube-play-badge">&#9654; Watch on YouTube</div>
                </div>
            </a>
        </div>
    """.trimIndent()

    // 1. Replace YouTube iframes with clickable video cards
    var processedHtml = html.replace(YOUTUBE_IFRAME_REGEX) { match ->
        buildVideoCardHtml(match.groupValues[1])
    }

    // 2. Replace bare YouTube watch/short URLs NOT already inside an HTML attribute (href="..." or src="...")
    processedHtml = processedHtml.replace(YOUTUBE_BARE_URL_REGEX) { match ->
        buildVideoCardHtml(match.groupValues[1])
    }

    return """<!DOCTYPE html>
<html lang="${Locale.getDefault().language}" dir="${if (isRtl) "rtl" else "ltr"}">
<head>
<meta name='viewport' content='width=device-width, initial-scale=1.0, maximum-scale=3.0'/>
<style>
* { box-sizing: border-box; }
html, body {
    background-color: $bgColor;
    color: $textColor;
    font-family: -apple-system, BlinkMacSystemFont, 'Segoe UI', Roboto, sans-serif;
    font-size: 15px;
    line-height: 1.6;
    padding: 12px 16px;
    margin: 0;
    max-width: 100%;
    overflow-x: hidden;
    word-wrap: break-word;
    overflow-wrap: anywhere;
}
img {
    max-width: 100% !important;
    width: auto !important;
    height: auto !important;
    border-radius: 10px;
    display: block;
    margin: 10px 0;
}
iframe, video, embed, object {
    max-width: 100% !important;
}
a {
    color: $linkColor;
    text-decoration: none;
}
p {
    margin-top: 0;
    margin-bottom: 12px;
}
h1, h2, h3, h4 {
    color: $headingColor;
    margin-top: 18px;
    margin-bottom: 8px;
    line-height: 1.3;
}
blockquote {
    margin: 12px 0;
    padding: 10px 14px;
    background-color: $surfaceColor;
    border-inline-start: 3px solid $linkColor;
    border-radius: 6px;
}
pre, code {
    background-color: $surfaceColor;
    border: 1px solid $borderColor;
    border-radius: 6px;
    font-family: monospace;
    font-size: 13px;
}
pre {
    padding: 10px 12px;
    max-width: 100%;
    overflow-x: auto;
}
code {
    padding: 2px 5px;
}
table {
    width: 100%;
    max-width: 100%;
    overflow-x: auto;
    display: block;
    border-collapse: collapse;
    margin: 12px 0;
}
th {
    background-color: $surfaceColor;
    color: $headingColor;
    font-weight: 600;
}
td, th {
    border: 1px solid $borderColor;
    padding: 8px 10px;
    text-align: start;
}
.youtube-card {
    margin: 14px 0;
    border-radius: 12px;
    overflow: hidden;
    border: 1px solid $borderColor;
    background-color: $surfaceColor;
}
.youtube-link {
    display: block;
    text-decoration: none;
}
.youtube-thumb-wrap {
    position: relative;
}
.youtube-thumb {
    width: 100% !important;
    margin: 0 !important;
    border-radius: 0 !important;
}
.youtube-play-badge {
    padding: 10px 14px;
    font-weight: 600;
    font-size: 13px;
    color: $linkColor;
    background-color: $surfaceColor;
}
</style>
</head>
<body>
$processedHtml
</body>
</html>"""
}
