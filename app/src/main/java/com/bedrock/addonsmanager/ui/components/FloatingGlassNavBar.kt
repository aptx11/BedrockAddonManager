package com.bedrock.addonsmanager.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.selection.selectable
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.bedrock.addonsmanager.ui.theme.GlassStyle
import com.bedrock.addonsmanager.ui.theme.LocalBlurIntensity
import com.bedrock.addonsmanager.ui.theme.LocalGlassStyle
import com.bedrock.addonsmanager.ui.theme.LocalHighContrast
import com.bedrock.addonsmanager.ui.theme.LocalIsAmoledBlack

/** Representation of a destination shown inside [FloatingGlassNavBar]. */
data class GlassNavItem(
    val id: String,
    val label: String,
    val icon: ImageVector,
    val selected: Boolean,
    val onClick: () -> Unit
)

/**
 * Floating pill-shaped navigation bar supporting both [GlassStyle.FROSTED] and
 * [GlassStyle.LIQUID] modes with configurable [LocalBlurIntensity].
 *
 * When [isCompact] is true (e.g., while scrolling down with "Always show navigation bar" off),
 * the bar smoothly shrinks into a compact icon-only pill.
 */
@Composable
fun FloatingGlassNavBar(
    items: List<GlassNavItem>,
    isCompact: Boolean,
    modifier: Modifier = Modifier
) {
    val scheme = MaterialTheme.colorScheme
    val isDark = scheme.surface.luminance() < 0.5f
    val isAmoled = LocalIsAmoledBlack.current
    val isHighContrast = LocalHighContrast.current
    val glassStyle = LocalGlassStyle.current
    val blurIntensity = LocalBlurIntensity.current

    val isLiquid = glassStyle == GlassStyle.LIQUID
    val pillShape = RoundedCornerShape(percent = 50)

    // Higher blur intensity increases translucency feel slightly while keeping labels crisp
    val baseAlpha = when {
        isLiquid && isDark -> (0.80f - blurIntensity * 0.22f).coerceIn(0.55f, 0.85f)
        isLiquid -> (0.84f - blurIntensity * 0.20f).coerceIn(0.60f, 0.88f)
        isAmoled && isHighContrast -> 0.88f
        isAmoled -> (0.86f - blurIntensity * 0.16f).coerceIn(0.68f, 0.90f)
        isDark -> (0.86f - blurIntensity * 0.18f).coerceIn(0.64f, 0.90f)
        else -> (0.90f - blurIntensity * 0.16f).coerceIn(0.70f, 0.92f)
    }

    val containerBaseColor = when {
        isAmoled && isHighContrast -> Color(0xFF0A0A0D).copy(alpha = baseAlpha)
        isAmoled -> Color(0xFF0E0E12).copy(alpha = baseAlpha)
        isDark -> scheme.surfaceContainerHigh.copy(alpha = baseAlpha)
        else -> scheme.surfaceContainerLowest.copy(alpha = baseAlpha)
    }

    val glassSheenBrush = remember(isDark, isAmoled, isHighContrast, isLiquid, blurIntensity, scheme.primary) {
        val topHighlightAlpha = when {
            isLiquid && isDark -> 0.16f + blurIntensity * 0.12f
            isLiquid -> 0.72f + blurIntensity * 0.15f
            isDark && isHighContrast -> 0.14f
            isDark -> 0.10f
            else -> 0.65f
        }.coerceIn(0f, 0.92f)

        val topHighlight = Color.White.copy(alpha = topHighlightAlpha)
        val midRefraction = if (isLiquid) {
            scheme.primary.copy(alpha = if (isDark) 0.08f else 0.06f)
        } else {
            Color.Transparent
        }
        val bottomTint = if (isDark) {
            Color.Black.copy(alpha = if (isAmoled) 0.28f else 0.14f)
        } else {
            scheme.primary.copy(alpha = 0.05f)
        }
        Brush.verticalGradient(listOf(topHighlight, midRefraction, bottomTint))
    }

    val borderBrush = remember(isDark, isHighContrast, isLiquid, scheme.outline, scheme.outlineVariant, scheme.primary) {
        val topEdge = if (isDark) {
            Color.White.copy(alpha = if (isLiquid) 0.48f else if (isHighContrast) 0.42f else 0.24f)
        } else {
            Color.White.copy(alpha = if (isLiquid) 0.96f else 0.90f)
        }
        val bottomEdge = when {
            isLiquid && isDark -> scheme.primary.copy(alpha = 0.34f)
            isHighContrast -> scheme.outline.copy(alpha = 0.85f)
            isDark -> scheme.outlineVariant.copy(alpha = 0.55f)
            else -> scheme.outlineVariant.copy(alpha = 0.60f)
        }
        Brush.verticalGradient(listOf(topEdge, bottomEdge))
    }

    val barHeight by animateDpAsState(
        targetValue = if (isCompact) 54.dp else 68.dp,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "glassNavBarHeight"
    )
    val horizontalPadding by animateDpAsState(
        targetValue = if (isCompact) 28.dp else 18.dp,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "glassNavBarPadding"
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = horizontalPadding, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            modifier = Modifier
                .widthIn(max = 460.dp)
                .fillMaxWidth()
                .height(barHeight)
                .shadow(
                    elevation = if (isLiquid) 18.dp else if (isAmoled) 8.dp else 14.dp,
                    shape = pillShape,
                    ambientColor = if (isLiquid) scheme.primary.copy(alpha = 0.22f) else Color.Black.copy(alpha = 0.35f),
                    spotColor = Color.Black.copy(alpha = 0.45f)
                ),
            shape = pillShape,
            color = containerBaseColor,
            border = BorderStroke(if (isLiquid) 1.25.dp else 1.dp, borderBrush)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(glassSheenBrush)
                    .padding(horizontal = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    items.forEach { item ->
                        FloatingGlassNavBarItem(
                            item = item,
                            isCompact = isCompact,
                            isLiquid = isLiquid,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FloatingGlassNavBarItem(
    item: GlassNavItem,
    isCompact: Boolean,
    isLiquid: Boolean,
    modifier: Modifier = Modifier
) {
    val scheme = MaterialTheme.colorScheme
    val isDark = scheme.surface.luminance() < 0.5f

    val indicatorColor by animateColorAsState(
        targetValue = if (item.selected) {
            when {
                isLiquid && isDark -> scheme.primaryContainer.copy(alpha = 0.90f)
                isDark -> scheme.primaryContainer.copy(alpha = 0.85f)
                else -> scheme.primaryContainer
            }
        } else Color.Transparent,
        animationSpec = tween(durationMillis = 200),
        label = "glassNavIndicatorColor"
    )

    val contentColor by animateColorAsState(
        targetValue = if (item.selected) scheme.onPrimaryContainer else scheme.onSurfaceVariant,
        animationSpec = tween(durationMillis = 180),
        label = "glassNavContentColor"
    )

    val iconScale by animateFloatAsState(
        targetValue = if (item.selected) 1.06f else 1.0f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "glassNavIconScale"
    )

    val interactionSource = remember { MutableInteractionSource() }

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(percent = 50))
            .heightIn(min = 48.dp)
            .selectable(
                selected = item.selected,
                interactionSource = interactionSource,
                indication = null,
                role = Role.Tab,
                onClick = item.onClick
            )
            .padding(vertical = if (isCompact) 4.dp else 5.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .size(
                    width = if (isCompact) 46.dp else 52.dp,
                    height = if (isCompact) 40.dp else 34.dp
                )
                .clip(CircleShape)
                .background(indicatorColor),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = item.icon,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier
                    .size(22.dp)
                    .scale(iconScale)
            )
        }

        AnimatedVisibility(
            visible = !isCompact,
            enter = expandVertically(animationSpec = tween(160)) + fadeIn(animationSpec = tween(160)),
            exit = shrinkVertically(animationSpec = tween(140)) + fadeOut(animationSpec = tween(120))
        ) {
            Text(
                text = item.label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = if (item.selected) FontWeight.SemiBold else FontWeight.Medium,
                color = if (item.selected) scheme.primary else scheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 2.dp)
            )
        }
    }
}
