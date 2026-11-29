package com.example.shareflow.ui.transfer

import android.content.Context
import android.provider.Settings
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.PauseCircleOutline
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Sync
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.airbnb.lottie.LottieProperty
import com.airbnb.lottie.RenderMode
import com.airbnb.lottie.compose.LottieAnimation
import com.airbnb.lottie.compose.LottieCompositionSpec
import com.airbnb.lottie.compose.LottieConstants
import com.airbnb.lottie.compose.animateLottieCompositionAsState
import com.airbnb.lottie.compose.rememberLottieComposition
import com.airbnb.lottie.compose.rememberLottieDynamicProperties
import com.airbnb.lottie.compose.rememberLottieDynamicProperty
import com.example.R
import com.example.shareflow.core.common.ShareFlowFormatters
import com.example.shareflow.core.designsystem.theme.ShareFlowDesign
import com.example.shareflow.domain.model.TransferDirection
import com.example.shareflow.domain.model.TransferState
import kotlin.math.ln

/**
 * Qualitative throughput classification derived strictly from real transfer state and speed.
 */
enum class TransferSpeedTier(@param:StringRes val labelRes: Int) {
    IDLE(R.string.transfer_visualizer_speed_idle),
    STEADY(R.string.transfer_visualizer_speed_steady),
    FAST(R.string.transfer_visualizer_speed_fast),
    TURBO(R.string.transfer_visualizer_speed_turbo),
    VERIFYING(R.string.transfer_visualizer_speed_verifying),
    PAUSED(R.string.transfer_visualizer_speed_paused),
    COMPLETED(R.string.transfer_visualizer_speed_completed),
    ERROR(R.string.transfer_visualizer_speed_error)
}

/**
 * Pure, deterministic mapping from real transfer telemetry (state, throughput, direction, layout)
 * to Lottie playback speed, active playback state, speed tier, and directional mirroring.
 */
object TransferAnimationPhysics {
    const val MIN_STREAM_SPEED: Float = 0.55f
    const val MAX_STREAM_SPEED: Float = 3.0f
    const val VERIFYING_SPEED: Float = 0.75f
    const val FAST_THRESHOLD_BYTES_PER_SEC: Long = 5L * 1024L * 1024L
    const val TURBO_THRESHOLD_BYTES_PER_SEC: Long = 25L * 1024L * 1024L

    fun computePlaybackSpeed(state: TransferState, bytesPerSecond: Long): Float {
        return when (state) {
            TransferState.TRANSFERRING -> {
                val safeBytes = bytesPerSecond.coerceAtLeast(0L)
                if (safeBytes <= 0L) {
                    MIN_STREAM_SPEED
                } else {
                    val mbPerSec = safeBytes.toDouble() / (1024.0 * 1024.0)
                    (0.60 + 0.54 * ln(1.0 + mbPerSec * 1.45))
                        .toFloat()
                        .coerceIn(MIN_STREAM_SPEED, MAX_STREAM_SPEED)
                }
            }
            TransferState.VERIFYING -> VERIFYING_SPEED
            TransferState.PENDING,
            TransferState.CONNECTING,
            TransferState.WAITING_APPROVAL -> MIN_STREAM_SPEED
            TransferState.COMPLETED -> 1.0f
            TransferState.PAUSED,
            TransferState.FAILED,
            TransferState.CANCELLED -> 0f
        }
    }

    fun shouldPlayStream(state: TransferState): Boolean {
        return when (state) {
            TransferState.TRANSFERRING,
            TransferState.VERIFYING,
            TransferState.PENDING,
            TransferState.CONNECTING,
            TransferState.WAITING_APPROVAL -> true
            TransferState.PAUSED,
            TransferState.COMPLETED,
            TransferState.FAILED,
            TransferState.CANCELLED -> false
        }
    }

    fun classifySpeedTier(state: TransferState, bytesPerSecond: Long): TransferSpeedTier {
        return when (state) {
            TransferState.COMPLETED -> TransferSpeedTier.COMPLETED
            TransferState.PAUSED -> TransferSpeedTier.PAUSED
            TransferState.FAILED,
            TransferState.CANCELLED -> TransferSpeedTier.ERROR
            TransferState.VERIFYING -> TransferSpeedTier.VERIFYING
            TransferState.PENDING,
            TransferState.CONNECTING,
            TransferState.WAITING_APPROVAL -> TransferSpeedTier.IDLE
            TransferState.TRANSFERRING -> {
                val safeBytes = bytesPerSecond.coerceAtLeast(0L)
                when {
                    safeBytes >= TURBO_THRESHOLD_BYTES_PER_SEC -> TransferSpeedTier.TURBO
                    safeBytes >= FAST_THRESHOLD_BYTES_PER_SEC -> TransferSpeedTier.FAST
                    safeBytes > 0L -> TransferSpeedTier.STEADY
                    else -> TransferSpeedTier.IDLE
                }
            }
        }
    }

    /**
     * Ensures packets visually stream from the true sender endpoint toward the true receiver
     * endpoint in both LTR and RTL (Arabic) layouts.
     */
    fun streamScaleX(direction: TransferDirection, isRtl: Boolean): Float {
        val moveLeftToRight = (direction == TransferDirection.SENT) != isRtl
        return if (moveLeftToRight) 1f else -1f
    }

    fun isReducedMotionEnabled(context: Context): Boolean {
        return runCatching {
            val scale = Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f
            )
            scale == 0f
        }.getOrDefault(false)
    }
}

/**
 * Compact, single-row device-to-device Lottie visualizer displaying packet movement speed,
 * direction, and transfer progress between This Device and the connected peer while preserving
 * generous above-the-fold visibility for controls and metrics.
 */
@Composable
fun TransferFlowLottieStage(
    sessionId: String,
    peerName: String,
    direction: TransferDirection,
    state: TransferState,
    progressFraction: Float,
    bytesPerSecond: Long,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val layoutDirection = LocalLayoutDirection.current
    val isRtl = layoutDirection == LayoutDirection.Rtl
    val semantic = ShareFlowDesign.semanticColors
    val locale = ShareFlowDesign.locale
    val colorScheme = MaterialTheme.colorScheme

    val safeProgress = progressFraction.coerceIn(0f, 1f)
    val animatedProgress by animateFloatAsState(
        targetValue = safeProgress,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "lottie_stage_progress_$sessionId"
    )

    val speedTier = remember(state, bytesPerSecond) {
        TransferAnimationPhysics.classifySpeedTier(state, bytesPerSecond)
    }
    val targetSpeed = remember(state, bytesPerSecond) {
        TransferAnimationPhysics.computePlaybackSpeed(state, bytesPerSecond)
    }
    val smoothSpeed by animateFloatAsState(
        targetValue = targetSpeed,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessLow
        ),
        label = "lottie_playback_speed_$sessionId"
    )
    val reducedMotion = remember(context) {
        TransferAnimationPhysics.isReducedMotionEnabled(context)
    }
    val shouldPlayStream = TransferAnimationPhysics.shouldPlayStream(state) && !reducedMotion
    val streamMirrorScaleX = TransferAnimationPhysics.streamScaleX(direction, isRtl)

    val isSent = direction == TransferDirection.SENT
    val primaryPacketColor = if (isSent) colorScheme.primary else colorScheme.secondary
    val secondaryPacketColor = if (isSent) colorScheme.secondary else colorScheme.primary
    val tertiaryPacketColor = colorScheme.tertiary

    val formattedSpeed = ShareFlowFormatters.formatTransferSpeed(bytesPerSecond, locale)
    val formattedPercent = ShareFlowFormatters.formatPercentage(safeProgress, locale)
    val stageDescription = when {
        state == TransferState.COMPLETED -> stringResource(R.string.transfer_visualizer_cd_completed, peerName)
        isSent -> stringResource(R.string.transfer_visualizer_cd_sending, peerName, formattedSpeed, formattedPercent)
        else -> stringResource(R.string.transfer_visualizer_cd_receiving, peerName, formattedSpeed, formattedPercent)
    }

    val tierIcon = speedTierIcon(speedTier)
    val (tierBg, tierFg) = speedTierColors(speedTier)

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .semantics { contentDescription = stageDescription }
            .testTag("transfer_lottie_stage_$sessionId"),
        shape = RoundedCornerShape(14.dp),
        color = colorScheme.surfaceContainer,
        border = BorderStroke(
            width = 1.dp,
            color = when (state) {
                TransferState.COMPLETED -> semantic.success.copy(alpha = 0.35f)
                TransferState.FAILED -> colorScheme.error.copy(alpha = 0.35f)
                TransferState.TRANSFERRING -> primaryPacketColor.copy(alpha = 0.28f)
                else -> colorScheme.outlineVariant
            }
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            DeviceEndpointDot(
                accentColor = if (isSent) colorScheme.primary else colorScheme.secondary,
                containerColor = if (isSent) colorScheme.primaryContainer else colorScheme.secondaryContainer,
                isActiveEndpoint = state == TransferState.TRANSFERRING && isSent
            )

            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(30.dp)
                    .testTag("transfer_lottie_animation_$sessionId"),
                contentAlignment = Alignment.Center
            ) {
                AnimatedContent(
                    targetState = state == TransferState.COMPLETED,
                    transitionSpec = { fadeIn() togetherWith fadeOut() },
                    label = "transfer_lottie_mode_$sessionId"
                ) { isCompleted ->
                    if (isCompleted) {
                        CompletedLottieBridge(
                            successColor = semantic.success,
                            onSuccessColor = semantic.onSuccess,
                            playAnimation = !reducedMotion
                        )
                    } else {
                        DataStreamLottieBridge(
                            progressFraction = animatedProgress,
                            playbackSpeed = smoothSpeed.coerceAtLeast(TransferAnimationPhysics.MIN_STREAM_SPEED),
                            isPlaying = shouldPlayStream,
                            mirrorScaleX = streamMirrorScaleX,
                            primaryColor = primaryPacketColor,
                            secondaryColor = secondaryPacketColor,
                            tertiaryColor = tertiaryPacketColor,
                            isPausedOrStopped = !TransferAnimationPhysics.shouldPlayStream(state)
                        )
                    }
                }
            }

            DeviceEndpointDot(
                accentColor = if (isSent) colorScheme.secondary else colorScheme.primary,
                containerColor = if (isSent) colorScheme.secondaryContainer else colorScheme.primaryContainer,
                isActiveEndpoint = state == TransferState.TRANSFERRING && !isSent
            )

            Surface(
                shape = CircleShape,
                color = tierBg,
                modifier = Modifier
                    .semantics(mergeDescendants = true) {}
                    .testTag("transfer_speed_tier_$sessionId")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = tierIcon,
                        contentDescription = null,
                        tint = tierFg,
                        modifier = Modifier.size(13.dp)
                    )
                    Text(
                        text = stringResource(speedTier.labelRes),
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = tierFg,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

/**
 * Compact inline Lottie data-stream indicator for lightweight transfer cards such as
 * [com.example.shareflow.core.designsystem.components.TransferProgressCard].
 */
@Composable
fun CompactTransferLottieStrip(
    direction: TransferDirection,
    progressFraction: Float,
    bytesPerSecond: Long,
    isActive: Boolean = true,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val colorScheme = MaterialTheme.colorScheme
    val isSent = direction == TransferDirection.SENT
    val state = if (isActive) TransferState.TRANSFERRING else TransferState.PAUSED
    val reducedMotion = remember(context) {
        TransferAnimationPhysics.isReducedMotionEnabled(context)
    }
    val playbackSpeed = remember(state, bytesPerSecond) {
        TransferAnimationPhysics.computePlaybackSpeed(state, bytesPerSecond)
            .coerceAtLeast(TransferAnimationPhysics.MIN_STREAM_SPEED)
    }
    val mirrorScaleX = TransferAnimationPhysics.streamScaleX(direction, isRtl)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(26.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(colorScheme.surfaceContainer),
        contentAlignment = Alignment.Center
    ) {
        DataStreamLottieBridge(
            progressFraction = progressFraction.coerceIn(0f, 1f),
            playbackSpeed = playbackSpeed,
            isPlaying = isActive && !reducedMotion,
            mirrorScaleX = mirrorScaleX,
            primaryColor = if (isSent) colorScheme.primary else colorScheme.secondary,
            secondaryColor = if (isSent) colorScheme.secondary else colorScheme.primary,
            tertiaryColor = colorScheme.tertiary,
            isPausedOrStopped = !isActive
        )
    }
}

/**
 * Compact inline Lottie completion checkmark badge for multi-item completed cards so
 * per-file Install/View actions remain immediately visible above the fold.
 */
@Composable
fun CompletedLottieInlineIcon(
    sessionId: String,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val semantic = ShareFlowDesign.semanticColors
    val reducedMotion = remember(context) {
        TransferAnimationPhysics.isReducedMotionEnabled(context)
    }
    val composition by rememberLottieComposition(
        LottieCompositionSpec.RawRes(R.raw.lottie_transfer_complete)
    )
    val lottieProgress by animateLottieCompositionAsState(
        composition = composition,
        isPlaying = !reducedMotion,
        iterations = 1,
        speed = 1.0f
    )
    val dynamicProperties = rememberLottieDynamicProperties(
        rememberLottieDynamicProperty(
            property = LottieProperty.COLOR,
            value = semantic.verifiedBadge.toArgb(),
            keyPath = arrayOf("BadgeCircle", "CircleGroup", "BadgeFill")
        ),
        rememberLottieDynamicProperty(
            property = LottieProperty.STROKE_COLOR,
            value = semantic.verifiedBadge.toArgb(),
            keyPath = arrayOf("HaloRing", "HaloGroup", "HaloStroke")
        ),
        rememberLottieDynamicProperty(
            property = LottieProperty.STROKE_COLOR,
            value = semantic.onSuccess.toArgb(),
            keyPath = arrayOf("Checkmark", "CheckGroup", "CheckStroke")
        )
    )

    Box(
        modifier = modifier
            .size(20.dp)
            .testTag("transfer_lottie_completed_badge_$sessionId"),
        contentAlignment = Alignment.Center
    ) {
        if (composition != null) {
            LottieAnimation(
                composition = composition,
                progress = { if (!reducedMotion) lottieProgress else 1f },
                dynamicProperties = dynamicProperties,
                contentScale = ContentScale.Fit,
                renderMode = RenderMode.AUTOMATIC,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Icon(
                imageVector = Icons.Filled.CheckCircle,
                contentDescription = null,
                tint = semantic.verifiedBadge,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
private fun DataStreamLottieBridge(
    progressFraction: Float,
    playbackSpeed: Float,
    isPlaying: Boolean,
    mirrorScaleX: Float,
    primaryColor: Color,
    secondaryColor: Color,
    tertiaryColor: Color,
    isPausedOrStopped: Boolean
) {
    val composition by rememberLottieComposition(
        LottieCompositionSpec.RawRes(R.raw.lottie_transfer_data_stream)
    )
    val lottieProgress by animateLottieCompositionAsState(
        composition = composition,
        isPlaying = isPlaying,
        iterations = LottieConstants.IterateForever,
        speed = playbackSpeed,
        restartOnPlay = false
    )

    val dynamicProperties = rememberLottieDynamicProperties(
        rememberLottieDynamicProperty(
            property = LottieProperty.COLOR,
            value = primaryColor.toArgb(),
            keyPath = arrayOf("PacketPrimary", "PacketBody", "PrimaryFill")
        ),
        rememberLottieDynamicProperty(
            property = LottieProperty.COLOR,
            value = secondaryColor.toArgb(),
            keyPath = arrayOf("PacketSecondary", "PacketBody", "SecondaryFill")
        ),
        rememberLottieDynamicProperty(
            property = LottieProperty.COLOR,
            value = tertiaryColor.toArgb(),
            keyPath = arrayOf("PacketWrapOut", "PacketBody", "TertiaryFill")
        ),
        rememberLottieDynamicProperty(
            property = LottieProperty.COLOR,
            value = tertiaryColor.toArgb(),
            keyPath = arrayOf("PacketWrapIn", "PacketBody", "TertiaryFill")
        ),
        rememberLottieDynamicProperty(
            property = LottieProperty.STROKE_COLOR,
            value = primaryColor.toArgb(),
            keyPath = arrayOf("SourceRipple", "Ripple", "RippleStroke")
        ),
        rememberLottieDynamicProperty(
            property = LottieProperty.STROKE_COLOR,
            value = secondaryColor.toArgb(),
            keyPath = arrayOf("TargetRipple", "Ripple", "RippleStroke")
        ),
        rememberLottieDynamicProperty(
            property = LottieProperty.COLOR,
            value = primaryColor.toArgb(),
            keyPath = arrayOf("ConduitTrack", "SourceNode", "SourceFill")
        ),
        rememberLottieDynamicProperty(
            property = LottieProperty.COLOR,
            value = secondaryColor.toArgb(),
            keyPath = arrayOf("ConduitTrack", "TargetNode", "TargetFill")
        )
    )

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        // Real-time progress glow rail anchored directly along the device bridge
        val isDarkRail = ShareFlowDesign.glass.isDark
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp)
                .height(5.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
        ) {
            if (progressFraction > 0f) {
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(progressFraction.coerceIn(0f, 1f))
                        .clip(CircleShape)
                        .then(
                            if (isDarkRail) {
                                Modifier.background(primaryColor)
                            } else {
                                Modifier.background(
                                    Brush.horizontalGradient(
                                        colors = listOf(primaryColor, secondaryColor, tertiaryColor)
                                    )
                                )
                            }
                        )
                )
            }
        }

        if (composition != null) {
            LottieAnimation(
                composition = composition,
                progress = { if (isPausedOrStopped) 0.35f else lottieProgress },
                dynamicProperties = dynamicProperties,
                contentScale = ContentScale.Fit,
                renderMode = RenderMode.AUTOMATIC,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = mirrorScaleX
                        alpha = if (isPausedOrStopped) 0.45f else 1f
                    }
            )
        }
    }
}

@Composable
private fun CompletedLottieBridge(
    successColor: Color,
    onSuccessColor: Color,
    playAnimation: Boolean
) {
    val composition by rememberLottieComposition(
        LottieCompositionSpec.RawRes(R.raw.lottie_transfer_complete)
    )
    val lottieProgress by animateLottieCompositionAsState(
        composition = composition,
        isPlaying = playAnimation,
        iterations = 1,
        speed = 1.0f
    )
    val dynamicProperties = rememberLottieDynamicProperties(
        rememberLottieDynamicProperty(
            property = LottieProperty.COLOR,
            value = successColor.toArgb(),
            keyPath = arrayOf("BadgeCircle", "CircleGroup", "BadgeFill")
        ),
        rememberLottieDynamicProperty(
            property = LottieProperty.STROKE_COLOR,
            value = successColor.toArgb(),
            keyPath = arrayOf("HaloRing", "HaloGroup", "HaloStroke")
        ),
        rememberLottieDynamicProperty(
            property = LottieProperty.STROKE_COLOR,
            value = onSuccessColor.toArgb(),
            keyPath = arrayOf("Checkmark", "CheckGroup", "CheckStroke")
        )
    )

    Row(
        modifier = Modifier.fillMaxSize(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            modifier = Modifier
                .weight(1f)
                .height(3.dp)
                .clip(CircleShape)
                .background(successColor.copy(alpha = 0.55f))
        )
        Box(
            modifier = Modifier.size(28.dp),
            contentAlignment = Alignment.Center
        ) {
            if (composition != null) {
                LottieAnimation(
                    composition = composition,
                    progress = { if (playAnimation) lottieProgress else 1f },
                    dynamicProperties = dynamicProperties,
                    contentScale = ContentScale.Fit,
                    renderMode = RenderMode.AUTOMATIC,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Icon(
                    imageVector = Icons.Filled.CheckCircle,
                    contentDescription = null,
                    tint = successColor,
                    modifier = Modifier.size(24.dp)
                )
            }
        }
        Box(
            modifier = Modifier
                .weight(1f)
                .height(3.dp)
                .clip(CircleShape)
                .background(successColor.copy(alpha = 0.55f))
        )
    }
}

@Composable
private fun DeviceEndpointDot(
    accentColor: Color,
    containerColor: Color,
    isActiveEndpoint: Boolean
) {
    Surface(
        shape = CircleShape,
        color = containerColor,
        border = if (isActiveEndpoint) BorderStroke(1.5.dp, accentColor) else null,
        modifier = Modifier.size(28.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = Icons.Filled.PhoneAndroid,
                contentDescription = null,
                tint = accentColor,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

private fun speedTierIcon(tier: TransferSpeedTier): ImageVector = when (tier) {
    TransferSpeedTier.IDLE -> Icons.Filled.Sync
    TransferSpeedTier.STEADY -> Icons.Filled.Speed
    TransferSpeedTier.FAST -> Icons.Filled.Bolt
    TransferSpeedTier.TURBO -> Icons.Filled.Bolt
    TransferSpeedTier.VERIFYING -> Icons.Filled.Security
    TransferSpeedTier.PAUSED -> Icons.Filled.PauseCircleOutline
    TransferSpeedTier.COMPLETED -> Icons.Filled.CheckCircle
    TransferSpeedTier.ERROR -> Icons.Filled.ErrorOutline
}

@Composable
private fun speedTierColors(tier: TransferSpeedTier): Pair<Color, Color> {
    val semantic = ShareFlowDesign.semanticColors
    val cs = MaterialTheme.colorScheme
    return when (tier) {
        TransferSpeedTier.TURBO -> cs.primaryContainer to cs.onPrimaryContainer
        TransferSpeedTier.FAST -> cs.secondaryContainer to cs.onSecondaryContainer
        TransferSpeedTier.STEADY -> cs.tertiaryContainer to cs.onTertiaryContainer
        TransferSpeedTier.VERIFYING -> semantic.verifiedContainer to semantic.verifiedBadge
        TransferSpeedTier.COMPLETED -> semantic.successContainer to semantic.success
        TransferSpeedTier.PAUSED -> semantic.warningContainer to semantic.warningAccent
        TransferSpeedTier.ERROR -> cs.errorContainer to cs.onErrorContainer
        TransferSpeedTier.IDLE -> cs.surfaceContainerHighest to cs.onSurfaceVariant
    }
}
