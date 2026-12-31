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
    val amoledBlack: Boolean = false,
    val blackBackgroundOnly: Boolean = false,
    val highContrast: Boolean = false,
    val dynamicColor: Boolean = false,
    val themePreset: ThemePreset = ThemePreset.EMERALD,
    val customAccentColor: Color? = null,
    val cornerStyle: CornerStyle = CornerStyle.ROUNDED,
    val listDensity: ListDensity = ListDensity.COMFORTABLE,
    val glassNavBar: Boolean = true,
    val alwaysShowNavBar: Boolean = true,
    val showScrollToTopButton: Boolean = true
)

class ThemePreferences(private val context: Context) {

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val AMOLED_BLACK = booleanPreferencesKey("amoled_black")
        val BLACK_BACKGROUND_ONLY = booleanPreferencesKey("black_background_only")
        val HIGH_CONTRAST = booleanPreferencesKey("high_contrast")
        val DYNAMIC_COLOR = booleanPreferencesKey("dynamic_color")
        val THEME_PRESET = stringPreferencesKey("theme_preset")
        val CUSTOM_ACCENT_COLOR = intPreferencesKey("custom_accent_color")
        val HAS_CUSTOM_ACCENT = booleanPreferencesKey("has_custom_accent")
        val CORNER_STYLE = stringPreferencesKey("corner_style")
        val LIST_DENSITY = stringPreferencesKey("list_density")
        val GLASS_NAV_BAR = booleanPreferencesKey("glass_nav_bar")
        val ALWAYS_SHOW_NAV_BAR = booleanPreferencesKey("always_show_nav_bar")
        val SHOW_SCROLL_TO_TOP_BUTTON = booleanPreferencesKey("show_scroll_to_top_button")
    }

    val themeSettings: Flow<ThemeSettings> = context.dataStore.data
        .catch { emit(emptyPreferences()) }
        .map { prefs ->
            ThemeSettings(
                themeMode = prefs[Keys.THEME_MODE]?.let {
                    try { ThemeMode.valueOf(it) } catch (_: Exception) { ThemeMode.SYSTEM }
                } ?: ThemeMode.SYSTEM,
                amoledBlack = prefs[Keys.AMOLED_BLACK] ?: false,
                blackBackgroundOnly = prefs[Keys.BLACK_BACKGROUND_ONLY] ?: false,
                highContrast = prefs[Keys.HIGH_CONTRAST] ?: false,
                dynamicColor = prefs[Keys.DYNAMIC_COLOR] ?: false,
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
                glassNavBar = prefs[Keys.GLASS_NAV_BAR] ?: true,
                alwaysShowNavBar = prefs[Keys.ALWAYS_SHOW_NAV_BAR] ?: true,
                showScrollToTopButton = prefs[Keys.SHOW_SCROLL_TO_TOP_BUTTON] ?: true
            )
        }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.dataStore.edit { it[Keys.THEME_MODE] = mode.name }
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
        context.dataStore.edit { it[Keys.DYNAMIC_COLOR] = enabled }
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

    suspend fun setGlassNavBar(enabled: Boolean) {
        context.dataStore.edit { it[Keys.GLASS_NAV_BAR] = enabled }
    }

    suspend fun setAlwaysShowNavBar(enabled: Boolean) {
        context.dataStore.edit { it[Keys.ALWAYS_SHOW_NAV_BAR] = enabled }
    }

    suspend fun setShowScrollToTopButton(enabled: Boolean) {
        context.dataStore.edit { it[Keys.SHOW_SCROLL_TO_TOP_BUTTON] = enabled }
    }
}
