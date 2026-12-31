package com.bedrock.addonsmanager.ui.screens

import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.ui.graphics.Path
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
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
import com.bedrock.addonsmanager.BuildConfig
import com.bedrock.addonsmanager.R
import com.bedrock.addonsmanager.data.source.StorageAccessMode
import com.bedrock.addonsmanager.ui.components.glassNavContentClearance
import com.bedrock.addonsmanager.ui.components.ScrollToTopButton
import com.bedrock.addonsmanager.ui.components.StatusBadge
import com.bedrock.addonsmanager.ui.components.openAllFilesAccessSettings
import com.bedrock.addonsmanager.ui.theme.*
import com.bedrock.addonsmanager.ui.viewmodel.MainViewModel
import java.util.Locale
import kotlin.math.roundToInt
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

    val context = LocalContext.current
    var showCustomColorPicker by remember { mutableStateOf(false) }
    var showBgAnimationSheet by remember { mutableStateOf(false) }
    var showAppIconSheet by remember { mutableStateOf(false) }
    var currentAppIcon by remember { mutableStateOf(AppIconManager.getCurrentIcon(context)) }

    val hasAnimatedBg = settings.backgroundAnimation != BackgroundAnimation.NONE
    val bottomContentPadding = if (LocalGlassNavBar.current) glassNavContentClearance() else AppSpacing.xxl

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
                    containerColor = if (hasAnimatedBg) Color.Transparent else MaterialTheme.colorScheme.surface,
                    scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer.copy(
                        alpha = if (hasAnimatedBg) 0.90f else 1f
                    )
                )
            )
        },
        containerColor = if (hasAnimatedBg) Color.Transparent else MaterialTheme.colorScheme.background,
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
                    LivePreviewCard(
                        cardColorStyle = settings.cardColorStyle,
                        glassStyle = settings.glassStyle
                    )
                }

                // Group 0: Display (Morphe-inspired)
                item(key = "header_display", contentType = "header") {
                    SettingsSectionHeader(
                        icon = Icons.Default.DisplaySettings,
                        title = stringResource(R.string.settings_section_display)
                    )
                }

                item(key = "group_display", contentType = "group") {
                    SettingsGroupCard {
                        SettingsSliderItem(
                            title = stringResource(R.string.settings_interface_scale),
                            valueLabel = { "${(it * 100).roundToInt()}%" },
                            value = settings.interfaceScale,
                            valueRange = 0.85f..1.25f,
                            steps = 7,
                            onValueChange = { themeViewModel.setInterfaceScale(it) }
                        )
                        SettingsGroupDivider()
                        ListItem(
                            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                            leadingContent = {
                                AppIconPreviewBadge(option = currentAppIcon, sizeDp = 40)
                            },
                            headlineContent = {
                                Text(
                                    text = stringResource(R.string.settings_app_icon),
                                    style = MaterialTheme.typography.bodyLarge
                                )
                            },
                            supportingContent = {
                                Text(
                                    text = currentAppIcon.displayName,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            },
                            trailingContent = {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            },
                            modifier = Modifier
                                .clickable { showAppIconSheet = true }
                                .padding(horizontal = 4.dp)
                        )
                    }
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
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.settings_theme_mode),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                                ThemeMode.entries.forEachIndexed { index, mode ->
                                    SegmentedButton(
                                        selected = settings.themeMode == mode,
                                        onClick = { themeViewModel.setThemeMode(mode) },
                                        shape = SegmentedButtonDefaults.itemShape(
                                            index = index,
                                            count = ThemeMode.entries.size
                                        ),
                                        icon = {
                                            Icon(
                                                imageVector = when (mode) {
                                                    ThemeMode.SYSTEM -> Icons.Default.Smartphone
                                                    ThemeMode.LIGHT -> Icons.Default.LightMode
                                                    ThemeMode.DARK -> Icons.Default.DarkMode
                                                },
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        },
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

                            Text(
                                text = stringResource(R.string.settings_color_style),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(top = 4.dp)
                            )
                            val availableColorStyles = remember {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                    ColorStyle.entries
                                } else {
                                    listOf(ColorStyle.PRESET, ColorStyle.MONOCHROME)
                                }
                            }
                            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                                availableColorStyles.forEachIndexed { index, style ->
                                    SegmentedButton(
                                        selected = settings.colorStyle == style,
                                        onClick = { themeViewModel.setColorStyle(style) },
                                        shape = SegmentedButtonDefaults.itemShape(
                                            index = index,
                                            count = availableColorStyles.size
                                        ),
                                        label = {
                                            Text(
                                                text = stringResource(
                                                    when (style) {
                                                        ColorStyle.PRESET -> R.string.settings_color_style_preset
                                                        ColorStyle.MATERIAL_YOU -> R.string.settings_color_style_dynamic
                                                        ColorStyle.MONOCHROME -> R.string.settings_color_style_mono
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

                        if (settings.colorStyle == ColorStyle.PRESET) {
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

                        SettingsGroupDivider()

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.settings_card_colors),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                                CardColorStyle.entries.forEachIndexed { index, style ->
                                    SegmentedButton(
                                        selected = settings.cardColorStyle == style,
                                        onClick = { themeViewModel.setCardColorStyle(style) },
                                        shape = SegmentedButtonDefaults.itemShape(
                                            index = index,
                                            count = CardColorStyle.entries.size
                                        ),
                                        label = {
                                            Text(
                                                text = stringResource(
                                                    when (style) {
                                                        CardColorStyle.DEFAULT -> R.string.settings_card_default
                                                        CardColorStyle.ACCENT -> R.string.settings_card_accent
                                                        CardColorStyle.GRADIENT -> R.string.settings_card_gradient
                                                        CardColorStyle.SOLID -> R.string.settings_card_solid
                                                    }
                                                ),
                                                style = MaterialTheme.typography.labelSmall,
                                                maxLines = 1
                                            )
                                        }
                                    )
                                }
                            }
                            Text(
                                text = stringResource(R.string.settings_card_colors_sub),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                // Group 2: AMOLED & Contrast (Shizuku-style)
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

                // Group 3: Effects (Morphe-inspired)
                item(key = "header_effects", contentType = "header") {
                    SettingsSectionHeader(
                        icon = Icons.Default.AutoAwesome,
                        title = stringResource(R.string.settings_section_effects)
                    )
                }

                item(key = "group_effects", contentType = "group") {
                    SettingsGroupCard {
                        SettingsSwitchItem(
                            headlineText = stringResource(R.string.settings_outlines_title),
                            supportingText = stringResource(R.string.settings_outlines_sub),
                            leadingIcon = Icons.Default.BorderStyle,
                            checked = settings.showOutlines,
                            onCheckedChange = { themeViewModel.setShowOutlines(it) }
                        )

                        SettingsGroupDivider()

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.settings_glass_style_title),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                                GlassStyle.entries.forEachIndexed { index, style ->
                                    SegmentedButton(
                                        selected = settings.glassStyle == style,
                                        onClick = { themeViewModel.setGlassStyle(style) },
                                        shape = SegmentedButtonDefaults.itemShape(
                                            index = index,
                                            count = GlassStyle.entries.size
                                        ),
                                        icon = {
                                            Icon(
                                                imageVector = when (style) {
                                                    GlassStyle.SOLID -> Icons.Default.BlurOff
                                                    GlassStyle.FROSTED -> Icons.Default.BlurOn
                                                    GlassStyle.LIQUID -> Icons.Default.WaterDrop
                                                },
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        },
                                        label = {
                                            Text(
                                                text = stringResource(
                                                    when (style) {
                                                        GlassStyle.SOLID -> R.string.settings_glass_style_solid
                                                        GlassStyle.FROSTED -> R.string.settings_glass_style_frosted
                                                        GlassStyle.LIQUID -> R.string.settings_glass_style_liquid
                                                    }
                                                ),
                                                style = MaterialTheme.typography.labelMedium,
                                                maxLines = 1
                                            )
                                        }
                                    )
                                }
                            }
                            Text(
                                text = stringResource(R.string.settings_glass_style_sub),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        AnimatedVisibility(visible = settings.glassStyle != GlassStyle.SOLID) {
                            Column {
                                SettingsGroupDivider()
                                SettingsSliderItem(
                                    title = stringResource(R.string.settings_blur_title),
                                    valueLabel = { "${(it * 100).roundToInt()}%" },
                                    value = settings.blurIntensity,
                                    valueRange = 0f..1f,
                                    steps = 0,
                                    onValueChange = { themeViewModel.setBlurIntensity(it) }
                                )
                            }
                        }

                        SettingsGroupDivider()

                        val bgSummary = if (settings.backgroundAnimation == BackgroundAnimation.RANDOM) {
                            "${settings.backgroundAnimation.displayName} • ${settings.randomAnimationCadence.displayName}"
                        } else {
                            settings.backgroundAnimation.displayName
                        }
                        SettingsListItem(
                            headlineText = stringResource(R.string.settings_bg_animation_title),
                            supportingText = bgSummary,
                            leadingIcon = Icons.Default.Shuffle,
                            onClick = { showBgAnimationSheet = true },
                            trailingContent = {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        )
                    }
                }

                // Group 4: Navigation & Layout
                item(key = "header_navigation", contentType = "header") {
                    SettingsSectionHeader(
                        icon = Icons.Default.Navigation,
                        title = stringResource(R.string.settings_section_navigation)
                    )
                }

                item(key = "group_navigation", contentType = "group") {
                    SettingsGroupCard {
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

                // Group 5: Layout & Shapes
                item(key = "header_layout", contentType = "header") {
                    SettingsSectionHeader(
                        icon = Icons.Default.Dashboard,
                        title = stringResource(R.string.settings_section_layout)
                    )
                }

                item(key = "group_layout", contentType = "group") {
                    SettingsGroupCard {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.RoundedCorner,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Column {
                                    Text(
                                        text = stringResource(R.string.settings_corner_style),
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = settings.cornerStyle.displayName,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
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

                        SettingsGroupDivider()

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.ViewCompact,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Column {
                                    Text(
                                        text = stringResource(R.string.settings_list_density),
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = settings.listDensity.displayName,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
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
                            supportingText = stringResource(R.string.settings_about_version, BuildConfig.VERSION_NAME),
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
                    .padding(end = 16.dp, bottom = glassNavContentClearance())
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

    if (showBgAnimationSheet) {
        BackgroundAnimationBottomSheet(
            selectedAnimation = settings.backgroundAnimation,
            selectedCadence = settings.randomAnimationCadence,
            parallaxEnabled = settings.parallaxEnabled,
            onSelectAnimation = { themeViewModel.setBackgroundAnimation(it) },
            onSelectCadence = { themeViewModel.setRandomAnimationCadence(it) },
            onToggleParallax = { themeViewModel.setParallaxEnabled(it) },
            onDismiss = { showBgAnimationSheet = false }
        )
    }

    if (showAppIconSheet) {
        AppIconPickerBottomSheet(
            selectedIcon = currentAppIcon,
            onSelectIcon = { option ->
                AppIconManager.applyIcon(context, option)
                currentAppIcon = option
                showAppIconSheet = false
            },
            onDismiss = { showAppIconSheet = false }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AppIconPickerBottomSheet(
    selectedIcon: AppIconOption,
    onSelectIcon: (AppIconOption) -> Unit,
    onDismiss: () -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = scheme.surfaceContainerLow,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = stringResource(R.string.settings_app_icon),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = scheme.onSurface
            )
            Text(
                text = stringResource(R.string.settings_app_icon_sheet_sub),
                style = MaterialTheme.typography.bodyMedium,
                color = scheme.onSurfaceVariant
            )

            val rows = remember { AppIconOption.entries.chunked(3) }
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                rows.forEach { rowItems ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        rowItems.forEach { option ->
                            val isSelected = option == selectedIcon
                            Surface(
                                onClick = { onSelectIcon(option) },
                                shape = RoundedCornerShape(20.dp),
                                color = if (isSelected) scheme.primaryContainer else scheme.surfaceContainer,
                                border = BorderStroke(
                                    width = if (isSelected) 1.5.dp else 1.dp,
                                    color = if (isSelected) scheme.primary else scheme.outlineVariant.copy(alpha = 0.45f)
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(104.dp)
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center,
                                    modifier = Modifier.padding(8.dp)
                                ) {
                                    AppIconPreviewBadge(option = option, sizeDp = 50)
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Text(
                                        text = option.displayName,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                        color = if (isSelected) scheme.onPrimaryContainer else scheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                        repeat(3 - rowItems.size) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }

            Text(
                text = stringResource(R.string.settings_app_icon_note),
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant
            )

            OutlinedButton(
                onClick = onDismiss,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                shape = CircleShape
            ) {
                Text(stringResource(R.string.action_cancel), fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun AppIconPreviewBadge(
    option: AppIconOption,
    sizeDp: Int
) {
    Surface(
        modifier = Modifier.size(sizeDp.dp),
        shape = RoundedCornerShape((sizeDp * 0.28f).dp),
        color = option.bgColor,
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f))
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val scaleX = size.width / 108f
            val scaleY = size.height / 108f
            fun p(x: Float, y: Float) = androidx.compose.ui.geometry.Offset(x * scaleX, y * scaleY)

            val topPath = Path().apply {
                moveTo(p(54f, 26f).x, p(54f, 26f).y)
                lineTo(p(78f, 40f).x, p(78f, 40f).y)
                lineTo(p(54f, 54f).x, p(54f, 54f).y)
                lineTo(p(30f, 40f).x, p(30f, 40f).y)
                close()
            }
            val leftPath = Path().apply {
                moveTo(p(30f, 40f).x, p(30f, 40f).y)
                lineTo(p(54f, 54f).x, p(54f, 54f).y)
                lineTo(p(54f, 82f).x, p(54f, 82f).y)
                lineTo(p(30f, 68f).x, p(30f, 68f).y)
                close()
            }
            val rightPath = Path().apply {
                moveTo(p(54f, 54f).x, p(54f, 54f).y)
                lineTo(p(78f, 40f).x, p(78f, 40f).y)
                lineTo(p(78f, 68f).x, p(78f, 68f).y)
                lineTo(p(54f, 82f).x, p(54f, 82f).y)
                close()
            }
            drawPath(topPath, option.topColor)
            drawPath(leftPath, option.leftColor)
            drawPath(rightPath, option.rightColor)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BackgroundAnimationBottomSheet(
    selectedAnimation: BackgroundAnimation,
    selectedCadence: RandomAnimationCadence,
    parallaxEnabled: Boolean,
    onSelectAnimation: (BackgroundAnimation) -> Unit,
    onSelectCadence: (RandomAnimationCadence) -> Unit,
    onToggleParallax: (Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = scheme.surfaceContainerLow,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = stringResource(R.string.settings_bg_animation_title),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = scheme.onSurface
            )
            Text(
                text = stringResource(R.string.settings_bg_animation_sheet_sub),
                style = MaterialTheme.typography.bodyMedium,
                color = scheme.onSurfaceVariant
            )

            // 3-column grid of animation options (matching Morphe layout)
            val rows = remember { BackgroundAnimation.entries.chunked(3) }
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                rows.forEach { rowItems ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        rowItems.forEach { anim ->
                            val isSelected = anim == selectedAnimation
                            Surface(
                                onClick = { onSelectAnimation(anim) },
                                shape = RoundedCornerShape(20.dp),
                                color = if (isSelected) scheme.primaryContainer else scheme.surfaceContainer,
                                border = BorderStroke(
                                    width = if (isSelected) 1.5.dp else 1.dp,
                                    color = if (isSelected) scheme.primary else scheme.outlineVariant.copy(alpha = 0.45f)
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(74.dp)
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center,
                                    modifier = Modifier.padding(6.dp)
                                ) {
                                    Icon(
                                        imageVector = animationIcon(anim),
                                        contentDescription = null,
                                        tint = if (isSelected) scheme.onPrimaryContainer else scheme.onSurfaceVariant,
                                        modifier = Modifier.size(22.dp)
                                    )
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(
                                        text = anim.displayName,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                        color = if (isSelected) scheme.onPrimaryContainer else scheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                        repeat(3 - rowItems.size) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }

            AnimatedVisibility(visible = selectedAnimation == BackgroundAnimation.RANDOM) {
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    RandomAnimationCadence.entries.forEachIndexed { index, cadence ->
                        SegmentedButton(
                            selected = selectedCadence == cadence,
                            onClick = { onSelectCadence(cadence) },
                            shape = SegmentedButtonDefaults.itemShape(
                                index = index,
                                count = RandomAnimationCadence.entries.size
                            ),
                            label = {
                                Text(
                                    text = cadence.displayName,
                                    style = MaterialTheme.typography.labelSmall,
                                    maxLines = 1
                                )
                            }
                        )
                    }
                }
            }

            Surface(
                shape = RoundedCornerShape(20.dp),
                color = scheme.surfaceContainer,
                border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.45f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onToggleParallax(!parallaxEnabled) }
            ) {
                ListItem(
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    leadingContent = {
                        Icon(
                            imageVector = Icons.Default.ScreenRotation,
                            contentDescription = null,
                            tint = scheme.onSurfaceVariant
                        )
                    },
                    headlineContent = {
                        Text(
                            text = stringResource(R.string.settings_parallax_title),
                            style = MaterialTheme.typography.bodyLarge
                        )
                    },
                    supportingContent = {
                        Text(
                            text = stringResource(R.string.settings_parallax_sub),
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurfaceVariant
                        )
                    },
                    trailingContent = {
                        Switch(checked = parallaxEnabled, onCheckedChange = onToggleParallax)
                    }
                )
            }

            Button(
                onClick = onDismiss,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                shape = CircleShape
            ) {
                Text(stringResource(R.string.action_apply), fontWeight = FontWeight.Bold)
            }
        }
    }
}

private fun animationIcon(animation: BackgroundAnimation): ImageVector = when (animation) {
    BackgroundAnimation.NONE -> Icons.Default.VisibilityOff
    BackgroundAnimation.CIRCLES -> Icons.Default.RadioButtonUnchecked
    BackgroundAnimation.RINGS -> Icons.Default.Adjust
    BackgroundAnimation.MESH -> Icons.Default.Tag
    BackgroundAnimation.SPACE -> Icons.Default.AutoAwesome
    BackgroundAnimation.SHAPES -> Icons.Default.Pentagon
    BackgroundAnimation.SNOW -> Icons.Default.AcUnit
    BackgroundAnimation.GRID -> Icons.Default.GridOn
    BackgroundAnimation.PARTICLES -> Icons.Default.Grain
    BackgroundAnimation.LAVA_LAMP -> Icons.Default.WaterDrop
    BackgroundAnimation.RANDOM -> Icons.Default.Shuffle
}

@Composable
private fun SettingsSliderItem(
    title: String,
    valueLabel: (Float) -> String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    steps: Int,
    onValueChange: (Float) -> Unit
) {
    // Local drag state; persist once on release instead of a DataStore write
    // per tick. External value changes (reset/other screen) re-sync.
    var localValue by remember(value) { mutableFloatStateOf(value) }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = valueLabel(localValue),
                style = MaterialTheme.typography.labelLarge.tabular(),
                color = MaterialTheme.colorScheme.primary
            )
        }
        Slider(
            value = localValue,
            onValueChange = { localValue = it },
            onValueChangeFinished = { onValueChange(localValue) },
            valueRange = valueRange,
            steps = steps,
            modifier = Modifier.semantics {
                contentDescription = title
                stateDescription = valueLabel(localValue)
            }
        )
    }
}

/**
 * Grouped rounded container card with hairline border and crisp dividers,
 * inspired by modern Material 3 / Shizuku / Morphe appearance settings.
 */
@Composable
private fun SettingsGroupCard(
    content: @Composable ColumnScope.() -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    val isAmoled = LocalIsAmoledBlack.current
    val isHighContrast = LocalHighContrast.current
    val showOutlines = LocalShowOutlines.current
    val borderStroke = when {
        isHighContrast -> BorderStroke(1.25.dp, scheme.outline.copy(alpha = 0.85f))
        !showOutlines -> null
        isAmoled -> BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.8f))
        else -> BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.45f))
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
        border = borderStroke,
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
private fun LivePreviewCard(
    cardColorStyle: CardColorStyle,
    glassStyle: GlassStyle
) {
    val scheme = MaterialTheme.colorScheme
    val previewDescription = stringResource(R.string.settings_preview)
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp)
            .clearAndSetSemantics { contentDescription = previewDescription },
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
                    text = glassStyle.displayName,
                    containerColor = scheme.primaryContainer.copy(alpha = 0.55f),
                    contentColor = scheme.onPrimaryContainer,
                    borderColor = scheme.primary.copy(alpha = 0.35f)
                )
            }

            val previewModifier = when (cardColorStyle) {
                CardColorStyle.GRADIENT -> Modifier
                    .fillMaxWidth()
                    .clip(MaterialTheme.shapes.medium)
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(
                                scheme.primaryContainer.copy(alpha = 0.85f),
                                scheme.tertiaryContainer.copy(alpha = 0.85f)
                            )
                        )
                    )
                CardColorStyle.ACCENT -> Modifier
                    .fillMaxWidth()
                    .clip(MaterialTheme.shapes.medium)
                    .background(scheme.primaryContainer.copy(alpha = 0.55f))
                CardColorStyle.SOLID -> Modifier
                    .fillMaxWidth()
                    .clip(MaterialTheme.shapes.medium)
                    .background(scheme.primary.copy(alpha = 0.90f))
                CardColorStyle.DEFAULT -> Modifier
                    .fillMaxWidth()
                    .clip(MaterialTheme.shapes.medium)
                    .background(scheme.surfaceContainerHigh)
            }
            val previewContentColor = if (cardColorStyle == CardColorStyle.SOLID) {
                scheme.onPrimary
            } else {
                scheme.onSurface
            }
            val previewSubColor = if (cardColorStyle == CardColorStyle.SOLID) {
                scheme.onPrimary.copy(alpha = 0.82f)
            } else {
                scheme.onSurfaceVariant
            }

            Surface(
                color = Color.Transparent,
                shape = MaterialTheme.shapes.medium,
                border = amoledSurfaceBorder(subtle = true),
                modifier = previewModifier
            ) {
                Row(
                    modifier = Modifier.padding(AppSpacing.md),
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.md),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        modifier = Modifier.size(44.dp),
                        shape = MaterialTheme.shapes.medium,
                        color = if (cardColorStyle == CardColorStyle.SOLID) {
                            scheme.onPrimary.copy(alpha = 0.2f)
                        } else {
                            scheme.primaryContainer
                        }
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.Extension,
                                contentDescription = null,
                                tint = if (cardColorStyle == CardColorStyle.SOLID) {
                                    scheme.onPrimary
                                } else {
                                    scheme.onPrimaryContainer
                                },
                                modifier = Modifier.size(AppDimens.iconLg)
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.settings_example_addon),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = previewContentColor
                        )
                        Text(
                            text = stringResource(R.string.settings_example_meta),
                            style = MaterialTheme.typography.bodySmall.tabular(),
                            color = previewSubColor
                        )
                    }
                    Switch(checked = true, onCheckedChange = null)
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
    onClick: (() -> Unit)? = null,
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
        modifier = Modifier
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 4.dp)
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
                onCheckedChange = null
            )
        },
        modifier = Modifier
            .alpha(if (enabled) 1f else 0.5f)
            .toggleable(
                value = checked,
                enabled = enabled,
                role = Role.Switch,
                onValueChange = onCheckedChange
            )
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
