package com.example.shareflow.core.designsystem.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.shareflow.core.designsystem.theme.ShareFlowBrandGradients
import com.example.shareflow.core.designsystem.theme.ShareFlowDesign
import com.example.shareflow.core.designsystem.theme.ShareFlowMarpleColors

/**
 * Share Flow 2.0 Primary Brand Action Button (`SFPrimaryButton`).
 * Features the official Ruby (#CA2851) -> Coral (#FF6766) gradient fill, delicate top specular edge,
 * soft brand shadow, 48dp minimum touch target, and responsive spring press physics.
 */
@Composable
fun SFPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    isLoading: Boolean = false,
    leadingIcon: ImageVector? = null,
    shape: Shape = ShareFlowDesign.shapes.button,
    contentPadding: PaddingValues = PaddingValues(horizontal = 22.dp, vertical = 12.dp)
) {
    val spacing = ShareFlowDesign.spacing
    val semantic = ShareFlowDesign.semanticColors
    val glass = ShareFlowDesign.glass
    val motion = ShareFlowDesign.motion
    val reducedMotion = ShareFlowDesign.reducedMotion
    val performanceProfile = ShareFlowDesign.performanceProfile
    val isInteractive = enabled && !isLoading
    val enablePressScale = isInteractive && !reducedMotion && performanceProfile.allowPressScaleMicroAnimations

    val interactionSource = remember { MutableInteractionSource() }
    val scaleModifier = if (enablePressScale) {
        val isPressed by interactionSource.collectIsPressedAsState()
        val scaleState = animateFloatAsState(
            targetValue = if (isPressed) motion.pressScale else 1f,
            animationSpec = motion.buttonSpring(),
            label = "sf_primary_btn_scale"
        )
        Modifier.graphicsLayer {
            val s = scaleState.value
            scaleX = s
            scaleY = s
        }
    } else {
        Modifier
    }

    val contentColor = if (isInteractive) Color.White else semantic.onDisabled
    val activeGradient = remember { ShareFlowBrandGradients.primaryButtonGradient() }
    val outlineVariant = MaterialTheme.colorScheme.outlineVariant
    val borderStroke = remember(isInteractive, outlineVariant, glass.isDark) {
        when {
            !isInteractive -> BorderStroke(1.dp, outlineVariant)
            glass.isDark -> BorderStroke(1.dp, ShareFlowMarpleColors.Ruby)
            else -> BorderStroke(
                width = 1.dp,
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.42f),
                        ShareFlowMarpleColors.Cream.copy(alpha = 0.14f)
                    )
                )
            )
        }
    }
    val useShadow = isInteractive && performanceProfile.allowPressScaleMicroAnimations

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .then(scaleModifier)
            .heightIn(min = spacing.minTouchTarget)
            .minimumInteractiveComponentSize()
            .then(
                if (useShadow) {
                    Modifier.shadow(
                        elevation = 5.dp,
                        shape = shape,
                        clip = false,
                        ambientColor = glass.ambientShadow,
                        spotColor = ShareFlowMarpleColors.Ruby.copy(alpha = 0.24f)
                    )
                } else {
                    Modifier
                }
            )
            .clip(shape)
            .then(
                when {
                    !isInteractive -> Modifier.background(color = semantic.disabled)
                    glass.isDark -> Modifier.background(color = ShareFlowMarpleColors.Ruby)
                    else -> Modifier.background(brush = activeGradient)
                }
            )
            .border(border = borderStroke, shape = shape)
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(color = Color.White),
                enabled = isInteractive,
                role = Role.Button,
                onClick = onClick
            )
            .semantics { role = Role.Button }
            .padding(contentPadding)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            if (isLoading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                    color = contentColor
                )
                Spacer(modifier = Modifier.width(spacing.xs))
            } else if (leadingIcon != null) {
                Icon(
                    imageVector = leadingIcon,
                    contentDescription = null,
                    tint = contentColor,
                    modifier = Modifier.size(spacing.iconSmall)
                )
                Spacer(modifier = Modifier.width(spacing.xs))
            }
            Text(
                text = text,
                style = MaterialTheme.typography.labelLarge,
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Share Flow 2.0 Secondary Liquid Glass Action Button (`SFSecondaryButton`).
 * Translucent glass surface with crisp rim highlight and Coral/Ruby or destructive semantic tinting.
 */
@Composable
fun SFSecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    outlined: Boolean = true,
    isDestructive: Boolean = false,
    leadingIcon: ImageVector? = null,
    shape: Shape = ShareFlowDesign.shapes.button,
    contentPadding: PaddingValues = PaddingValues(horizontal = 20.dp, vertical = 12.dp)
) {
    val spacing = ShareFlowDesign.spacing
    val semantic = ShareFlowDesign.semanticColors
    val glass = ShareFlowDesign.glass
    val motion = ShareFlowDesign.motion
    val reducedMotion = ShareFlowDesign.reducedMotion
    val performanceProfile = ShareFlowDesign.performanceProfile
    val enablePressScale = enabled && !reducedMotion && performanceProfile.allowPressScaleMicroAnimations

    val interactionSource = remember { MutableInteractionSource() }
    val scaleModifier = if (enablePressScale) {
        val isPressed by interactionSource.collectIsPressedAsState()
        val scaleState = animateFloatAsState(
            targetValue = if (isPressed) motion.pressScale else 1f,
            animationSpec = motion.buttonSpring(),
            label = "sf_secondary_btn_scale"
        )
        Modifier.graphicsLayer {
            val s = scaleState.value
            scaleX = s
            scaleY = s
        }
    } else {
        Modifier
    }

    val colorScheme = MaterialTheme.colorScheme
    val containerColor = when {
        !enabled -> semantic.disabled.copy(alpha = 0.55f)
        isDestructive && !outlined -> colorScheme.errorContainer
        isDestructive -> glass.cardBackground
        !outlined -> colorScheme.secondaryContainer.copy(alpha = 0.85f)
        else -> glass.cardBackground
    }

    val contentColor = when {
        !enabled -> semantic.onDisabled
        isDestructive && !outlined -> colorScheme.onErrorContainer
        isDestructive -> colorScheme.error
        !outlined -> colorScheme.onSecondaryContainer
        else -> colorScheme.primary
    }

    val borderStroke = remember(
        enabled,
        isDestructive,
        outlined,
        semantic.disabled,
        colorScheme.error,
        colorScheme.secondary,
        glass.isDark,
        glass.borderTop,
        glass.borderMiddle
    ) {
        when {
            !enabled -> BorderStroke(1.dp, semantic.disabled)
            isDestructive -> BorderStroke(1.dp, colorScheme.error.copy(alpha = 0.52f))
            outlined && glass.isDark -> BorderStroke(1.dp, glass.borderMiddle)
            outlined -> BorderStroke(
                width = 1.dp,
                brush = Brush.verticalGradient(
                    colors = listOf(
                        glass.borderTop,
                        colorScheme.secondary.copy(alpha = 0.45f)
                    )
                )
            )
            else -> BorderStroke(1.dp, colorScheme.secondary.copy(alpha = 0.28f))
        }
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .then(scaleModifier)
            .heightIn(min = spacing.minTouchTarget)
            .minimumInteractiveComponentSize()
            .clip(shape)
            .background(containerColor)
            .border(border = borderStroke, shape = shape)
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(color = contentColor),
                enabled = enabled,
                role = Role.Button,
                onClick = onClick
            )
            .semantics { role = Role.Button }
            .padding(contentPadding)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            if (leadingIcon != null) {
                Icon(
                    imageVector = leadingIcon,
                    contentDescription = null,
                    tint = contentColor,
                    modifier = Modifier.size(spacing.iconSmall)
                )
                Spacer(modifier = Modifier.width(spacing.xs))
            }
            Text(
                text = text,
                style = MaterialTheme.typography.labelLarge,
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Share Flow 2.0 Frosted Glass Icon Button (`SFIconButton`).
 * Always enforces a 48dp accessible touch target with soft frosted background and spring press feedback.
 */
@Composable
fun SFIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    tint: Color = MaterialTheme.colorScheme.onSurface,
    containerColor: Color? = null,
    shape: Shape = CircleShape,
    iconSize: Dp = 20.dp,
    visualSize: Dp = 42.dp
) {
    val glass = ShareFlowDesign.glass
    val motion = ShareFlowDesign.motion
    val reducedMotion = ShareFlowDesign.reducedMotion
    val performanceProfile = ShareFlowDesign.performanceProfile
    val enablePressScale = enabled && !reducedMotion && performanceProfile.allowPressScaleMicroAnimations

    val interactionSource = remember { MutableInteractionSource() }
    val scaleModifier = if (enablePressScale) {
        val isPressed by interactionSource.collectIsPressedAsState()
        val scaleState = animateFloatAsState(
            targetValue = if (isPressed) motion.iconPressScale else 1f,
            animationSpec = motion.buttonSpring(),
            label = "sf_icon_btn_scale"
        )
        Modifier.graphicsLayer {
            val s = scaleState.value
            scaleX = s
            scaleY = s
        }
    } else {
        Modifier
    }
    val resolvedContainer = containerColor ?: glass.cardBackground
    val iconBorderStroke = remember(glass.isDark, glass.borderTop, glass.borderMiddle, glass.borderBottom) {
        if (glass.isDark) {
            BorderStroke(width = 1.dp, color = glass.borderMiddle)
        } else {
            BorderStroke(
                width = 1.dp,
                brush = Brush.verticalGradient(listOf(glass.borderTop, glass.borderBottom))
            )
        }
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .minimumInteractiveComponentSize()
            .semantics {
                this.contentDescription = contentDescription
                this.role = Role.Button
            }
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(bounded = false, radius = 24.dp, color = tint),
                enabled = enabled,
                role = Role.Button,
                onClick = onClick
            )
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(visualSize)
                .then(scaleModifier)
                .clip(shape)
                .background(resolvedContainer)
                .border(
                    border = iconBorderStroke,
                    shape = shape
                )
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (enabled) tint else ShareFlowDesign.semanticColors.onDisabled,
                modifier = Modifier.size(iconSize)
            )
        }
    }
}
