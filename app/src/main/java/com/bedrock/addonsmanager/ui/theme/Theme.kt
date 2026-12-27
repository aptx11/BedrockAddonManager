package com.bedrock.addonsmanager.ui.theme

import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

/** Composition local to expose list density throughout the tree. */
val LocalListDensity = staticCompositionLocalOf { ListDensity.COMFORTABLE }

/** Composition local to expose corner style throughout the tree. */
val LocalCornerStyle = staticCompositionLocalOf { CornerStyle.ROUNDED }

/** Composition local indicating Pure AMOLED Black mode is active. */
val LocalIsAmoledBlack = staticCompositionLocalOf { false }

/**
 * Applies AMOLED black overrides to any dark ColorScheme.
 * Keeps true #000000 surfaces with distinct container steps and crisp outlineVariant
 * so cards, chips, and bottom bars remain clearly separated without grey wash.
 */
private fun ColorScheme.withAmoledBlack(): ColorScheme = copy(
    background = Color.Black,
    surface = Color.Black,
    surfaceContainerLowest = Color.Black,
    surfaceContainerLow = Color(0xFF0A0A0A),
    surfaceContainer = Color(0xFF111111),
    surfaceContainerHigh = Color(0xFF191919),
    surfaceContainerHighest = Color(0xFF222222),
    surfaceVariant = Color(0xFF262626),
    outlineVariant = Color(0xFF333333)
)

/** Returns a subtle border in AMOLED mode for crisp visual separation on #000000. */
@Composable
fun amoledSurfaceBorder(isHighlighted: Boolean = false): BorderStroke? {
    val isAmoled = LocalIsAmoledBlack.current
    return when {
        isHighlighted -> BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
        isAmoled -> BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        else -> null
    }
}

private fun shapesForStyle(style: CornerStyle): Shapes = when (style) {
    CornerStyle.ROUNDED -> Shapes(
        extraSmall = RoundedCornerShape(4.dp),
        small = RoundedCornerShape(8.dp),
        medium = RoundedCornerShape(16.dp),
        large = RoundedCornerShape(24.dp),
        extraLarge = RoundedCornerShape(28.dp)
    )
    CornerStyle.SOFT -> Shapes(
        extraSmall = RoundedCornerShape(4.dp),
        small = RoundedCornerShape(6.dp),
        medium = RoundedCornerShape(12.dp),
        large = RoundedCornerShape(16.dp),
        extraLarge = RoundedCornerShape(20.dp)
    )
    CornerStyle.SHARP -> Shapes(
        extraSmall = RoundedCornerShape(2.dp),
        small = RoundedCornerShape(4.dp),
        medium = RoundedCornerShape(4.dp),
        large = RoundedCornerShape(6.dp),
        extraLarge = RoundedCornerShape(8.dp)
    )
}

private fun customColorScheme(accent: Color, isDark: Boolean): ColorScheme {
    val onAccent = if (accent.luminance() > 0.5f) Color.Black else Color.White
    return if (isDark) {
        darkColorScheme(
            primary = accent,
            onPrimary = onAccent,
            primaryContainer = accent.copy(alpha = 0.28f),
            onPrimaryContainer = Color.White,
            secondary = accent.copy(alpha = 0.75f),
            onSecondary = onAccent,
            background = Color(0xFF1C1B1F),
            onBackground = Color(0xFFE6E1E5),
            surface = Color(0xFF1C1B1F),
            onSurface = Color(0xFFE6E1E5),
            surfaceVariant = Color(0xFF49454F),
            onSurfaceVariant = Color(0xFFCAC4D0),
            surfaceContainerLowest = Color(0xFF110F13),
            surfaceContainerLow = Color(0xFF1C1B1F),
            surfaceContainer = Color(0xFF211F26),
            surfaceContainerHigh = Color(0xFF2B2930),
            surfaceContainerHighest = Color(0xFF36343B),
            outline = Color(0xFF938F99),
            outlineVariant = Color(0xFF49454F),
            error = Color(0xFFF2B8B5),
            onError = Color(0xFF601410),
            errorContainer = Color(0xFF8C1D18),
            onErrorContainer = Color(0xFFF9DEDC)
        )
    } else {
        lightColorScheme(
            primary = accent,
            onPrimary = onAccent,
            primaryContainer = accent.copy(alpha = 0.16f),
            onPrimaryContainer = Color(0xFF1C1B1F),
            secondary = accent.copy(alpha = 0.7f),
            onSecondary = onAccent,
            background = Color(0xFFFFFBFE),
            onBackground = Color(0xFF1C1B1F),
            surface = Color(0xFFFFFBFE),
            onSurface = Color(0xFF1C1B1F),
            surfaceVariant = Color(0xFFE7E0EC),
            onSurfaceVariant = Color(0xFF49454F),
            surfaceContainerLowest = Color(0xFFFFFFFF),
            surfaceContainerLow = Color(0xFFF7F2FA),
            surfaceContainer = Color(0xFFF3EDF7),
            surfaceContainerHigh = Color(0xFFECE6F0),
            surfaceContainerHighest = Color(0xFFE6E0E9),
            outline = Color(0xFF79747E),
            outlineVariant = Color(0xFFCAC4D0),
            error = Color(0xFFB3261E),
            onError = Color(0xFFFFFFFF),
            errorContainer = Color(0xFFF9DEDC),
            onErrorContainer = Color(0xFF410E0B)
        )
    }
}

@Composable
fun BedrockAddonManagerTheme(
    settings: ThemeSettings = ThemeSettings(),
    content: @Composable () -> Unit
) {
    val context = LocalContext.current

    val isDarkTheme = when (settings.themeMode) {
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }

    val isAmoledActive = isDarkTheme && settings.amoledBlack

    val colorScheme = when {
        settings.dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            if (isDarkTheme) dynamicDarkColorScheme(context)
            else dynamicLightColorScheme(context)
        }
        settings.customAccentColor != null -> {
            customColorScheme(settings.customAccentColor, isDarkTheme)
        }
        else -> {
            if (isDarkTheme) settings.themePreset.darkScheme
            else settings.themePreset.lightScheme
        }
    }.let { scheme ->
        if (isAmoledActive) scheme.withAmoledBlack() else scheme
    }

    val shapes = shapesForStyle(settings.cornerStyle)

    CompositionLocalProvider(
        LocalListDensity provides settings.listDensity,
        LocalCornerStyle provides settings.cornerStyle,
        LocalIsAmoledBlack provides isAmoledActive
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            shapes = shapes,
            typography = Typography(),
            content = content
        )
    }
}
