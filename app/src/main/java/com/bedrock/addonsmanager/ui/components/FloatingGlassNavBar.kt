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
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
 * Floating pill-shaped navigation bar with a frosted glass appearance:
 * translucent surface, subtle vertical specular highlight, crisp hairline border,
 * and smooth spring-animated active pill indicator.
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

    val pillShape = RoundedCornerShape(percent = 50)

    val containerBaseColor = when {
        isAmoled && isHighContrast -> Color(0xFF0A0A0D).copy(alpha = 0.88f)
        isAmoled -> Color(0xFF0E0E12).copy(alpha = 0.78f)
        isDark -> scheme.surfaceContainerHigh.copy(alpha = 0.76f)
        else -> scheme.surfaceContainerLowest.copy(alpha = 0.80f)
    }

    val glassSheenBrush = remember(isDark, isAmoled, isHighContrast) {
        val topHighlight = if (isDark) {
            Color.White.copy(alpha = if (isHighContrast) 0.14f else 0.10f)
        } else {
            Color.White.copy(alpha = 0.65f)
        }
        val bottomTint = if (isDark) {
            Color.Black.copy(alpha = if (isAmoled) 0.28f else 0.14f)
        } else {
            scheme.primary.copy(alpha = 0.04f)
        }
        Brush.verticalGradient(listOf(topHighlight, Color.Transparent, bottomTint))
    }

    val borderBrush = remember(isDark, isHighContrast, scheme.outline, scheme.outlineVariant) {
        val topEdge = if (isDark) {
            Color.White.copy(alpha = if (isHighContrast) 0.42f else 0.24f)
        } else {
            Color.White.copy(alpha = 0.90f)
        }
        val bottomEdge = when {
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
                    elevation = if (isAmoled) 8.dp else 14.dp,
                    shape = pillShape,
                    ambientColor = Color.Black.copy(alpha = 0.35f),
                    spotColor = Color.Black.copy(alpha = 0.45f)
                ),
            shape = pillShape,
            color = containerBaseColor,
            border = BorderStroke(1.dp, borderBrush)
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
    modifier: Modifier = Modifier
) {
    val scheme = MaterialTheme.colorScheme
    val isDark = scheme.surface.luminance() < 0.5f

    val indicatorColor by animateColorAsState(
        targetValue = if (item.selected) {
            if (isDark) scheme.primaryContainer.copy(alpha = 0.85f)
            else scheme.primaryContainer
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
            .clickable(
                interactionSource = interactionSource,
                indication = null,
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
                contentDescription = item.label,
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
