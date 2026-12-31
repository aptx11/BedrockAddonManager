package com.bedrock.addonsmanager.ui.theme

import android.app.Application
import android.util.Log
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class ThemeViewModel(application: Application) : AndroidViewModel(application) {

    private val preferences = ThemePreferences(application)

    private val exceptionHandler = CoroutineExceptionHandler { _, throwable ->
        if (throwable !is CancellationException) {
            Log.e("ThemeViewModel", "Theme preference error", throwable)
        }
    }

    val themeSettings: StateFlow<ThemeSettings> = preferences.themeSettings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ThemeSettings())

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch(exceptionHandler) { preferences.setThemeMode(mode) }
    }

    fun setAmoledBlack(enabled: Boolean) {
        viewModelScope.launch(exceptionHandler) { preferences.setAmoledBlack(enabled) }
    }

    fun setBlackBackgroundOnly(enabled: Boolean) {
        viewModelScope.launch(exceptionHandler) { preferences.setBlackBackgroundOnly(enabled) }
    }

    fun setHighContrast(enabled: Boolean) {
        viewModelScope.launch(exceptionHandler) { preferences.setHighContrast(enabled) }
    }

    fun setDynamicColor(enabled: Boolean) {
        viewModelScope.launch(exceptionHandler) { preferences.setDynamicColor(enabled) }
    }

    fun setThemePreset(preset: ThemePreset) {
        viewModelScope.launch(exceptionHandler) { preferences.setThemePreset(preset) }
    }

    fun setCustomAccentColor(color: Color) {
        viewModelScope.launch(exceptionHandler) { preferences.setCustomAccentColor(color) }
    }

    fun clearCustomAccent() {
        viewModelScope.launch(exceptionHandler) { preferences.clearCustomAccent() }
    }

    fun setCornerStyle(style: CornerStyle) {
        viewModelScope.launch(exceptionHandler) { preferences.setCornerStyle(style) }
    }

    fun setListDensity(density: ListDensity) {
        viewModelScope.launch(exceptionHandler) { preferences.setListDensity(density) }
    }

    fun setGlassNavBar(enabled: Boolean) {
        viewModelScope.launch(exceptionHandler) { preferences.setGlassNavBar(enabled) }
    }

    fun setAlwaysShowNavBar(enabled: Boolean) {
        viewModelScope.launch(exceptionHandler) { preferences.setAlwaysShowNavBar(enabled) }
    }

    fun setShowScrollToTopButton(enabled: Boolean) {
        viewModelScope.launch(exceptionHandler) { preferences.setShowScrollToTopButton(enabled) }
    }
}
