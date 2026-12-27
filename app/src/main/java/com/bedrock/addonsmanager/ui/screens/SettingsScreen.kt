package com.bedrock.addonsmanager.ui.screens

import android.os.Build
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bedrock.addonsmanager.ui.components.openAllFilesAccessSettings
import com.bedrock.addonsmanager.ui.theme.*
import com.bedrock.addonsmanager.ui.viewmodel.MainViewModel
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    themeViewModel: ThemeViewModel,
    mainViewModel: MainViewModel? = null,
    onBack: (() -> Unit)? = null
) {
    val settings by themeViewModel.themeSettings.collectAsState()
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

    var showCustomColorPicker by remember { mutableStateOf(false) }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            LargeTopAppBar(
                title = { Text("Settings") },
                navigationIcon = {
                    if (onBack != null) {
                        IconButton(onClick = onBack) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Back"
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
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            item(key = "preview") {
                LivePreviewCard()
            }

            item(key = "header_theme") {
                SettingsSectionHeader(
                    icon = Icons.Default.Palette,
                    title = "Theme & Colors"
                )
            }

            item(key = "theme_mode") {
                SettingsListItem(
                    headlineText = "Theme Mode",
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
                                            text = when (mode) {
                                                ThemeMode.SYSTEM -> "Auto"
                                                ThemeMode.LIGHT -> "Light"
                                                ThemeMode.DARK -> "Dark"
                                            },
                                            fontSize = 12.sp,
                                            maxLines = 1
                                        )
                                    }
                                )
                            }
                        }
                    }
                )
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                item(key = "dynamic_color") {
                    SettingsSwitchItem(
                        headlineText = "Material You",
                        supportingText = "Use wallpaper-based dynamic colors",
                        leadingIcon = Icons.Default.AutoAwesome,
                        checked = settings.dynamicColor,
                        onCheckedChange = { themeViewModel.setDynamicColor(it) }
                    )
                }
            }

            if (!settings.dynamicColor) {
                item(key = "accent_label") {
                    SettingsListItem(
                        headlineText = "Accent Color",
                        supportingText = if (settings.customAccentColor != null) "Custom color" else settings.themePreset.displayName,
                        leadingIcon = Icons.Default.ColorLens
                    )
                }

                item(key = "accent_presets") {
                    ColorPresetRow(
                        selectedPreset = if (settings.customAccentColor == null) settings.themePreset else null,
                        onPresetSelected = { themeViewModel.setThemePreset(it) },
                        customColor = settings.customAccentColor,
                        onCustomColorClick = { showCustomColorPicker = true }
                    )
                }
            }

            item(key = "header_amoled") {
                SettingsSectionHeader(
                    icon = Icons.Default.Contrast,
                    title = "AMOLED & Contrast"
                )
            }

            item(key = "amoled_switch") {
                SettingsSwitchItem(
                    headlineText = "Pure AMOLED Black",
                    supportingText = "True #000000 backgrounds with crisp outline borders (dark theme)",
                    leadingIcon = Icons.Default.BrightnessLow,
                    checked = settings.amoledBlack,
                    onCheckedChange = { themeViewModel.setAmoledBlack(it) }
                )
            }

            item(key = "header_layout") {
                SettingsSectionHeader(
                    icon = Icons.Default.Dashboard,
                    title = "Layout & Shapes"
                )
            }

            item(key = "corner_style") {
                SettingsListItem(
                    headlineText = "Corner Style",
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
                                            text = when (style) {
                                                CornerStyle.ROUNDED -> "Round"
                                                CornerStyle.SOFT -> "Soft"
                                                CornerStyle.SHARP -> "Sharp"
                                            },
                                            fontSize = 12.sp,
                                            maxLines = 1
                                        )
                                    }
                                )
                            }
                        }
                    }
                )
            }

            item(key = "list_density") {
                SettingsListItem(
                    headlineText = "List Density",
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
                                            text = when (density) {
                                                ListDensity.COMFORTABLE -> "Cozy"
                                                ListDensity.COMPACT -> "Dense"
                                            },
                                            fontSize = 12.sp,
                                            maxLines = 1
                                        )
                                    }
                                )
                            }
                        }
                    }
                )
            }

            if (mainViewModel != null) {
                item(key = "storage_section") {
                    StorageBehaviorSection(mainViewModel = mainViewModel)
                }
            }

            item(key = "header_about") {
                SettingsSectionHeader(
                    icon = Icons.Default.Info,
                    title = "About"
                )
            }

            item(key = "about_item") {
                SettingsListItem(
                    headlineText = "Bedrock Addons Manager",
                    supportingText = "v1.1.0 • Material Design 3",
                    leadingIcon = Icons.Default.Extension
                )
            }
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

@Composable
private fun LivePreviewCard() {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainer,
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
            Text(
                text = "Preview",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            ElevatedCard(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.medium,
                colors = CardDefaults.elevatedCardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                )
            ) {
                Surface(
                    color = Color.Transparent,
                    shape = MaterialTheme.shapes.medium,
                    border = amoledSurfaceBorder()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            modifier = Modifier.size(44.dp),
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.primaryContainer
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.Extension,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Example Addon",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "[1, 0, 0] • 2.4 MB",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(checked = true, onCheckedChange = null)
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = true,
                    onClick = {},
                    label = { Text("Active") },
                    leadingIcon = {
                        Icon(
                            Icons.Default.Check,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                )
                FilterChip(
                    selected = false,
                    onClick = {},
                    label = { Text("Inactive") }
                )
                Spacer(modifier = Modifier.weight(1f))
                FilledTonalButton(onClick = {}) {
                    Text("Install")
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
            .padding(horizontal = 16.dp, vertical = 8.dp),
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
            label = "Custom",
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
                "Custom Accent Color",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(16.dp),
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
                        text = "Hue",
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
                        text = "Saturation",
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
                        text = "Brightness",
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
                    label = { Text("Hex Color") },
                    prefix = { Text("#") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium
                )
            }
        },
        confirmButton = {
            Button(onClick = { onColorSelected(currentColor) }) {
                Text("Apply", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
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
            .padding(start = 16.dp, end = 16.dp, top = 24.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(20.dp)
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
                onCheckedChange = onCheckedChange
            )
        },
        modifier = Modifier
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 4.dp)
    )
}

@Composable
private fun StorageBehaviorSection(mainViewModel: MainViewModel) {
    val uiState by mainViewModel.uiState.collectAsState()
    val context = LocalContext.current
    var editedPath by remember(uiState.currentBasePath) { mutableStateOf(uiState.currentBasePath) }

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        SettingsSectionHeader(
            icon = Icons.Default.Folder,
            title = "Storage & Behavior"
        )

        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp),
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = amoledSurfaceBorder()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Base Mojang Directory",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )

                OutlinedTextField(
                    value = editedPath,
                    onValueChange = { editedPath = it },
                    modifier = Modifier.fillMaxWidth(),
                    textStyle = MaterialTheme.typography.bodySmall.copy(
                        fontFamily = FontFamily.Monospace,
                        fontSize = 12.sp
                    ),
                    singleLine = false,
                    maxLines = 3,
                    shape = MaterialTheme.shapes.small,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                        focusedTextColor = MaterialTheme.colorScheme.onSurface,
                        unfocusedTextColor = MaterialTheme.colorScheme.onSurface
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
                        }
                    ) {
                        Icon(Icons.Default.RestartAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Reset Default")
                    }

                    Button(
                        onClick = {
                            mainViewModel.setCustomBasePath(editedPath)
                        },
                        shape = MaterialTheme.shapes.small
                    ) {
                        Text("Apply Path")
                    }
                }
            }
        }

        SettingsListItem(
            headlineText = "Root Access (libsu)",
            supportingText = if (uiState.isRootGranted) "Root access active" else "Root not detected",
            leadingIcon = if (uiState.isRootGranted) Icons.Default.CheckCircle else Icons.Default.Warning,
            trailingContent = {
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = if (uiState.isRootGranted) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.errorContainer
                ) {
                    Text(
                        text = if (uiState.isRootGranted) "ACTIVE" else "UNAVAILABLE",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (uiState.isRootGranted) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }
        )

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val allFilesGranted = uiState.storageAccess.hasAllFilesAccess
            SettingsListItem(
                headlineText = "All Files Access",
                supportingText = if (allFilesGranted) "Granted for shared storage paths" else "Needed for /storage/emulated/0/... without root",
                leadingIcon = if (allFilesGranted) Icons.Default.FolderOpen else Icons.Default.Lock,
                trailingContent = {
                    if (allFilesGranted) {
                        Surface(
                            shape = MaterialTheme.shapes.small,
                            color = MaterialTheme.colorScheme.primaryContainer
                        ) {
                            Text(
                                text = "GRANTED",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    } else {
                        FilledTonalButton(
                            onClick = { openAllFilesAccessSettings(context) },
                            shape = MaterialTheme.shapes.small,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                        ) {
                            Text("Grant", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            )
        }
    }
}
