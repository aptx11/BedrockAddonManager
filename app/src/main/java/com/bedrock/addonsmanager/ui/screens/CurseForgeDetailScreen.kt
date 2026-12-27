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
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.bedrock.addonsmanager.core.curseforge.model.Content
import com.bedrock.addonsmanager.core.curseforge.model.ContentFile
import com.bedrock.addonsmanager.core.curseforge.model.ContentScreenshot
import com.bedrock.addonsmanager.ui.components.ShimmerBox
import com.bedrock.addonsmanager.ui.components.rememberShimmerBrush
import com.bedrock.addonsmanager.ui.theme.LocalIsAmoledBlack
import com.bedrock.addonsmanager.ui.theme.amoledSurfaceBorder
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
    val uiState by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val hapticFeedback = LocalHapticFeedback.current
    var showFilePicker by remember { mutableStateOf(false) }
    var showDownloadDisabledDialog by remember { mutableStateOf(false) }
    var selectedFile by remember { mutableStateOf<ContentFile?>(null) }
    var selectedVideoId by remember { mutableStateOf<String?>(null) }
    var showVideoDialog by remember { mutableStateOf(false) }
    var isHeroExpanded by remember { mutableStateOf(true) }

    LaunchedEffect(uiState.installResult) {
        val result = uiState.installResult ?: return@LaunchedEffect
        hapticFeedback.performHapticFeedback(HapticFeedbackType.LongPress)
        val message = buildString {
            append("Successfully installed")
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
    val screenshots = content?.screenshotsSafe ?: emptyList()
    val videoIds = uiState.videoIds
    val downloadingFileId = uiState.downloadingFileId
    val downloadProgress = uiState.downloadProgress
    var selectedTab by remember(contentId) { mutableIntStateOf(0) }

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
                            contentDescription = "Back",
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                },
                title = {
                    Text(
                        text = content?.name ?: "Mod Details",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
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
                                contentDescription = "Open in browser",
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
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (uiState.downloadProgress >= 75) "Extracting & installing..." else "Downloading addon...",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "${uiState.downloadProgress}%",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                TextButton(
                                    onClick = { viewModel.cancelDownload() },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                                ) {
                                    Text(
                                        text = "Cancel",
                                        color = MaterialTheme.colorScheme.error,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.sp
                                    )
                                }
                            }
                        }
                        LinearProgressIndicator(
                            progress = uiState.downloadProgress / 100f,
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
                DetailErrorView(
                    error = uiState.error ?: "Failed to load content",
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
                            .padding(horizontal = 16.dp, vertical = 8.dp)
                    ) {
                        val tabs = listOf(
                            Triple(0, "Overview", Icons.Default.Description),
                            Triple(1, if (files.isNotEmpty()) "Files (${files.size})" else "Files", Icons.Default.FolderZip),
                            Triple(2, run {
                                val mediaCount = screenshots.size + videoIds.size
                                if (mediaCount > 0) "Media ($mediaCount)" else "Media"
                            }, Icons.Default.PhotoLibrary)
                        )
                        tabs.forEachIndexed { index, (tabIndex, label, icon) ->
                            SegmentedButton(
                                selected = selectedTab == tabIndex,
                                onClick = { selectedTab = tabIndex },
                                shape = SegmentedButtonDefaults.itemShape(index = index, count = tabs.size),
                                icon = {
                                    SegmentedButtonDefaults.Icon(active = selectedTab == tabIndex) {
                                        Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp))
                                    }
                                },
                                label = {
                                    Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 12.sp)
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
                                downloadProgress = downloadProgress,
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
                DetailErrorView(
                    error = "No content found for this mod",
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
                    "Third-Party Download Disabled",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            },
            text = {
                Text(
                    text = "The mod author has disabled third-party app downloads for this file. You can open its CurseForge page in your browser to download it manually, then import it via Local Addons.",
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
                    Icon(Icons.Default.OpenInBrowser, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Open in Browser", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDownloadDisabledDialog = false }) {
                    Text("Cancel", color = MaterialTheme.colorScheme.onSurfaceVariant)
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
                            model = ImageRequest.Builder(LocalContext.current)
                                .data(content.logo.thumbnailUrl)
                                .crossfade(true)
                                .build(),
                            contentDescription = content.name,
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
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = content.name ?: "Unknown Mod",
                        style = if (isExpanded) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = if (isExpanded) 2 else 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    val author = content.authorsSafe.firstOrNull()?.name ?: "Unknown"
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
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
                        contentDescription = if (isExpanded) "Collapse Header" else "Expand Header",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (isExpanded) {
                if (content.categoriesSafe.isNotEmpty()) {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        items(content.categoriesSafe.take(4), key = { it.id }, contentType = { null }) { cat ->
                            cat.name?.let { name ->
                                Surface(
                                    shape = MaterialTheme.shapes.extraSmall,
                                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                                ) {
                                    Text(
                                        text = name,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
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
                            overflow = TextOverflow.Ellipsis,
                            lineHeight = 17.sp
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    MetricTile(
                        modifier = Modifier.weight(1f),
                        icon = Icons.Default.Download,
                        label = "Downloads",
                        value = formatCount(content.downloadCount)
                    )
                    MetricTile(
                        modifier = Modifier.weight(1f),
                        icon = Icons.Default.ThumbUp,
                        label = "Likes",
                        value = formatCount(content.thumbsUpCount)
                    )
                    MetricTile(
                        modifier = Modifier.weight(1f),
                        icon = Icons.Default.FolderZip,
                        label = "Files",
                        value = files.size.toString()
                    )
                    content.dateModified?.let { date ->
                        val shortDate = remember(date) {
                            date.split("T").firstOrNull() ?: date
                        }
                        MetricTile(
                            modifier = Modifier.weight(1f),
                            icon = Icons.Default.Schedule,
                            label = "Updated",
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
                        .height(44.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Download,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (installInProgress) "Installing..." else "Install Latest",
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
                    modifier = Modifier.height(44.dp)
                ) {
                    Text(
                        text = "Files (${files.size})",
                        style = MaterialTheme.typography.labelLarge,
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
        border = amoledSurfaceBorder(),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(vertical = 8.dp, horizontal = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(15.dp)
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = value,
                fontWeight = FontWeight.Bold,
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = label,
                fontSize = 10.sp,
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
                    "No description provided for this addon",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        }
    } else {
        val themedHtml = remember(html, backgroundColor, surfaceColor, textColor, headingColor, linkColor, borderColor) {
            processHtmlForTheme(
                html = html,
                bgColor = backgroundColor.toHexString(),
                surfaceColor = surfaceColor.toHexString(),
                textColor = textColor.toHexString(),
                headingColor = headingColor.toHexString(),
                linkColor = linkColor.toHexString(),
                borderColor = borderColor.toHexString()
            )
        }

        AndroidView(
            factory = { ctx ->
                WebView(ctx).apply {
                    settings.javaScriptEnabled = false
                    settings.loadWithOverviewMode = true
                    settings.useWideViewPort = false
                    settings.setSupportZoom(false)
                    settings.displayZoomControls = false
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
                    loadDataWithBaseURL("https://www.curseforge.com", themedHtml, "text/html", "UTF-8", null)
                }
            },
            update = { webView ->
                webView.loadDataWithBaseURL("https://www.curseforge.com", themedHtml, "text/html", "UTF-8", null)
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
    downloadProgress: Int,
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
                    text = "No downloadable files found",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        }
    } else {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(files, key = { it.id }, contentType = { null }) { file ->
                FileItemCard(
                    file = file,
                    isDownloading = downloadingFileId == file.id,
                    downloadProgress = if (downloadingFileId == file.id) downloadProgress else 0,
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
                        text = file.displayName ?: file.fileName ?: "File ${file.id}",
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
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            file.fileDate?.let { date ->
                                val shortDate = remember(date) {
                                    date.split("T").firstOrNull() ?: date
                                }
                                Text(
                                    text = shortDate,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                                )
                            }
                        }

                        if (file.gameVersionsSafe.isNotEmpty()) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                file.gameVersionsSafe.take(3).forEach { ver ->
                                    Surface(
                                        shape = MaterialTheme.shapes.extraSmall,
                                        color = MaterialTheme.colorScheme.surfaceContainerHighest
                                    ) {
                                        Text(
                                            text = ver,
                                            fontSize = 10.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                                        )
                                    }
                                }
                                if (file.gameVersionsSafe.size > 3) {
                                    Text(
                                        text = "+${file.gameVersionsSafe.size - 3}",
                                        fontSize = 10.sp,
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
                                progress = downloadProgress / 100f,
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
                                    contentDescription = "Try Install",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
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
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Download,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Install", fontWeight = FontWeight.Bold, fontSize = 12.sp)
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
                Text("No screenshots or videos available", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    } else {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            if (screenshots.isNotEmpty()) {
                item(key = "screenshots_header") {
                    Text(
                        text = "Screenshots",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                item(key = "screenshots_row") {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        contentPadding = PaddingValues(horizontal = 2.dp)
                    ) {
                        items(screenshots, key = { it.id }, contentType = { null }) { screenshot ->
                            ScreenshotItem(
                                imageUrl = screenshot.fullUrl() ?: screenshot.thumbnailUrl ?: "",
                                title = screenshot.title
                            )
                        }
                    }
                }
            }

            if (videoIds.isNotEmpty()) {
                item(key = "videos_header") {
                    Text(
                        text = "Video Previews",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                item(key = "videos_row") {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        contentPadding = PaddingValues(horizontal = 2.dp)
                    ) {
                        items(videoIds, key = { it }, contentType = { null }) { videoId ->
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
        border = amoledSurfaceBorder(),
        modifier = Modifier
            .width(280.dp)
            .height(170.dp)
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            if (imageUrl.isNotBlank()) {
                AsyncImage(
                    model = ImageRequest.Builder(LocalContext.current)
                        .data(imageUrl)
                        .crossfade(true)
                        .build(),
                    contentDescription = title ?: "Screenshot",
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
                        .padding(8.dp)
                ) {
                    Text(
                        text = title,
                        color = Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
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
        border = amoledSurfaceBorder(),
        modifier = Modifier
            .width(280.dp)
            .height(170.dp)
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onClick)
    ) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            AsyncImage(
                model = ImageRequest.Builder(LocalContext.current)
                    .data("https://img.youtube.com/vi/$videoId/hqdefault.jpg")
                    .crossfade(true)
                    .build(),
                contentDescription = "YouTube Video preview",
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
                        contentDescription = "Play video",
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
                    .padding(8.dp)
            ) {
                Text(
                    text = "Watch on YouTube",
                    color = Color.White,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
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
                "YouTube Video",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
        },
        text = {
            Text(
                "Open this showcase video in YouTube or your browser.",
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
                Text("Open in YouTube", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = MaterialTheme.colorScheme.onSurfaceVariant)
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
                .padding(horizontal = 24.dp)
                .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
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
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }
                Column {
                    Text(
                        "Install Mod File",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = file.displayName ?: file.fileName ?: "File ${file.id}",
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
                border = amoledSurfaceBorder(),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (file.fileSize > 0) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(imageVector = Icons.Default.DataObject, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                            Text("Size: ${file.formattedFileSize}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
                        }
                    }

                    if (file.gameVersionsSafe.isNotEmpty()) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(imageVector = Icons.Default.VideogameAsset, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                            Text("Minecraft: ${file.gameVersionsSafe.joinToString(", ")}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
                        }
                    }

                    if (file.dependenciesSafe.isNotEmpty()) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(imageVector = Icons.Default.Link, contentDescription = null, tint = MaterialTheme.colorScheme.tertiary, modifier = Modifier.size(16.dp))
                            Text("${file.dependenciesSafe.size} required dependencies", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f),
                    shape = MaterialTheme.shapes.small
                ) {
                    Text("Cancel")
                }

                Button(
                    onClick = {
                        onDownload()
                        onDismiss()
                    },
                    modifier = Modifier.weight(1f),
                    shape = MaterialTheme.shapes.small
                ) {
                    Text("Download & Install", fontWeight = FontWeight.Bold)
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
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.errorContainer,
            modifier = Modifier.size(72.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Default.CloudOff,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.size(36.dp)
                )
            }
        }
        Spacer(modifier = Modifier.height(18.dp))
        Text(
            text = "Failed to load mod",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = error,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(24.dp))
        Button(
            onClick = onRetry,
            shape = MaterialTheme.shapes.small
        ) {
            Icon(imageVector = Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Retry", fontWeight = FontWeight.Bold)
        }
    }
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
private fun processHtmlForTheme(
    html: String,
    bgColor: String,
    surfaceColor: String,
    textColor: String,
    headingColor: String,
    linkColor: String,
    borderColor: String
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
    var processedHtml = html.replace(
        Regex("""<iframe[^>]*src=["'][^"']*youtube(?:-nocookie)?\.com/embed/([a-zA-Z0-9_-]{11})[^"']*["'][^>]*>.*?</iframe>""", RegexOption.IGNORE_CASE)
    ) { match ->
        buildVideoCardHtml(match.groupValues[1])
    }

    // 2. Replace bare YouTube watch/short URLs NOT already inside an HTML attribute (href="..." or src="...")
    processedHtml = processedHtml.replace(
        Regex("""(?<![="'/])https?://(?:www\.)?(?:youtube\.com/watch\?v=|youtu\.be/)([a-zA-Z0-9_-]{11})[^\s<"']*""")
    ) { match ->
        buildVideoCardHtml(match.groupValues[1])
    }

    return """<!DOCTYPE html>
<html>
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
    border-left: 3px solid $linkColor;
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
    text-align: left;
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
