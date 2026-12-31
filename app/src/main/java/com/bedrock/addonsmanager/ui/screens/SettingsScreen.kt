package com.bedrock.addonsmanager.ui.screens

import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bedrock.addonsmanager.R
import com.bedrock.addonsmanager.data.source.StorageAccessMode
import com.bedrock.addonsmanager.ui.components.ScrollToTopButton
import com.bedrock.addonsmanager.ui.components.StatusBadge
import com.bedrock.addonsmanager.ui.components.openAllFilesAccessSettings
import com.bedrock.addonsmanager.ui.theme.*
import com.bedrock.addonsmanager.ui.viewmodel.MainViewModel
import java.util.Locale
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    themeViewModel: ThemeViewModel,
    mainViewModel: MainViewModel? = null,
    onBack: (() -> Unit)? = null
) {
    val settings by themeViewModel.themeSettings.collectAsStateWithLifecycle()
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val listState = rememberLazyListState()
    val coroutineScope = rememberCoroutineScope()
    val showScrollTop by remember { derivedStateOf { listState.firstVisibleItemIndex > 1 } }

    var showCustomColorPicker by remember { mutableStateOf(false) }

    val bottomContentPadding = if (LocalGlassNavBar.current) 108.dp else AppSpacing.xxl

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            LargeTopAppBar(
                title = { Text(stringResource(R.string.settings_title)) },
                navigationIcon = {
                    if (onBack != null) {
                        IconButton(onClick = onBack) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = stringResource(R.string.action_back)
                            )
                        }
                    }
                },
                scrollBehavior = scrollBehavior,
                colors = TopAppBarDefaults.largeTopAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer
                )
            )
        },
        containerColor = MaterialTheme.colorScheme.background,
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection)
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = bottomContentPadding),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)
            ) {
                item(key = "preview", contentType = "preview") {
                    LivePreviewCard(useGlassNavBar = settings.glassNavBar)
                }

                // Group 1: Theme & Colors
                item(key = "header_theme", contentType = "header") {
                    SettingsSectionHeader(
                        icon = Icons.Default.Palette,
                        title = stringResource(R.string.settings_section_theme)
                    )
                }

                item(key = "group_theme", contentType = "group") {
                    SettingsGroupCard {
                        SettingsListItem(
                            headlineText = stringResource(R.string.settings_theme_mode),
                            supportingText = settings.themeMode.displayName,
                            leadingIcon = Icons.Default.DarkMode,
                            trailingContent = {
                                SingleChoiceSegmentedButtonRow {
                                    ThemeMode.entries.forEachIndexed { index, mode ->
                                        SegmentedButton(
                                            selected = settings.themeMode == mode,
                                            onClick = { themeViewModel.setThemeMode(mode) },
                                            shape = SegmentedButtonDefaults.itemShape(
                                                index = index,
                                                count = ThemeMode.entries.size
                                            ),
                                            label = {
                                                Text(
                                                    text = stringResource(
                                                        when (mode) {
                                                            ThemeMode.SYSTEM -> R.string.settings_mode_auto
                                                            ThemeMode.LIGHT -> R.string.settings_mode_light
                                                            ThemeMode.DARK -> R.string.settings_mode_dark
                                                        }
                                                    ),
                                                    style = MaterialTheme.typography.labelMedium,
                                                    maxLines = 1
                                                )
                                            }
                                        )
                                    }
                                }
                            }
                        )

                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                            SettingsGroupDivider()
                            SettingsSwitchItem(
                                headlineText = stringResource(R.string.settings_dynamic_color),
                                supportingText = stringResource(R.string.settings_dynamic_color_sub),
                                leadingIcon = Icons.Default.AutoAwesome,
                                checked = settings.dynamicColor,
                                onCheckedChange = { themeViewModel.setDynamicColor(it) }
                            )
                        }

                        if (!settings.dynamicColor) {
                            SettingsGroupDivider()
                            SettingsListItem(
                                headlineText = stringResource(R.string.settings_accent_color),
                                supportingText = if (settings.customAccentColor != null) {
                                    stringResource(R.string.settings_custom_color)
                                } else settings.themePreset.displayName,
                                leadingIcon = Icons.Default.ColorLens
                            )
                            ColorPresetRow(
                                selectedPreset = if (settings.customAccentColor == null) settings.themePreset else null,
                                onPresetSelected = { themeViewModel.setThemePreset(it) },
                                customColor = settings.customAccentColor,
                                onCustomColorClick = { showCustomColorPicker = true }
                            )
                        }
                    }
                }

                // Group 2: AMOLED & Contrast (Shizuku-style appearance toggles)
                item(key = "header_amoled", contentType = "header") {
                    SettingsSectionHeader(
                        icon = Icons.Default.Contrast,
                        title = stringResource(R.string.settings_section_amoled)
                    )
                }

                item(key = "group_amoled", contentType = "group") {
                    SettingsGroupCard {
                        SettingsSwitchItem(
                            headlineText = stringResource(R.string.settings_amoled_title),
                            supportingText = stringResource(R.string.settings_amoled_sub),
                            leadingIcon = Icons.Default.Contrast,
                            checked = settings.amoledBlack,
                            onCheckedChange = { themeViewModel.setAmoledBlack(it) }
                        )

                        SettingsGroupDivider()

                        SettingsSwitchItem(
                            headlineText = stringResource(R.string.settings_black_bg_only_title),
                            supportingText = stringResource(R.string.settings_black_bg_only_sub),
                            leadingIcon = Icons.Default.DarkMode,
                            checked = settings.blackBackgroundOnly,
                            enabled = settings.amoledBlack,
                            onCheckedChange = { themeViewModel.setBlackBackgroundOnly(it) }
                        )

                        SettingsGroupDivider()

                        SettingsSwitchItem(
                            headlineText = stringResource(R.string.settings_high_contrast_title),
                            supportingText = stringResource(R.string.settings_high_contrast_sub),
                            leadingIcon = Icons.Default.Tune,
                            checked = settings.highContrast,
                            onCheckedChange = { themeViewModel.setHighContrast(it) }
                        )
                    }
                }

                // Group 3: Navigation & Effects
                item(key = "header_navigation", contentType = "header") {
                    SettingsSectionHeader(
                        icon = Icons.Default.AutoAwesome,
                        title = stringResource(R.string.settings_section_navigation)
                    )
                }

                item(key = "group_navigation", contentType = "group") {
                    SettingsGroupCard {
                        SettingsSwitchItem(
                            headlineText = stringResource(R.string.settings_glass_nav_title),
                            supportingText = stringResource(R.string.settings_glass_nav_sub),
                            leadingIcon = Icons.Default.BlurOn,
                            checked = settings.glassNavBar,
                            onCheckedChange = { themeViewModel.setGlassNavBar(it) }
                        )

                        SettingsGroupDivider()

                        SettingsSwitchItem(
                            headlineText = stringResource(R.string.settings_always_show_nav_title),
                            supportingText = stringResource(R.string.settings_always_show_nav_sub),
                            leadingIcon = Icons.Default.Visibility,
                            checked = settings.alwaysShowNavBar,
                            onCheckedChange = { themeViewModel.setAlwaysShowNavBar(it) }
                        )

                        SettingsGroupDivider()

                        SettingsSwitchItem(
                            headlineText = stringResource(R.string.settings_scroll_to_top_title),
                            supportingText = stringResource(R.string.settings_scroll_to_top_sub),
                            leadingIcon = Icons.Default.KeyboardArrowUp,
                            checked = settings.showScrollToTopButton,
                            onCheckedChange = { themeViewModel.setShowScrollToTopButton(it) }
                        )
                    }
                }

                // Group 4: Layout & Shapes
                item(key = "header_layout", contentType = "header") {
                    SettingsSectionHeader(
                        icon = Icons.Default.Dashboard,
                        title = stringResource(R.string.settings_section_layout)
                    )
                }

                item(key = "group_layout", contentType = "group") {
                    SettingsGroupCard {
                        SettingsListItem(
                            headlineText = stringResource(R.string.settings_corner_style),
                            supportingText = settings.cornerStyle.displayName,
                            leadingIcon = Icons.Default.RoundedCorner,
                            trailingContent = {
                                SingleChoiceSegmentedButtonRow {
                                    CornerStyle.entries.forEachIndexed { index, style ->
                                        SegmentedButton(
                                            selected = settings.cornerStyle == style,
                                            onClick = { themeViewModel.setCornerStyle(style) },
                                            shape = SegmentedButtonDefaults.itemShape(
                                                index = index,
                                                count = CornerStyle.entries.size
                                            ),
                                            label = {
                                                Text(
                                                    text = stringResource(
                                                        when (style) {
                                                            CornerStyle.ROUNDED -> R.string.settings_corner_round
                                                            CornerStyle.SOFT -> R.string.settings_corner_soft
                                                            CornerStyle.SHARP -> R.string.settings_corner_sharp
                                                        }
                                                    ),
                                                    style = MaterialTheme.typography.labelMedium,
                                                    maxLines = 1
                                                )
                                            }
                                        )
                                    }
                                }
                            }
                        )

                        SettingsGroupDivider()

                        SettingsListItem(
                            headlineText = stringResource(R.string.settings_list_density),
                            supportingText = settings.listDensity.displayName,
                            leadingIcon = Icons.Default.ViewCompact,
                            trailingContent = {
                                SingleChoiceSegmentedButtonRow {
                                    ListDensity.entries.forEachIndexed { index, density ->
                                        SegmentedButton(
                                            selected = settings.listDensity == density,
                                            onClick = { themeViewModel.setListDensity(density) },
                                            shape = SegmentedButtonDefaults.itemShape(
                                                index = index,
                                                count = ListDensity.entries.size
                                            ),
                                            label = {
                                                Text(
                                                    text = stringResource(
                                                        when (density) {
                                                            ListDensity.COMFORTABLE -> R.string.settings_density_cozy
                                                            ListDensity.COMPACT -> R.string.settings_density_dense
                                                        }
                                                    ),
                                                    style = MaterialTheme.typography.labelMedium,
                                                    maxLines = 1
                                                )
                                            }
                                        )
                                    }
                                }
                            }
                        )
                    }
                }

                if (mainViewModel != null) {
                    item(key = "storage_section", contentType = "storage") {
                        StorageBehaviorSection(mainViewModel = mainViewModel)
                    }
                }

                item(key = "header_about", contentType = "header") {
                    SettingsSectionHeader(
                        icon = Icons.Default.Info,
                        title = stringResource(R.string.settings_section_about)
                    )
                }

                item(key = "about_item", contentType = "group") {
                    SettingsGroupCard {
                        SettingsListItem(
                            headlineText = stringResource(R.string.app_name),
                            supportingText = stringResource(R.string.settings_about_version),
                            leadingIcon = Icons.Default.Extension
                        )
                    }
                }
            }

            ScrollToTopButton(
                visible = showScrollTop,
                onClick = {
                    coroutineScope.launch { listState.animateScrollToItem(0) }
                },
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 16.dp, bottom = if (LocalGlassNavBar.current) 96.dp else 16.dp)
            )
        }
    }

    if (showCustomColorPicker) {
        CustomColorPickerDialog(
            initialColor = settings.customAccentColor ?: settings.themePreset.seedColor,
            onColorSelected = { color ->
                themeViewModel.setCustomAccentColor(color)
                showCustomColorPicker = false
            },
            onDismiss = { showCustomColorPicker = false }
        )
    }
}

/**
 * Grouped rounded container card with hairline border and crisp dividers,
 * inspired by modern Material 3 / Shizuku appearance settings.
 */
@Composable
private fun SettingsGroupCard(
    content: @Composable ColumnScope.() -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    val isAmoled = LocalIsAmoledBlack.current
    val isHighContrast = LocalHighContrast.current
    val borderColor = when {
        isHighContrast -> scheme.outline.copy(alpha = 0.85f)
        isAmoled -> scheme.outlineVariant.copy(alpha = 0.8f)
        else -> scheme.outlineVariant.copy(alpha = 0.45f)
    }
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = AppSpacing.lg),
        shape = RoundedCornerShape(20.dp),
        color = if (isAmoled && !LocalBlackBackgroundOnly.current) {
            scheme.surfaceContainerLow
        } else {
            scheme.surfaceContainer
        },
        border = BorderStroke(if (isHighContrast) 1.25.dp else 1.dp, borderColor),
        tonalElevation = if (isAmoled) 0.dp else 1.dp
    ) {
        Column(modifier = Modifier.fillMaxWidth(), content = content)
    }
}

@Composable
private fun SettingsGroupDivider() {
    val scheme = MaterialTheme.colorScheme
    val isHighContrast = LocalHighContrast.current
    HorizontalDivider(
        modifier = Modifier.padding(horizontal = 16.dp),
        thickness = if (isHighContrast) 1.dp else 0.75.dp,
        color = scheme.outlineVariant.copy(alpha = if (isHighContrast) 0.75f else 0.45f)
    )
}

@Composable
private fun LivePreviewCard(useGlassNavBar: Boolean) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp),
        shape = RoundedCornerShape(20.dp),
        color = scheme.surfaceContainer,
        border = amoledSurfaceBorder(),
        tonalElevation = if (LocalIsAmoledBlack.current) 0.dp else 1.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
                .animateContentSize(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.settings_preview),
                    style = MaterialTheme.typography.titleSmall,
                    color = scheme.onSurfaceVariant
                )
                StatusBadge(
                    text = if (useGlassNavBar) "Glass Nav" else "Classic Nav",
                    containerColor = scheme.primaryContainer.copy(alpha = 0.55f),
                    contentColor = scheme.onPrimaryContainer,
                    borderColor = scheme.primary.copy(alpha = 0.35f)
                )
            }

            ElevatedCard(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.medium,
                colors = CardDefaults.elevatedCardColors(
                    containerColor = scheme.surfaceContainerHigh
                )
            ) {
                Surface(
                    color = Color.Transparent,
                    shape = MaterialTheme.shapes.medium,
                    border = amoledSurfaceBorder(subtle = true)
                ) {
                    Row(
                        modifier = Modifier.padding(AppSpacing.md),
                        horizontalArrangement = Arrangement.spacedBy(AppSpacing.md),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            modifier = Modifier.size(44.dp),
                            shape = MaterialTheme.shapes.medium,
                            color = scheme.primaryContainer
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.Extension,
                                    contentDescription = null,
                                    tint = scheme.onPrimaryContainer,
                                    modifier = Modifier.size(AppDimens.iconLg)
                                )
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.settings_example_addon),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = scheme.onSurface
                            )
                            Text(
                                text = stringResource(R.string.settings_example_meta),
                                style = MaterialTheme.typography.bodySmall.tabular(),
                                color = scheme.onSurfaceVariant
                            )
                        }
                        Switch(checked = true, onCheckedChange = null)
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)
            ) {
                FilterChip(
                    selected = true,
                    onClick = {},
                    label = { Text(stringResource(R.string.settings_chip_active)) },
                    leadingIcon = {
                        Icon(
                            Icons.Default.Check,
                            contentDescription = null,
                            modifier = Modifier.size(AppDimens.iconSm)
                        )
                    }
                )
                FilterChip(
                    selected = false,
                    onClick = {},
                    label = { Text(stringResource(R.string.settings_chip_inactive)) }
                )
                Spacer(modifier = Modifier.weight(1f))
                FilledTonalButton(onClick = {}) {
                    Text(stringResource(R.string.action_install))
                }
            }
        }
    }
}

@Composable
private fun ColorPresetRow(
    selectedPreset: ThemePreset?,
    onPresetSelected: (ThemePreset) -> Unit,
    customColor: Color?,
    onCustomColorClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        ThemePreset.entries.forEach { preset ->
            val isSelected = selectedPreset == preset && customColor == null
            ColorPresetChip(
                label = preset.displayName,
                color = preset.seedColor,
                isSelected = isSelected,
                onClick = { onPresetSelected(preset) }
            )
        }

        ColorPresetChip(
            label = stringResource(R.string.settings_custom_label),
            color = customColor ?: MaterialTheme.colorScheme.surfaceVariant,
            isSelected = customColor != null,
            onClick = onCustomColorClick,
            showEditIcon = true
        )
    }
}

@Composable
private fun ColorPresetChip(
    label: String,
    color: Color,
    isSelected: Boolean,
    onClick: () -> Unit,
    showEditIcon: Boolean = false
) {
    val iconTint = if (color.luminance() > 0.5f) Color.Black else Color.White
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier.clickable(onClick = onClick)
    ) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .background(color)
                .then(
                    if (isSelected) Modifier.border(
                        3.dp,
                        MaterialTheme.colorScheme.onSurface,
                        CircleShape
                    )
                    else Modifier.border(
                        1.dp,
                        MaterialTheme.colorScheme.outlineVariant,
                        CircleShape
                    )
                ),
            contentAlignment = Alignment.Center
        ) {
            if (isSelected) {
                Icon(
                    imageVector = Icons.Default.Check,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(20.dp)
                )
            } else if (showEditIcon) {
                Icon(
                    imageVector = Icons.Default.Edit,
                    contentDescription = null,
                    tint = iconTint.copy(alpha = 0.85f),
                    modifier = Modifier.size(18.dp)
                )
            }
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = if (isSelected) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun CustomColorPickerDialog(
    initialColor: Color,
    onColorSelected: (Color) -> Unit,
    onDismiss: () -> Unit
) {
    val initHsv = FloatArray(3)
    android.graphics.Color.colorToHSV(initialColor.toArgb(), initHsv)

    var hue by remember { mutableFloatStateOf(initHsv[0]) }
    var saturation by remember { mutableFloatStateOf(initHsv[1]) }
    var value by remember { mutableFloatStateOf(initHsv[2]) }
    var hexInput by remember { mutableStateOf("") }

    val currentColor = Color(android.graphics.Color.HSVToColor(floatArrayOf(hue, saturation, value)))

    val hexString = remember(currentColor) {
        String.format(Locale.US, "%06X", currentColor.toArgb() and 0xFFFFFF)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                stringResource(R.string.settings_picker_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(AppSpacing.lg),
                modifier = Modifier.fillMaxWidth()
            ) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp),
                    shape = MaterialTheme.shapes.medium,
                    color = currentColor
                ) {}

                Column {
                    Text(
                        text = stringResource(R.string.settings_picker_hue),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Slider(
                        value = hue,
                        onValueChange = { hue = it },
                        valueRange = 0f..360f,
                        colors = SliderDefaults.colors(
                            thumbColor = currentColor,
                            activeTrackColor = currentColor
                        )
                    )
                }

                Column {
                    Text(
                        text = stringResource(R.string.settings_picker_saturation),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Slider(
                        value = saturation,
                        onValueChange = { saturation = it },
                        valueRange = 0f..1f,
                        colors = SliderDefaults.colors(
                            thumbColor = currentColor,
                            activeTrackColor = currentColor
                        )
                    )
                }

                Column {
                    Text(
                        text = stringResource(R.string.settings_picker_brightness),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Slider(
                        value = value,
                        onValueChange = { value = it },
                        valueRange = 0f..1f,
                        colors = SliderDefaults.colors(
                            thumbColor = currentColor,
                            activeTrackColor = currentColor
                        )
                    )
                }

                OutlinedTextField(
                    value = hexInput.ifEmpty { hexString },
                    onValueChange = { input ->
                        hexInput = input.uppercase().filter { it in "0123456789ABCDEF" }.take(6)
                        if (hexInput.length == 6) {
                            runCatching {
                                val parsed = android.graphics.Color.parseColor("#$hexInput")
                                val hsv = FloatArray(3)
                                android.graphics.Color.colorToHSV(parsed, hsv)
                                hue = hsv[0]
                                saturation = hsv[1]
                                value = hsv[2]
                            }
                        }
                    },
                    label = { Text(stringResource(R.string.settings_picker_hex)) },
                    prefix = { Text("#") },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium
                )
            }
        },
        confirmButton = {
            Button(onClick = { onColorSelected(currentColor) }) {
                Text(stringResource(R.string.action_apply), fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        },
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        shape = MaterialTheme.shapes.extraLarge
    )
}

@Composable
private fun SettingsSectionHeader(
    icon: ImageVector,
    title: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(18.dp)
        )
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary
        )
    }
}

@Composable
private fun SettingsListItem(
    headlineText: String,
    supportingText: String? = null,
    leadingIcon: ImageVector,
    trailingContent: @Composable (() -> Unit)? = null
) {
    ListItem(
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        headlineContent = {
            Text(
                text = headlineText,
                style = MaterialTheme.typography.bodyLarge
            )
        },
        supportingContent = supportingText?.let {
            {
                Text(
                    text = it,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        leadingContent = {
            Icon(
                imageVector = leadingIcon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        },
        trailingContent = trailingContent,
        modifier = Modifier.padding(horizontal = 4.dp)
    )
}

@Composable
private fun SettingsSwitchItem(
    headlineText: String,
    supportingText: String? = null,
    leadingIcon: ImageVector,
    checked: Boolean,
    enabled: Boolean = true,
    onCheckedChange: (Boolean) -> Unit
) {
    ListItem(
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        headlineContent = {
            Text(
                text = headlineText,
                style = MaterialTheme.typography.bodyLarge
            )
        },
        supportingContent = supportingText?.let {
            {
                Text(
                    text = it,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        leadingContent = {
            Icon(
                imageVector = leadingIcon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        },
        trailingContent = {
            Switch(
                checked = checked,
                enabled = enabled,
                onCheckedChange = onCheckedChange
            )
        },
        modifier = Modifier
            .alpha(if (enabled) 1f else 0.5f)
            .clickable(enabled = enabled) { onCheckedChange(!checked) }
            .padding(horizontal = 4.dp)
    )
}

@Composable
private fun StorageBehaviorSection(mainViewModel: MainViewModel) {
    val uiState by mainViewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var editedPath by remember(uiState.currentBasePath) { mutableStateOf(uiState.currentBasePath) }
    val scheme = MaterialTheme.colorScheme
    val safPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            mainViewModel.setSafTreeUri(uri)
        }
    }
    val access = uiState.storageAccess

    Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
        SettingsSectionHeader(
            icon = Icons.Default.Folder,
            title = stringResource(R.string.settings_section_storage)
        )

        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = AppSpacing.lg, vertical = AppSpacing.xs),
            shape = RoundedCornerShape(20.dp),
            color = scheme.surfaceContainer,
            border = amoledSurfaceBorder(subtle = true)
        ) {
            Column(
                modifier = Modifier.padding(AppSpacing.lg),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.settings_access_mode_title),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = scheme.onSurface
                    )
                    Text(
                        text = stringResource(R.string.settings_access_mode_active, access.activeMode.displayName),
                        style = MaterialTheme.typography.labelSmall,
                        color = scheme.primary
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)
                ) {
                    StorageAccessMode.entries.forEach { mode ->
                        val selected = access.selectedMode == mode
                        FilterChip(
                            selected = selected,
                            onClick = { mainViewModel.setStorageAccessMode(mode) },
                            label = { Text(mode.displayName, maxLines = 1) },
                            leadingIcon = if (selected) {
                                {
                                    Icon(
                                        imageVector = Icons.Default.Check,
                                        contentDescription = null,
                                        modifier = Modifier.size(AppDimens.iconSm)
                                    )
                                }
                            } else null
                        )
                    }
                }

                Text(
                    text = access.selectedMode.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant
                )

                access.statusReason?.let { reason ->
                    Text(
                        text = reason,
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.error
                    )
                }
            }
        }

        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = AppSpacing.lg, vertical = AppSpacing.xs),
            shape = RoundedCornerShape(20.dp),
            color = scheme.surfaceContainer,
            border = amoledSurfaceBorder(subtle = true)
        ) {
            Column(
                modifier = Modifier.padding(AppSpacing.lg),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = stringResource(R.string.settings_base_dir),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = scheme.onSurface
                )

                OutlinedTextField(
                    value = editedPath,
                    onValueChange = { editedPath = it },
                    modifier = Modifier.fillMaxWidth(),
                    textStyle = MaterialTheme.typography.bodySmall.copy(
                        fontFamily = FontFamily.Monospace
                    ),
                    singleLine = false,
                    maxLines = 3,
                    shape = MaterialTheme.shapes.small,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = scheme.primary,
                        unfocusedBorderColor = scheme.outlineVariant,
                        focusedTextColor = scheme.onSurface,
                        unfocusedTextColor = scheme.onSurface
                    )
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = {
                            mainViewModel.resetBasePath()
                            editedPath = uiState.currentBasePath
                        },
                        modifier = Modifier.heightIn(min = AppDimens.minTouchTarget)
                    ) {
                        Icon(Icons.Default.RestartAlt, contentDescription = null, modifier = Modifier.size(AppDimens.iconSm))
                        Spacer(modifier = Modifier.width(AppSpacing.xs))
                        Text(stringResource(R.string.action_reset_default))
                    }

                    Button(
                        onClick = {
                            mainViewModel.setCustomBasePath(editedPath)
                        },
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier.heightIn(min = AppDimens.minTouchTarget)
                    ) {
                        Text(stringResource(R.string.action_apply_path))
                    }
                }
            }
        }

        SettingsGroupCard {
            SettingsListItem(
                headlineText = stringResource(R.string.settings_root_title),
                supportingText = stringResource(
                    if (uiState.isRootGranted) R.string.settings_root_active else R.string.settings_root_missing
                ),
                leadingIcon = if (uiState.isRootGranted) Icons.Default.CheckCircle else Icons.Default.Warning,
                trailingContent = {
                    StatusBadge(
                        text = stringResource(
                            if (uiState.isRootGranted) R.string.status_active else R.string.status_unavailable
                        ),
                        containerColor = if (uiState.isRootGranted) {
                            scheme.primaryContainer.copy(alpha = 0.65f)
                        } else {
                            scheme.errorContainer.copy(alpha = 0.65f)
                        },
                        contentColor = if (uiState.isRootGranted) scheme.onPrimaryContainer else scheme.onErrorContainer,
                        leadingDotColor = if (uiState.isRootGranted) scheme.primary else scheme.error,
                        borderColor = (if (uiState.isRootGranted) scheme.primary else scheme.error).copy(alpha = 0.35f)
                    )
                }
            )

            SettingsGroupDivider()

            SettingsListItem(
                headlineText = stringResource(R.string.settings_shizuku_title),
                supportingText = stringResource(
                    when {
                        access.isShizukuGranted -> R.string.settings_shizuku_granted
                        access.isShizukuAvailable -> R.string.settings_shizuku_available
                        else -> R.string.settings_shizuku_missing
                    }
                ),
                leadingIcon = if (access.isShizukuGranted) Icons.Default.CheckCircle else Icons.Default.Terminal,
                trailingContent = {
                    when {
                        access.isShizukuGranted -> StatusBadge(
                            text = stringResource(R.string.status_granted),
                            containerColor = scheme.primaryContainer.copy(alpha = 0.65f),
                            contentColor = scheme.onPrimaryContainer,
                            leadingDotColor = scheme.primary,
                            borderColor = scheme.primary.copy(alpha = 0.35f)
                        )
                        access.isShizukuAvailable -> FilledTonalButton(
                            onClick = { mainViewModel.requestShizukuPermission() },
                            shape = MaterialTheme.shapes.small,
                            contentPadding = PaddingValues(horizontal = AppSpacing.md, vertical = AppSpacing.xs),
                            modifier = Modifier.heightIn(min = AppDimens.minTouchTarget)
                        ) {
                            Text(stringResource(R.string.action_grant), style = MaterialTheme.typography.labelMedium)
                        }
                        else -> StatusBadge(
                            text = stringResource(R.string.status_unavailable),
                            containerColor = scheme.surfaceContainerHighest,
                            contentColor = scheme.onSurfaceVariant,
                            leadingDotColor = scheme.outline,
                            borderColor = scheme.outlineVariant
                        )
                    }
                }
            )

            SettingsGroupDivider()

            SettingsListItem(
                headlineText = stringResource(R.string.settings_saf_title),
                supportingText = if (access.isSafGranted) {
                    stringResource(R.string.settings_saf_granted)
                } else {
                    stringResource(R.string.settings_saf_missing)
                },
                leadingIcon = if (access.isSafGranted) Icons.Default.FolderOpen else Icons.Default.CreateNewFolder,
                trailingContent = {
                    Row(horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
                        if (access.isSafGranted) {
                            TextButton(
                                onClick = { mainViewModel.clearSafTreeUri() },
                                modifier = Modifier.heightIn(min = AppDimens.minTouchTarget)
                            ) {
                                Text(stringResource(R.string.action_clear), style = MaterialTheme.typography.labelMedium)
                            }
                        }
                        FilledTonalButton(
                            onClick = { safPickerLauncher.launch(null) },
                            shape = MaterialTheme.shapes.small,
                            contentPadding = PaddingValues(horizontal = AppSpacing.md, vertical = AppSpacing.xs),
                            modifier = Modifier.heightIn(min = AppDimens.minTouchTarget)
                        ) {
                            Text(stringResource(R.string.action_pick_folder), style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            )

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                SettingsGroupDivider()
                val allFilesGranted = access.hasAllFilesAccess
                SettingsListItem(
                    headlineText = stringResource(R.string.settings_all_files_title),
                    supportingText = stringResource(
                        if (allFilesGranted) R.string.settings_all_files_granted else R.string.settings_all_files_needed
                    ),
                    leadingIcon = if (allFilesGranted) Icons.Default.FolderOpen else Icons.Default.Lock,
                    trailingContent = {
                        if (allFilesGranted) {
                            StatusBadge(
                                text = stringResource(R.string.status_granted),
                                containerColor = scheme.primaryContainer.copy(alpha = 0.65f),
                                contentColor = scheme.onPrimaryContainer,
                                leadingDotColor = scheme.primary,
                                borderColor = scheme.primary.copy(alpha = 0.35f)
                            )
                        } else {
                            FilledTonalButton(
                                onClick = { openAllFilesAccessSettings(context) },
                                shape = MaterialTheme.shapes.small,
                                contentPadding = PaddingValues(horizontal = AppSpacing.md, vertical = AppSpacing.xs),
                                modifier = Modifier.heightIn(min = AppDimens.minTouchTarget)
                            ) {
                                Text(stringResource(R.string.action_grant), style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                )
            }
        }
    }
}
