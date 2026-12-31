package com.bedrock.addonsmanager.ui.theme

import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Centralized spacing scale aligned with the 4dp Material 3 grid. */
object AppSpacing {
    val xxs = 2.dp
    val xs = 4.dp
    val sm = 8.dp
    val md = 12.dp
    val lg = 16.dp
    val xl = 24.dp
    val xxl = 32.dp
}

/** Centralized corner radii used alongside dynamic [MaterialTheme.shapes]. */
object AppRadius {
    val xs = 4.dp
    val sm = 8.dp
    val md = 12.dp
    val lg = 16.dp
    val xl = 24.dp
    val extraLarge = 28.dp
}

/** Accessibility and layout sizing constants. */
object AppDimens {
    val minTouchTarget = 48.dp
    val iconSm = 16.dp
    val iconMd = 20.dp
    val iconLg = 24.dp
    val emptyStateCircle = 76.dp
    val emptyStateIcon = 36.dp
    val worldIconCozy = 68.dp
    val worldIconCompact = 48.dp
    val packIconCozy = 54.dp
    val packIconCompact = 42.dp
}

/** Returns a copy of this [TextStyle] with tabular lining numerals (`tnum`). */
fun TextStyle.tabular(): TextStyle = copy(fontFeatureSettings = "tnum")

/**
 * Thoughtfully crafted Material 3 typography scale with clear visual hierarchy,
 * consistent weights, balanced letter spacing, and comfortable line heights.
 */
val AppTypography = Typography(
    displayLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 57.sp,
        lineHeight = 64.sp,
        letterSpacing = (-0.25).sp
    ),
    displayMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 45.sp,
        lineHeight = 52.sp,
        letterSpacing = 0.sp
    ),
    displaySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 36.sp,
        lineHeight = 44.sp,
        letterSpacing = 0.sp
    ),
    headlineLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 32.sp,
        lineHeight = 40.sp,
        letterSpacing = (-0.2).sp
    ),
    headlineMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 28.sp,
        lineHeight = 36.sp,
        letterSpacing = 0.sp
    ),
    headlineSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 24.sp,
        lineHeight = 32.sp,
        letterSpacing = 0.sp
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 22.sp,
        lineHeight = 28.sp,
        letterSpacing = (-0.15).sp
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 24.sp,
        letterSpacing = 0.1.sp
    ),
    titleSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.1.sp
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 24.sp,
        letterSpacing = 0.2.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.15.sp
    ),
    bodySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.2.sp
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.1.sp
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.4.sp
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 11.sp,
        lineHeight = 14.sp,
        letterSpacing = 0.4.sp
    )
)

/** Composition locals for UI customization throughout the tree. */
val LocalListDensity = staticCompositionLocalOf { ListDensity.COMFORTABLE }
val LocalCornerStyle = staticCompositionLocalOf { CornerStyle.ROUNDED }
val LocalIsAmoledBlack = staticCompositionLocalOf { false }
val LocalBlackBackgroundOnly = staticCompositionLocalOf { false }
val LocalHighContrast = staticCompositionLocalOf { false }
val LocalGlassNavBar = staticCompositionLocalOf { true }
val LocalAlwaysShowNavBar = staticCompositionLocalOf { true }
val LocalShowScrollToTopButton = compositionLocalOf { true }
val LocalInterfaceScale = staticCompositionLocalOf { 1.0f }
val LocalColorStyle = staticCompositionLocalOf { ColorStyle.PRESET }
val LocalCardColorStyle = staticCompositionLocalOf { CardColorStyle.DEFAULT }
val LocalShowOutlines = staticCompositionLocalOf { true }
val LocalGlassStyle = compositionLocalOf { GlassStyle.FROSTED }
val LocalBlurIntensity = compositionLocalOf { 0.45f }
val LocalBackgroundAnimation = staticCompositionLocalOf { BackgroundAnimation.NONE }
val LocalRandomAnimationCadence = staticCompositionLocalOf { RandomAnimationCadence.ON_LAUNCH }
val LocalParallaxEnabled = staticCompositionLocalOf { false }

private fun monochromeColorScheme(isDark: Boolean): ColorScheme =
    if (isDark) {
        darkColorScheme(
            primary = Color(0xFFE4E4E8),
            onPrimary = Color(0xFF141416),
            primaryContainer = Color(0xFF333338),
            onPrimaryContainer = Color(0xFFF5F5F7),
            secondary = Color(0xFFB8B8C0),
            onSecondary = Color(0xFF1D1D20),
            secondaryContainer = Color(0xFF2D2D32),
            onSecondaryContainer = Color(0xFFE4E4E8),
            tertiary = Color(0xFFCFCFD6),
            onTertiary = Color(0xFF1B1B1E),
            background = Color(0xFF141416),
            onBackground = Color(0xFFECECEF),
            surface = Color(0xFF141416),
            onSurface = Color(0xFFECECEF),
            surfaceVariant = Color(0xFF3A3A40),
            onSurfaceVariant = Color(0xFFC2C2CA),
            surfaceContainerLowest = Color(0xFF0C0C0E),
            surfaceContainerLow = Color(0xFF161619),
            surfaceContainer = Color(0xFF1C1C20),
            surfaceContainerHigh = Color(0xFF25252A),
            surfaceContainerHighest = Color(0xFF303036),
            outline = Color(0xFF888892),
            outlineVariant = Color(0xFF3E3E46),
            error = Color(0xFFFFB4AB),
            onError = Color(0xFF690005),
            errorContainer = Color(0xFF93000A),
            onErrorContainer = Color(0xFFFFDAD6)
        )
    } else {
        lightColorScheme(
            primary = Color(0xFF202024),
            onPrimary = Color(0xFFFFFFFF),
            primaryContainer = Color(0xFFE0E0E5),
            onPrimaryContainer = Color(0xFF121214),
            secondary = Color(0xFF52525A),
            onSecondary = Color(0xFFFFFFFF),
            secondaryContainer = Color(0xFFE8E8EC),
            onSecondaryContainer = Color(0xFF1C1C20),
            tertiary = Color(0xFF45454C),
            onTertiary = Color(0xFFFFFFFF),
            background = Color(0xFFFAFAFC),
            onBackground = Color(0xFF18181B),
            surface = Color(0xFFFAFAFC),
            onSurface = Color(0xFF18181B),
            surfaceVariant = Color(0xFFE6E6EC),
            onSurfaceVariant = Color(0xFF484850),
            surfaceContainerLowest = Color(0xFFFFFFFF),
            surfaceContainerLow = Color(0xFFF4F4F7),
            surfaceContainer = Color(0xFFEEEEF2),
            surfaceContainerHigh = Color(0xFFE7E7EC),
            surfaceContainerHighest = Color(0xFFE0E0E6),
            outline = Color(0xFF72727A),
            outlineVariant = Color(0xFFC8C8D0),
            error = Color(0xFFBA1A1A),
            onError = Color(0xFFFFFFFF),
            errorContainer = Color(0xFFFFDAD6),
            onErrorContainer = Color(0xFF410002)
        )
    }

/**
 * Applies AMOLED black overrides to any dark ColorScheme.
 * When [backgroundOnly] is true, keeps cards, dialogs, and menus in normal dark tones.
 */
private fun ColorScheme.withAmoledBlack(backgroundOnly: Boolean): ColorScheme =
    if (backgroundOnly) {
        copy(
            background = Color.Black,
            surface = Color.Black,
            surfaceContainerLowest = Color.Black
        )
    } else {
        copy(
            background = Color.Black,
            surface = Color.Black,
            surfaceContainerLowest = Color.Black,
            surfaceContainerLow = Color(0xFF09090B),
            surfaceContainer = Color(0xFF101014),
            surfaceContainerHigh = Color(0xFF18181E),
            surfaceContainerHighest = Color(0xFF22222A),
            surfaceVariant = Color(0xFF24242C),
            outline = Color(0xFF6B6B76),
            outlineVariant = Color(0xFF2C2C36)
        )
    }

/** Strengthens text and outline contrast for crisper legibility across surfaces. */
private fun ColorScheme.withHighContrast(isDark: Boolean): ColorScheme =
    if (isDark) {
        copy(
            onBackground = Color.White,
            onSurface = Color.White,
            onSurfaceVariant = Color(0xFFE2E2EA),
            outline = Color(0xFFA8A8B3),
            outlineVariant = Color(0xFF5A5A66)
        )
    } else {
        copy(
            onBackground = Color.Black,
            onSurface = Color.Black,
            onSurfaceVariant = Color(0xFF24242A),
            outline = Color(0xFF3E3E48),
            outlineVariant = Color(0xFF7D7D8A)
        )
    }

/**
 * Returns a tuned hairline border for clean visual separation when Outlines,
 * AMOLED Black, or High Contrast mode is enabled.
 */
@Composable
fun amoledSurfaceBorder(
    isHighlighted: Boolean = false,
    subtle: Boolean = false
): BorderStroke? {
    val isAmoled = LocalIsAmoledBlack.current
    val isHighContrast = LocalHighContrast.current
    val showOutlines = LocalShowOutlines.current
    return when {
        isHighlighted -> BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
        isHighContrast -> BorderStroke(
            width = if (subtle) 1.dp else 1.25.dp,
            color = MaterialTheme.colorScheme.outline.copy(alpha = if (subtle) 0.7f else 0.95f)
        )
        // AMOLED cards are near-black on black: keep a visible edge even when
        // outlines are off, otherwise separation disappears entirely.
        isAmoled -> BorderStroke(
            width = 1.dp,
            color = MaterialTheme.colorScheme.outline.copy(alpha = if (subtle) 0.55f else 0.75f)
        )
        !showOutlines -> null
        showOutlines -> BorderStroke(
            width = if (subtle) 0.75.dp else 1.dp,
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = if (subtle) 0.35f else 0.55f)
        )
        else -> null
    }
}

private fun shapesForStyle(style: CornerStyle): Shapes = when (style) {
    CornerStyle.ROUNDED -> Shapes(
        extraSmall = RoundedCornerShape(AppRadius.xs),
        small = RoundedCornerShape(AppRadius.sm),
        medium = RoundedCornerShape(AppRadius.lg),
        large = RoundedCornerShape(AppRadius.xl),
        extraLarge = RoundedCornerShape(AppRadius.extraLarge)
    )
    CornerStyle.SOFT -> Shapes(
        extraSmall = RoundedCornerShape(AppRadius.xs),
        small = RoundedCornerShape(6.dp),
        medium = RoundedCornerShape(AppRadius.md),
        large = RoundedCornerShape(AppRadius.lg),
        extraLarge = RoundedCornerShape(20.dp)
    )
    CornerStyle.SHARP -> Shapes(
        extraSmall = RoundedCornerShape(2.dp),
        small = RoundedCornerShape(AppRadius.xs),
        medium = RoundedCornerShape(AppRadius.xs),
        large = RoundedCornerShape(6.dp),
        extraLarge = RoundedCornerShape(AppRadius.sm)
    )
}

internal fun contrastRatio(a: Color, b: Color): Float {
    val lumA = a.luminance()
    val lumB = b.luminance()
    val lighter = maxOf(lumA, lumB)
    val darker = minOf(lumA, lumB)
    return (lighter + 0.05f) / (darker + 0.05f)
}

/** Black or white, whichever is more readable on [background]. */
internal fun bestOnColor(background: Color): Color =
    if (contrastRatio(background, Color.Black) >= contrastRatio(background, Color.White)) {
        Color.Black
    } else {
        Color.White
    }

private fun customColorScheme(accent: Color, isDark: Boolean): ColorScheme {
    val onAccent = bestOnColor(accent)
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
    val baseDensity = LocalDensity.current
    val scaledDensity = remember(baseDensity, settings.interfaceScale) {
        Density(
            density = baseDensity.density * settings.interfaceScale,
            fontScale = baseDensity.fontScale
        )
    }

    val isDarkTheme = when (settings.themeMode) {
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }

    val isAmoledActive = isDarkTheme && settings.amoledBlack

    val colorScheme = remember(
        settings.colorStyle, settings.dynamicColor, settings.customAccentColor,
        settings.themePreset, isDarkTheme, isAmoledActive,
        settings.blackBackgroundOnly, settings.highContrast, context
    ) {
        when {
        settings.colorStyle == ColorStyle.MONOCHROME -> {
            monochromeColorScheme(isDarkTheme)
        }
        (settings.colorStyle == ColorStyle.MATERIAL_YOU || settings.dynamicColor) &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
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
        if (isAmoledActive) scheme.withAmoledBlack(settings.blackBackgroundOnly) else scheme
        }.let { scheme ->
            if (settings.highContrast) scheme.withHighContrast(isDarkTheme) else scheme
        }
    }

    val shapes = remember(settings.cornerStyle) { shapesForStyle(settings.cornerStyle) }
    val useGlassNavBar = settings.glassStyle != GlassStyle.SOLID

    CompositionLocalProvider(
        LocalDensity provides scaledDensity,
        LocalListDensity provides settings.listDensity,
        LocalCornerStyle provides settings.cornerStyle,
        LocalIsAmoledBlack provides isAmoledActive,
        LocalBlackBackgroundOnly provides (isAmoledActive && settings.blackBackgroundOnly),
        LocalHighContrast provides settings.highContrast,
        LocalGlassNavBar provides useGlassNavBar,
        LocalAlwaysShowNavBar provides settings.alwaysShowNavBar,
        LocalShowScrollToTopButton provides settings.showScrollToTopButton,
        LocalInterfaceScale provides settings.interfaceScale,
        LocalColorStyle provides settings.colorStyle,
        LocalCardColorStyle provides settings.cardColorStyle,
        LocalShowOutlines provides settings.showOutlines,
        LocalGlassStyle provides settings.glassStyle,
        LocalBlurIntensity provides settings.blurIntensity,
        LocalBackgroundAnimation provides settings.backgroundAnimation,
        LocalRandomAnimationCadence provides settings.randomAnimationCadence,
        LocalParallaxEnabled provides settings.parallaxEnabled
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            shapes = shapes,
            typography = AppTypography,
            content = content
        )
    }
}
