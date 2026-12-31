package com.bedrock.addonsmanager.ui.theme

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import androidx.compose.ui.graphics.Color

/**
 * Available alternate launcher icons switched dynamically via Android <activity-alias>.
 */
enum class AppIconOption(
    val displayName: String,
    val aliasClassName: String,
    val bgColor: Color,
    val topColor: Color,
    val leftColor: Color,
    val rightColor: Color
) {
    DEFAULT(
        displayName = "Default",
        aliasClassName = "com.bedrock.addonsmanager.MainActivityDefault",
        bgColor = Color(0xFF111827),
        topColor = Color(0xFF10B981),
        leftColor = Color(0xFF047857),
        rightColor = Color(0xFF065F46)
    ),
    AMOLED(
        displayName = "AMOLED",
        aliasClassName = "com.bedrock.addonsmanager.MainActivityAmoled",
        bgColor = Color(0xFF000000),
        topColor = Color(0xFF10B981),
        leftColor = Color(0xFF047857),
        rightColor = Color(0xFF065F46)
    ),
    OCEAN(
        displayName = "Ocean",
        aliasClassName = "com.bedrock.addonsmanager.MainActivityOcean",
        bgColor = Color(0xFF0A192F),
        topColor = Color(0xFF22D3EE),
        leftColor = Color(0xFF0284C7),
        rightColor = Color(0xFF0369A1)
    ),
    AMETHYST(
        displayName = "Amethyst",
        aliasClassName = "com.bedrock.addonsmanager.MainActivityAmethyst",
        bgColor = Color(0xFF160C24),
        topColor = Color(0xFFC084FC),
        leftColor = Color(0xFF9333EA),
        rightColor = Color(0xFF6B21A8)
    ),
    MONOCHROME(
        displayName = "Monochrome",
        aliasClassName = "com.bedrock.addonsmanager.MainActivityMono",
        bgColor = Color(0xFF18181B),
        topColor = Color(0xFFF4F4F5),
        leftColor = Color(0xFFA1A1AA),
        rightColor = Color(0xFF52525B)
    )
}

object AppIconManager {

    /** Returns the currently enabled launcher icon option. */
    fun getCurrentIcon(context: Context): AppIconOption {
        val pm = context.packageManager
        return AppIconOption.entries.firstOrNull { option ->
            val component = ComponentName(context.packageName, option.aliasClassName)
            val state = pm.getComponentEnabledSetting(component)
            state == PackageManager.COMPONENT_ENABLED_STATE_ENABLED ||
                (state == PackageManager.COMPONENT_ENABLED_STATE_DEFAULT && option == AppIconOption.DEFAULT)
        } ?: AppIconOption.DEFAULT
    }

    /** Switches the launcher icon to [selected] using <activity-alias> toggling. */
    fun applyIcon(context: Context, selected: AppIconOption) {
        val pm = context.packageManager
        AppIconOption.entries.forEach { option ->
            val component = ComponentName(context.packageName, option.aliasClassName)
            val newState = if (option == selected) {
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED
            } else {
                PackageManager.COMPONENT_ENABLED_STATE_DISABLED
            }
            pm.setComponentEnabledSetting(
                component,
                newState,
                PackageManager.DONT_KILL_APP
            )
        }
    }
}
