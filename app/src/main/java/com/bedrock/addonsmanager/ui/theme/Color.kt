package com.bedrock.addonsmanager.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color

/**
 * Curated M3 tonal palette presets. Each preset provides a seed color
 * and a carefully derived dark + light ColorScheme using proper HCT
 * tonal relationships so containers and accents feel harmonious.
 */
enum class ThemePreset(
    val displayName: String,
    val seedColor: Color,
    val darkScheme: ColorScheme,
    val lightScheme: ColorScheme
) {
    EMERALD(
        displayName = "Emerald",
        seedColor = Color(0xFF10B981),
        darkScheme = darkColorScheme(
            primary = Color(0xFF6CD8A0),
            onPrimary = Color(0xFF003822),
            primaryContainer = Color(0xFF005234),
            onPrimaryContainer = Color(0xFF89F5BB),
            secondary = Color(0xFFB3CCBB),
            onSecondary = Color(0xFF1F352A),
            secondaryContainer = Color(0xFF354B3F),
            onSecondaryContainer = Color(0xFFCFE9D6),
            tertiary = Color(0xFFA3CDDB),
            onTertiary = Color(0xFF043542),
            tertiaryContainer = Color(0xFF214C5A),
            onTertiaryContainer = Color(0xFFBFE9F7),
            background = Color(0xFF191C1A),
            onBackground = Color(0xFFE1E3DF),
            surface = Color(0xFF191C1A),
            onSurface = Color(0xFFE1E3DF),
            surfaceVariant = Color(0xFF404943),
            onSurfaceVariant = Color(0xFFC0C9C1),
            surfaceContainerLowest = Color(0xFF0F1210),
            surfaceContainerLow = Color(0xFF191C1A),
            surfaceContainer = Color(0xFF1D201E),
            surfaceContainerHigh = Color(0xFF272B28),
            surfaceContainerHighest = Color(0xFF323633),
            outline = Color(0xFF8A938C),
            outlineVariant = Color(0xFF404943),
            error = Color(0xFFFFB4AB),
            onError = Color(0xFF690005),
            errorContainer = Color(0xFF93000A),
            onErrorContainer = Color(0xFFFFDAD6)
        ),
        lightScheme = lightColorScheme(
            primary = Color(0xFF006D3F),
            onPrimary = Color(0xFFFFFFFF),
            primaryContainer = Color(0xFF89F5BB),
            onPrimaryContainer = Color(0xFF002110),
            secondary = Color(0xFF4C6356),
            onSecondary = Color(0xFFFFFFFF),
            secondaryContainer = Color(0xFFCFE9D6),
            onSecondaryContainer = Color(0xFF092016),
            tertiary = Color(0xFF3C6472),
            onTertiary = Color(0xFFFFFFFF),
            tertiaryContainer = Color(0xFFBFE9F7),
            onTertiaryContainer = Color(0xFF001F28),
            background = Color(0xFFFBFDF8),
            onBackground = Color(0xFF191C1A),
            surface = Color(0xFFFBFDF8),
            onSurface = Color(0xFF191C1A),
            surfaceVariant = Color(0xFFDCE5DD),
            onSurfaceVariant = Color(0xFF404943),
            surfaceContainerLowest = Color(0xFFFFFFFF),
            surfaceContainerLow = Color(0xFFF5F7F3),
            surfaceContainer = Color(0xFFEFF2ED),
            surfaceContainerHigh = Color(0xFFE9ECE7),
            surfaceContainerHighest = Color(0xFFE4E6E2),
            outline = Color(0xFF707972),
            outlineVariant = Color(0xFFC0C9C1),
            error = Color(0xFFBA1A1A),
            onError = Color(0xFFFFFFFF),
            errorContainer = Color(0xFFFFDAD6),
            onErrorContainer = Color(0xFF410002)
        )
    ),
    OCEAN(
        displayName = "Ocean Cyan",
        seedColor = Color(0xFF0097A7),
        darkScheme = darkColorScheme(
            primary = Color(0xFF4DD0E1),
            onPrimary = Color(0xFF003640),
            primaryContainer = Color(0xFF004F5C),
            onPrimaryContainer = Color(0xFF97F0FF),
            secondary = Color(0xFFB1CBD1),
            onSecondary = Color(0xFF1C3439),
            secondaryContainer = Color(0xFF324B50),
            onSecondaryContainer = Color(0xFFCDE7ED),
            tertiary = Color(0xFFBBC5EA),
            onTertiary = Color(0xFF242F4D),
            tertiaryContainer = Color(0xFF3B4565),
            onTertiaryContainer = Color(0xFFDAE2FF),
            background = Color(0xFF191C1D),
            onBackground = Color(0xFFE1E3E3),
            surface = Color(0xFF191C1D),
            onSurface = Color(0xFFE1E3E3),
            surfaceVariant = Color(0xFF3F484A),
            onSurfaceVariant = Color(0xFFBFC8CA),
            surfaceContainerLowest = Color(0xFF0E1112),
            surfaceContainerLow = Color(0xFF191C1D),
            surfaceContainer = Color(0xFF1D2021),
            surfaceContainerHigh = Color(0xFF272A2B),
            surfaceContainerHighest = Color(0xFF323536),
            outline = Color(0xFF899294),
            outlineVariant = Color(0xFF3F484A),
            error = Color(0xFFFFB4AB),
            onError = Color(0xFF690005),
            errorContainer = Color(0xFF93000A),
            onErrorContainer = Color(0xFFFFDAD6)
        ),
        lightScheme = lightColorScheme(
            primary = Color(0xFF006879),
            onPrimary = Color(0xFFFFFFFF),
            primaryContainer = Color(0xFF97F0FF),
            onPrimaryContainer = Color(0xFF001F26),
            secondary = Color(0xFF4A6267),
            onSecondary = Color(0xFFFFFFFF),
            secondaryContainer = Color(0xFFCDE7ED),
            onSecondaryContainer = Color(0xFF051F24),
            tertiary = Color(0xFF525D7E),
            onTertiary = Color(0xFFFFFFFF),
            tertiaryContainer = Color(0xFFDAE2FF),
            onTertiaryContainer = Color(0xFF0E1A37),
            background = Color(0xFFFBFCFD),
            onBackground = Color(0xFF191C1D),
            surface = Color(0xFFFBFCFD),
            onSurface = Color(0xFF191C1D),
            surfaceVariant = Color(0xFFDBE4E6),
            onSurfaceVariant = Color(0xFF3F484A),
            surfaceContainerLowest = Color(0xFFFFFFFF),
            surfaceContainerLow = Color(0xFFF5F7F7),
            surfaceContainer = Color(0xFFF0F1F2),
            surfaceContainerHigh = Color(0xFFEAECEC),
            surfaceContainerHighest = Color(0xFFE4E6E7),
            outline = Color(0xFF6F797A),
            outlineVariant = Color(0xFFBFC8CA),
            error = Color(0xFFBA1A1A),
            onError = Color(0xFFFFFFFF),
            errorContainer = Color(0xFFFFDAD6),
            onErrorContainer = Color(0xFF410002)
        )
    ),
    AMETHYST(
        displayName = "Amethyst",
        seedColor = Color(0xFF9C27B0),
        darkScheme = darkColorScheme(
            primary = Color(0xFFE8B0F0),
            onPrimary = Color(0xFF4A1660),
            primaryContainer = Color(0xFF632E78),
            onPrimaryContainer = Color(0xFFF6D4FF),
            secondary = Color(0xFFD4BFD6),
            onSecondary = Color(0xFF392B3D),
            secondaryContainer = Color(0xFF514154),
            onSecondaryContainer = Color(0xFFF1DBF3),
            tertiary = Color(0xFFF4B9B4),
            onTertiary = Color(0xFF4C2525),
            tertiaryContainer = Color(0xFF673B3B),
            onTertiaryContainer = Color(0xFFFFDAD6),
            background = Color(0xFF1D1A1E),
            onBackground = Color(0xFFE8E0E5),
            surface = Color(0xFF1D1A1E),
            onSurface = Color(0xFFE8E0E5),
            surfaceVariant = Color(0xFF4C444D),
            onSurfaceVariant = Color(0xFFCFC4CD),
            surfaceContainerLowest = Color(0xFF120F13),
            surfaceContainerLow = Color(0xFF1D1A1E),
            surfaceContainer = Color(0xFF211E22),
            surfaceContainerHigh = Color(0xFF2C282D),
            surfaceContainerHighest = Color(0xFF373337),
            outline = Color(0xFF988E97),
            outlineVariant = Color(0xFF4C444D),
            error = Color(0xFFFFB4AB),
            onError = Color(0xFF690005),
            errorContainer = Color(0xFF93000A),
            onErrorContainer = Color(0xFFFFDAD6)
        ),
        lightScheme = lightColorScheme(
            primary = Color(0xFF7D4692),
            onPrimary = Color(0xFFFFFFFF),
            primaryContainer = Color(0xFFF6D4FF),
            onPrimaryContainer = Color(0xFF310049),
            secondary = Color(0xFF69586C),
            onSecondary = Color(0xFFFFFFFF),
            secondaryContainer = Color(0xFFF1DBF3),
            onSecondaryContainer = Color(0xFF231727),
            tertiary = Color(0xFF815252),
            onTertiary = Color(0xFFFFFFFF),
            tertiaryContainer = Color(0xFFFFDAD6),
            onTertiaryContainer = Color(0xFF331113),
            background = Color(0xFFFFFBFF),
            onBackground = Color(0xFF1D1A1E),
            surface = Color(0xFFFFFBFF),
            onSurface = Color(0xFF1D1A1E),
            surfaceVariant = Color(0xFFEBDFEA),
            onSurfaceVariant = Color(0xFF4C444D),
            surfaceContainerLowest = Color(0xFFFFFFFF),
            surfaceContainerLow = Color(0xFFF8F0F5),
            surfaceContainer = Color(0xFFF2EAF0),
            surfaceContainerHigh = Color(0xFFECE5EA),
            surfaceContainerHighest = Color(0xFFE7DFE5),
            outline = Color(0xFF7E747D),
            outlineVariant = Color(0xFFCFC4CD),
            error = Color(0xFFBA1A1A),
            onError = Color(0xFFFFFFFF),
            errorContainer = Color(0xFFFFDAD6),
            onErrorContainer = Color(0xFF410002)
        )
    ),
    CRIMSON(
        displayName = "Crimson",
        seedColor = Color(0xFFD32F2F),
        darkScheme = darkColorScheme(
            primary = Color(0xFFFFB3B0),
            onPrimary = Color(0xFF680012),
            primaryContainer = Color(0xFF900C20),
            onPrimaryContainer = Color(0xFFFFDAD7),
            secondary = Color(0xFFE6BDBA),
            onSecondary = Color(0xFF44292A),
            secondaryContainer = Color(0xFF5D3F3F),
            onSecondaryContainer = Color(0xFFFFDAD7),
            tertiary = Color(0xFFE6C18D),
            onTertiary = Color(0xFF422C06),
            tertiaryContainer = Color(0xFF5C431B),
            onTertiaryContainer = Color(0xFFFFDDB0),
            background = Color(0xFF201A1A),
            onBackground = Color(0xFFECE0DF),
            surface = Color(0xFF201A1A),
            onSurface = Color(0xFFECE0DF),
            surfaceVariant = Color(0xFF534342),
            onSurfaceVariant = Color(0xFFD8C2C0),
            surfaceContainerLowest = Color(0xFF150F0F),
            surfaceContainerLow = Color(0xFF201A1A),
            surfaceContainer = Color(0xFF241E1E),
            surfaceContainerHigh = Color(0xFF2F2828),
            surfaceContainerHighest = Color(0xFF3A3333),
            outline = Color(0xFFA08C8B),
            outlineVariant = Color(0xFF534342),
            error = Color(0xFFFFB4AB),
            onError = Color(0xFF690005),
            errorContainer = Color(0xFF93000A),
            onErrorContainer = Color(0xFFFFDAD6)
        ),
        lightScheme = lightColorScheme(
            primary = Color(0xFFB02030),
            onPrimary = Color(0xFFFFFFFF),
            primaryContainer = Color(0xFFFFDAD7),
            onPrimaryContainer = Color(0xFF410006),
            secondary = Color(0xFF775655),
            onSecondary = Color(0xFFFFFFFF),
            secondaryContainer = Color(0xFFFFDAD7),
            onSecondaryContainer = Color(0xFF2C1515),
            tertiary = Color(0xFF755A2F),
            onTertiary = Color(0xFFFFFFFF),
            tertiaryContainer = Color(0xFFFFDDB0),
            onTertiaryContainer = Color(0xFF291800),
            background = Color(0xFFFFFBFF),
            onBackground = Color(0xFF201A1A),
            surface = Color(0xFFFFFBFF),
            onSurface = Color(0xFF201A1A),
            surfaceVariant = Color(0xFFF4DDDB),
            onSurfaceVariant = Color(0xFF534342),
            surfaceContainerLowest = Color(0xFFFFFFFF),
            surfaceContainerLow = Color(0xFFFCF0EF),
            surfaceContainer = Color(0xFFF6EAEA),
            surfaceContainerHigh = Color(0xFFF1E5E4),
            surfaceContainerHighest = Color(0xFFEBDFDE),
            outline = Color(0xFF857372),
            outlineVariant = Color(0xFFD8C2C0),
            error = Color(0xFFBA1A1A),
            onError = Color(0xFFFFFFFF),
            errorContainer = Color(0xFFFFDAD6),
            onErrorContainer = Color(0xFF410002)
        )
    ),
    AMBER(
        displayName = "Amber Gold",
        seedColor = Color(0xFFFFA000),
        darkScheme = darkColorScheme(
            primary = Color(0xFFFFBE48),
            onPrimary = Color(0xFF422D00),
            primaryContainer = Color(0xFF5F4200),
            onPrimaryContainer = Color(0xFFFFDEA1),
            secondary = Color(0xFFD6C5A0),
            onSecondary = Color(0xFF3A3015),
            secondaryContainer = Color(0xFF514629),
            onSecondaryContainer = Color(0xFFF3E1BA),
            tertiary = Color(0xFFACCFB0),
            onTertiary = Color(0xFF183721),
            tertiaryContainer = Color(0xFF2F4E36),
            onTertiaryContainer = Color(0xFFC8ECCC),
            background = Color(0xFF1E1B16),
            onBackground = Color(0xFFE9E1D8),
            surface = Color(0xFF1E1B16),
            onSurface = Color(0xFFE9E1D8),
            surfaceVariant = Color(0xFF4D4639),
            onSurfaceVariant = Color(0xFFD0C6B5),
            surfaceContainerLowest = Color(0xFF131008),
            surfaceContainerLow = Color(0xFF1E1B16),
            surfaceContainer = Color(0xFF231F1A),
            surfaceContainerHigh = Color(0xFF2D2A24),
            surfaceContainerHighest = Color(0xFF38342F),
            outline = Color(0xFF999080),
            outlineVariant = Color(0xFF4D4639),
            error = Color(0xFFFFB4AB),
            onError = Color(0xFF690005),
            errorContainer = Color(0xFF93000A),
            onErrorContainer = Color(0xFFFFDAD6)
        ),
        lightScheme = lightColorScheme(
            primary = Color(0xFF7C5900),
            onPrimary = Color(0xFFFFFFFF),
            primaryContainer = Color(0xFFFFDEA1),
            onPrimaryContainer = Color(0xFF271A00),
            secondary = Color(0xFF695D3F),
            onSecondary = Color(0xFFFFFFFF),
            secondaryContainer = Color(0xFFF3E1BA),
            onSecondaryContainer = Color(0xFF231B04),
            tertiary = Color(0xFF47664C),
            onTertiary = Color(0xFFFFFFFF),
            tertiaryContainer = Color(0xFFC8ECCC),
            onTertiaryContainer = Color(0xFF03210D),
            background = Color(0xFFFFFBFF),
            onBackground = Color(0xFF1E1B16),
            surface = Color(0xFFFFFBFF),
            onSurface = Color(0xFF1E1B16),
            surfaceVariant = Color(0xFFEBE1CF),
            onSurfaceVariant = Color(0xFF4D4639),
            surfaceContainerLowest = Color(0xFFFFFFFF),
            surfaceContainerLow = Color(0xFFF9F2E9),
            surfaceContainer = Color(0xFFF4ECE3),
            surfaceContainerHigh = Color(0xFFEEE7DE),
            surfaceContainerHighest = Color(0xFFE8E1D8),
            outline = Color(0xFF817667),
            outlineVariant = Color(0xFFD0C6B5),
            error = Color(0xFFBA1A1A),
            onError = Color(0xFFFFFFFF),
            errorContainer = Color(0xFFFFDAD6),
            onErrorContainer = Color(0xFF410002)
        )
    ),
    SLATE(
        displayName = "Monochrome Slate",
        seedColor = Color(0xFF607D8B),
        darkScheme = darkColorScheme(
            primary = Color(0xFFA3CCD9),
            onPrimary = Color(0xFF03363F),
            primaryContainer = Color(0xFF214C57),
            onPrimaryContainer = Color(0xFFBFE8F5),
            secondary = Color(0xFFB3CAD1),
            onSecondary = Color(0xFF1E3339),
            secondaryContainer = Color(0xFF354A50),
            onSecondaryContainer = Color(0xFFCFE6ED),
            tertiary = Color(0xFFBFC4EA),
            onTertiary = Color(0xFF282E4D),
            tertiaryContainer = Color(0xFF3F4565),
            onTertiaryContainer = Color(0xFFDDE1FF),
            background = Color(0xFF191C1E),
            onBackground = Color(0xFFE1E3E5),
            surface = Color(0xFF191C1E),
            onSurface = Color(0xFFE1E3E5),
            surfaceVariant = Color(0xFF40484C),
            onSurfaceVariant = Color(0xFFC0C8CC),
            surfaceContainerLowest = Color(0xFF0E1112),
            surfaceContainerLow = Color(0xFF191C1E),
            surfaceContainer = Color(0xFF1D2022),
            surfaceContainerHigh = Color(0xFF272A2D),
            surfaceContainerHighest = Color(0xFF323538),
            outline = Color(0xFF8A9296),
            outlineVariant = Color(0xFF40484C),
            error = Color(0xFFFFB4AB),
            onError = Color(0xFF690005),
            errorContainer = Color(0xFF93000A),
            onErrorContainer = Color(0xFFFFDAD6)
        ),
        lightScheme = lightColorScheme(
            primary = Color(0xFF3B6470),
            onPrimary = Color(0xFFFFFFFF),
            primaryContainer = Color(0xFFBFE8F5),
            onPrimaryContainer = Color(0xFF001F27),
            secondary = Color(0xFF4D6168),
            onSecondary = Color(0xFFFFFFFF),
            secondaryContainer = Color(0xFFCFE6ED),
            onSecondaryContainer = Color(0xFF081E24),
            tertiary = Color(0xFF575C7E),
            onTertiary = Color(0xFFFFFFFF),
            tertiaryContainer = Color(0xFFDDE1FF),
            onTertiaryContainer = Color(0xFF131937),
            background = Color(0xFFFBFCFE),
            onBackground = Color(0xFF191C1E),
            surface = Color(0xFFFBFCFE),
            onSurface = Color(0xFF191C1E),
            surfaceVariant = Color(0xFFDCE4E8),
            onSurfaceVariant = Color(0xFF40484C),
            surfaceContainerLowest = Color(0xFFFFFFFF),
            surfaceContainerLow = Color(0xFFF5F7F9),
            surfaceContainer = Color(0xFFF0F1F3),
            surfaceContainerHigh = Color(0xFFEAECEE),
            surfaceContainerHighest = Color(0xFFE4E6E8),
            outline = Color(0xFF70787C),
            outlineVariant = Color(0xFFC0C8CC),
            error = Color(0xFFBA1A1A),
            onError = Color(0xFFFFFFFF),
            errorContainer = Color(0xFFFFDAD6),
            onErrorContainer = Color(0xFF410002)
        )
    );

    companion object {
        fun fromName(name: String): ThemePreset =
            entries.find { it.name.equals(name, ignoreCase = true) } ?: EMERALD
    }
}

/** Corner style options for MaterialTheme.shapes */
enum class CornerStyle(val displayName: String) {
    ROUNDED("Rounded (M3 Standard)"),
    SOFT("Soft"),
    SHARP("Sharp")
}

/** List density options */
enum class ListDensity(val displayName: String) {
    COMFORTABLE("Comfortable"),
    COMPACT("Compact")
}

/** Theme mode options */
enum class ThemeMode(val displayName: String) {
    SYSTEM("System Default"),
    LIGHT("Light"),
    DARK("Dark")
}

/** Color style palette mode (inspired by Morphe) */
enum class ColorStyle(val displayName: String) {
    PRESET("Preset"),
    MATERIAL_YOU("Material You"),
    MONOCHROME("Monochrome")
}

/** Card surface coloring mode */
enum class CardColorStyle(val displayName: String) {
    DEFAULT("Default"),
    ACCENT("Accent"),
    GRADIENT("Gradient"),
    SOLID("Solid")
}

/** Navigation bar & panel glass effect style */
enum class GlassStyle(val displayName: String) {
    SOLID("Solid"),
    FROSTED("Frosted"),
    LIQUID("Liquid")
}

/** Animated background patterns rendered behind app screens */
enum class BackgroundAnimation(val displayName: String) {
    NONE("None"),
    CIRCLES("Circles"),
    RINGS("Rings"),
    MESH("Mesh"),
    SPACE("Space"),
    SHAPES("Shapes"),
    SNOW("Snow"),
    GRID("Grid"),
    PARTICLES("Particles"),
    LAVA_LAMP("Lava lamp"),
    RANDOM("Random")
}

/** Rotation cadence when [BackgroundAnimation.RANDOM] is selected */
enum class RandomAnimationCadence(val displayName: String) {
    ON_LAUNCH("On launch"),
    DAILY("Daily"),
    EVERY_3_DAYS("Every 3 days")
}
