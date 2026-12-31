package com.bedrock.addonsmanager.ui.theme

import android.content.Context
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "theme_preferences")

@Immutable
data class ThemeSettings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val colorStyle: ColorStyle = ColorStyle.PRESET,
    val cardColorStyle: CardColorStyle = CardColorStyle.DEFAULT,
    val amoledBlack: Boolean = false,
    val blackBackgroundOnly: Boolean = false,
    val highContrast: Boolean = false,
    val dynamicColor: Boolean = false,
    val themePreset: ThemePreset = ThemePreset.EMERALD,
    val customAccentColor: Color? = null,
    val cornerStyle: CornerStyle = CornerStyle.ROUNDED,
    val listDensity: ListDensity = ListDensity.COMFORTABLE,
    val interfaceScale: Float = 1.0f,
    val showOutlines: Boolean = true,
    val glassStyle: GlassStyle = GlassStyle.FROSTED,
    val blurIntensity: Float = 0.45f,
    val glassNavBar: Boolean = true,
    val alwaysShowNavBar: Boolean = true,
    val showScrollToTopButton: Boolean = true,
    val backgroundAnimation: BackgroundAnimation = BackgroundAnimation.NONE,
    val randomAnimationCadence: RandomAnimationCadence = RandomAnimationCadence.ON_LAUNCH,
    val parallaxEnabled: Boolean = false
)

class ThemePreferences(private val context: Context) {

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val COLOR_STYLE = stringPreferencesKey("color_style")
        val CARD_COLOR_STYLE = stringPreferencesKey("card_color_style")
        val AMOLED_BLACK = booleanPreferencesKey("amoled_black")
        val BLACK_BACKGROUND_ONLY = booleanPreferencesKey("black_background_only")
        val HIGH_CONTRAST = booleanPreferencesKey("high_contrast")
        val DYNAMIC_COLOR = booleanPreferencesKey("dynamic_color")
        val THEME_PRESET = stringPreferencesKey("theme_preset")
        val CUSTOM_ACCENT_COLOR = intPreferencesKey("custom_accent_color")
        val HAS_CUSTOM_ACCENT = booleanPreferencesKey("has_custom_accent")
        val CORNER_STYLE = stringPreferencesKey("corner_style")
        val LIST_DENSITY = stringPreferencesKey("list_density")
        val INTERFACE_SCALE = floatPreferencesKey("interface_scale")
        val SHOW_OUTLINES = booleanPreferencesKey("show_outlines")
        val GLASS_STYLE = stringPreferencesKey("glass_style")
        val BLUR_INTENSITY = floatPreferencesKey("blur_intensity")
        val GLASS_NAV_BAR = booleanPreferencesKey("glass_nav_bar")
        val ALWAYS_SHOW_NAV_BAR = booleanPreferencesKey("always_show_nav_bar")
        val SHOW_SCROLL_TO_TOP_BUTTON = booleanPreferencesKey("show_scroll_to_top_button")
        val BACKGROUND_ANIMATION = stringPreferencesKey("background_animation")
        val RANDOM_ANIMATION_CADENCE = stringPreferencesKey("random_animation_cadence")
        val PARALLAX_ENABLED = booleanPreferencesKey("parallax_enabled")
    }

    val themeSettings: Flow<ThemeSettings> = context.dataStore.data
        .catch { emit(emptyPreferences()) }
        .map { prefs ->
            val savedDynamicColor = prefs[Keys.DYNAMIC_COLOR] ?: false
            val colorStyle = prefs[Keys.COLOR_STYLE]?.let {
                try { ColorStyle.valueOf(it) } catch (_: Exception) { null }
            } ?: if (savedDynamicColor) ColorStyle.MATERIAL_YOU else ColorStyle.PRESET

            val savedGlassNavBar = prefs[Keys.GLASS_NAV_BAR] ?: true
            val glassStyle = prefs[Keys.GLASS_STYLE]?.let {
                try { GlassStyle.valueOf(it) } catch (_: Exception) { null }
            } ?: if (savedGlassNavBar) GlassStyle.FROSTED else GlassStyle.SOLID

            ThemeSettings(
                themeMode = prefs[Keys.THEME_MODE]?.let {
                    try { ThemeMode.valueOf(it) } catch (_: Exception) { ThemeMode.SYSTEM }
                } ?: ThemeMode.SYSTEM,
                colorStyle = colorStyle,
                cardColorStyle = prefs[Keys.CARD_COLOR_STYLE]?.let {
                    try { CardColorStyle.valueOf(it) } catch (_: Exception) { CardColorStyle.DEFAULT }
                } ?: CardColorStyle.DEFAULT,
                amoledBlack = prefs[Keys.AMOLED_BLACK] ?: false,
                blackBackgroundOnly = prefs[Keys.BLACK_BACKGROUND_ONLY] ?: false,
                highContrast = prefs[Keys.HIGH_CONTRAST] ?: false,
                dynamicColor = colorStyle == ColorStyle.MATERIAL_YOU,
                themePreset = prefs[Keys.THEME_PRESET]?.let {
                    ThemePreset.fromName(it)
                } ?: ThemePreset.EMERALD,
                customAccentColor = if (prefs[Keys.HAS_CUSTOM_ACCENT] == true) {
                    prefs[Keys.CUSTOM_ACCENT_COLOR]?.let { Color(it) }
                } else null,
                cornerStyle = prefs[Keys.CORNER_STYLE]?.let {
                    try { CornerStyle.valueOf(it) } catch (_: Exception) { CornerStyle.ROUNDED }
                } ?: CornerStyle.ROUNDED,
                listDensity = prefs[Keys.LIST_DENSITY]?.let {
                    try { ListDensity.valueOf(it) } catch (_: Exception) { ListDensity.COMFORTABLE }
                } ?: ListDensity.COMFORTABLE,
                interfaceScale = (prefs[Keys.INTERFACE_SCALE] ?: 1.0f).coerceIn(0.85f, 1.25f),
                showOutlines = prefs[Keys.SHOW_OUTLINES] ?: true,
                glassStyle = glassStyle,
                blurIntensity = (prefs[Keys.BLUR_INTENSITY] ?: 0.45f).coerceIn(0f, 1f),
                glassNavBar = glassStyle != GlassStyle.SOLID,
                alwaysShowNavBar = prefs[Keys.ALWAYS_SHOW_NAV_BAR] ?: true,
                showScrollToTopButton = prefs[Keys.SHOW_SCROLL_TO_TOP_BUTTON] ?: true,
                backgroundAnimation = prefs[Keys.BACKGROUND_ANIMATION]?.let {
                    try { BackgroundAnimation.valueOf(it) } catch (_: Exception) { BackgroundAnimation.NONE }
                } ?: BackgroundAnimation.NONE,
                randomAnimationCadence = prefs[Keys.RANDOM_ANIMATION_CADENCE]?.let {
                    try { RandomAnimationCadence.valueOf(it) } catch (_: Exception) { RandomAnimationCadence.ON_LAUNCH }
                } ?: RandomAnimationCadence.ON_LAUNCH,
                parallaxEnabled = prefs[Keys.PARALLAX_ENABLED] ?: false
            )
        }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.dataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setColorStyle(style: ColorStyle) {
        context.dataStore.edit {
            it[Keys.COLOR_STYLE] = style.name
            it[Keys.DYNAMIC_COLOR] = style == ColorStyle.MATERIAL_YOU
        }
    }

    suspend fun setCardColorStyle(style: CardColorStyle) {
        context.dataStore.edit { it[Keys.CARD_COLOR_STYLE] = style.name }
    }

    suspend fun setAmoledBlack(enabled: Boolean) {
        context.dataStore.edit { it[Keys.AMOLED_BLACK] = enabled }
    }

    suspend fun setBlackBackgroundOnly(enabled: Boolean) {
        context.dataStore.edit { it[Keys.BLACK_BACKGROUND_ONLY] = enabled }
    }

    suspend fun setHighContrast(enabled: Boolean) {
        context.dataStore.edit { it[Keys.HIGH_CONTRAST] = enabled }
    }

    suspend fun setDynamicColor(enabled: Boolean) {
        context.dataStore.edit {
            it[Keys.DYNAMIC_COLOR] = enabled
            it[Keys.COLOR_STYLE] = if (enabled) ColorStyle.MATERIAL_YOU.name else ColorStyle.PRESET.name
        }
    }

    suspend fun setThemePreset(preset: ThemePreset) {
        context.dataStore.edit {
            it[Keys.THEME_PRESET] = preset.name
            it[Keys.HAS_CUSTOM_ACCENT] = false
        }
    }

    suspend fun setCustomAccentColor(color: Color) {
        context.dataStore.edit {
            it[Keys.CUSTOM_ACCENT_COLOR] = color.toArgb()
            it[Keys.HAS_CUSTOM_ACCENT] = true
        }
    }

    suspend fun clearCustomAccent() {
        context.dataStore.edit { it[Keys.HAS_CUSTOM_ACCENT] = false }
    }

    suspend fun setCornerStyle(style: CornerStyle) {
        context.dataStore.edit { it[Keys.CORNER_STYLE] = style.name }
    }

    suspend fun setListDensity(density: ListDensity) {
        context.dataStore.edit { it[Keys.LIST_DENSITY] = density.name }
    }

    suspend fun setInterfaceScale(scale: Float) {
        context.dataStore.edit { it[Keys.INTERFACE_SCALE] = scale.coerceIn(0.85f, 1.25f) }
    }

    suspend fun setShowOutlines(enabled: Boolean) {
        context.dataStore.edit { it[Keys.SHOW_OUTLINES] = enabled }
    }

    suspend fun setGlassStyle(style: GlassStyle) {
        context.dataStore.edit {
            it[Keys.GLASS_STYLE] = style.name
            it[Keys.GLASS_NAV_BAR] = style != GlassStyle.SOLID
        }
    }

    suspend fun setBlurIntensity(intensity: Float) {
        context.dataStore.edit { it[Keys.BLUR_INTENSITY] = intensity.coerceIn(0f, 1f) }
    }

    suspend fun setGlassNavBar(enabled: Boolean) {
        context.dataStore.edit {
            it[Keys.GLASS_NAV_BAR] = enabled
            it[Keys.GLASS_STYLE] = if (enabled) GlassStyle.FROSTED.name else GlassStyle.SOLID.name
        }
    }

    suspend fun setAlwaysShowNavBar(enabled: Boolean) {
        context.dataStore.edit { it[Keys.ALWAYS_SHOW_NAV_BAR] = enabled }
    }

    suspend fun setShowScrollToTopButton(enabled: Boolean) {
        context.dataStore.edit { it[Keys.SHOW_SCROLL_TO_TOP_BUTTON] = enabled }
    }

    suspend fun setBackgroundAnimation(animation: BackgroundAnimation) {
        context.dataStore.edit { it[Keys.BACKGROUND_ANIMATION] = animation.name }
    }

    suspend fun setRandomAnimationCadence(cadence: RandomAnimationCadence) {
        context.dataStore.edit { it[Keys.RANDOM_ANIMATION_CADENCE] = cadence.name }
    }

    suspend fun setParallaxEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.PARALLAX_ENABLED] = enabled }
    }
}
