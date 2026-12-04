package com.example.shareflow.ui.transfer

import android.content.Context
import android.provider.Settings
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.withInfiniteAnimationFrameNanos
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.shareflow.core.common.ShareFlowFormatters
import com.example.shareflow.core.designsystem.theme.ShareFlowDesign
import com.example.shareflow.domain.model.TransferDirection
import com.example.shareflow.domain.model.TransferState
import kotlin.math.PI
import kotlin.math.ln
import kotlin.math.sin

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
 * to packet-stream speed, active playback state, speed tier, and directional mirroring.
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
 * Compact, single-row device-to-device packet visualizer displaying movement speed,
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
    val layoutDirection = LocalLayoutDirection.current
    val isRtl = layoutDirection == LayoutDirection.Rtl
    val semantic = ShareFlowDesign.semanticColors
    val locale = ShareFlowDesign.locale
    val colorScheme = MaterialTheme.colorScheme
    val reducedMotion = ShareFlowDesign.reducedMotion

    val safeProgress = progressFraction.coerceIn(0f, 1f)
    val animatedProgress by animateFloatAsState(
        targetValue = safeProgress,
        animationSpec = if (reducedMotion) {
            tween(durationMillis = 0)
        } else {
            spring(
                dampingRatio = Spring.DampingRatioNoBouncy,
                stiffness = Spring.StiffnessMediumLow
            )
        },
        label = "stream_stage_progress_$sessionId"
    )

    val speedTier = remember(state, bytesPerSecond) {
        TransferAnimationPhysics.classifySpeedTier(state, bytesPerSecond)
    }
    val targetSpeed = remember(state, bytesPerSecond) {
        TransferAnimationPhysics.computePlaybackSpeed(state, bytesPerSecond)
    }
    val smoothSpeed by animateFloatAsState(
        targetValue = targetSpeed,
        animationSpec = if (reducedMotion) {
            tween(durationMillis = 0)
        } else {
            spring(
                dampingRatio = Spring.DampingRatioNoBouncy,
                stiffness = Spring.StiffnessLow
            )
        },
        label = "stream_playback_speed_$sessionId"
    )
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
                    label = "transfer_stage_mode_$sessionId"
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
 * Compact inline data-stream indicator for lightweight transfer cards such as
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
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val colorScheme = MaterialTheme.colorScheme
    val isSent = direction == TransferDirection.SENT
    val state = if (isActive) TransferState.TRANSFERRING else TransferState.PAUSED
    val reducedMotion = ShareFlowDesign.reducedMotion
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
 * Compact inline completion checkmark badge for multi-item completed cards so
 * per-file Install/View actions remain immediately visible above the fold.
 */
@Composable
fun CompletedLottieInlineIcon(
    sessionId: String,
    modifier: Modifier = Modifier
) {
    val semantic = ShareFlowDesign.semanticColors
    val reducedMotion = ShareFlowDesign.reducedMotion

    Box(
        modifier = modifier
            .size(20.dp)
            .testTag("transfer_lottie_completed_badge_$sessionId"),
        contentAlignment = Alignment.Center
    ) {
        AnimatedCompletedCheckBadge(
            badgeColor = semantic.verifiedBadge,
            checkColor = semantic.onSuccess,
            playAnimation = !reducedMotion,
            modifier = Modifier.fillMaxSize()
        )
    }
}

/**
 * Hardware-accelerated native Compose Canvas data-stream renderer.
 * Reads [streamPhase] strictly inside the Draw phase so frame ticks bypass composition & layout.
 */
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
    val trackBgColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
    val isDarkRail = ShareFlowDesign.glass.isDark
    val currentSpeedState = rememberUpdatedState(playbackSpeed)
    val currentProgressState = rememberUpdatedState(progressFraction)
    val streamPhase = remember { mutableFloatStateOf(0.35f) }

    LaunchedEffect(isPlaying) {
        if (!isPlaying) return@LaunchedEffect
        var lastFrameNanos = withInfiniteAnimationFrameNanos { it }
        while (true) {
            withInfiniteAnimationFrameNanos { frameNanos ->
                val dtSeconds = ((frameNanos - lastFrameNanos).coerceIn(0L, 100_000_000L)) / 1_000_000_000f
                lastFrameNanos = frameNanos
                // Advance phase smoothly at ~0.72 cycles/sec scaled by live transfer speed
                streamPhase.floatValue = (streamPhase.floatValue + dtSeconds * currentSpeedState.value * 0.72f) % 1f
            }
        }
    }

    val gradientColors = remember(primaryColor, secondaryColor, tertiaryColor) {
        listOf(primaryColor, secondaryColor, tertiaryColor)
    }
    val packetColors = remember(primaryColor, secondaryColor, tertiaryColor) {
        listOf(primaryColor, secondaryColor, tertiaryColor, primaryColor)
    }
    val packetOffsets = remember { floatArrayOf(0f, 0.25f, 0.50f, 0.75f) }

    Spacer(
        modifier = Modifier
            .fillMaxSize()
            .drawWithCache {
                val hPad = 6.dp.toPx()
                val trackStart = hPad
                val trackEnd = (size.width - hPad).coerceAtLeast(trackStart + 1f)
                val trackWidth = trackEnd - trackStart
                val centerY = size.height / 2f

                val railHeight = 5.dp.toPx()
                val railTop = centerY - railHeight / 2f
                val railCorner = CornerRadius(railHeight / 2f, railHeight / 2f)
                val maxRippleRadius = 9.dp.toPx()
                val rippleMinRadius = 3.dp.toPx()
                val rippleStroke = Stroke(width = 1.25.dp.toPx())
                val nodeRadius = 3.2.dp.toPx()
                val packetLength = 14.dp.toPx().coerceAtMost(trackWidth * 0.22f)
                val packetHeight = 7.dp.toPx()
                val packetGlowPad = 3.dp.toPx()
                val packetCorner = CornerRadius(packetHeight / 2f, packetHeight / 2f)
                val glowCorner = CornerRadius(
                    (packetHeight + packetGlowPad) / 2f,
                    (packetHeight + packetGlowPad) / 2f
                )
                val travelSpan = (trackWidth - packetLength).coerceAtLeast(1f)
                val cachedFillBrush = if (isDarkRail) {
                    null
                } else {
                    Brush.horizontalGradient(
                        colors = gradientColors,
                        startX = trackStart,
                        endX = trackStart + trackWidth
                    )
                }

                onDrawBehind {
                    val activePhase = if (isPausedOrStopped) 0.35f else streamPhase.floatValue
                    val streamAlpha = if (isPausedOrStopped) 0.45f else 1f

                    scale(scaleX = mirrorScaleX, scaleY = 1f, pivot = Offset(size.width / 2f, centerY)) {
                        // 1. Base conduit rail
                        drawRoundRect(
                            color = trackBgColor,
                            topLeft = Offset(trackStart, railTop),
                            size = Size(trackWidth, railHeight),
                            cornerRadius = railCorner
                        )

                        // 2. Real-time progress fill anchored from sender toward receiver
                        val clampedProgress = currentProgressState.value.coerceIn(0f, 1f)
                        if (clampedProgress > 0f) {
                            val fillWidth = (trackWidth * clampedProgress).coerceAtLeast(railHeight)
                            if (cachedFillBrush == null) {
                                drawRoundRect(
                                    color = primaryColor,
                                    topLeft = Offset(trackStart, railTop),
                                    size = Size(fillWidth, railHeight),
                                    cornerRadius = railCorner
                                )
                            } else {
                                drawRoundRect(
                                    brush = cachedFillBrush,
                                    topLeft = Offset(trackStart, railTop),
                                    size = Size(fillWidth, railHeight),
                                    cornerRadius = railCorner
                                )
                            }
                        }

                        // 3. Expanding source & target conduit ripples
                        if (!isPausedOrStopped) {
                            val sourceRippleProgress = activePhase
                            val targetRippleProgress = (activePhase + 0.5f) % 1f

                            drawCircle(
                                color = primaryColor.copy(alpha = (1f - sourceRippleProgress) * 0.42f * streamAlpha),
                                radius = rippleMinRadius + maxRippleRadius * sourceRippleProgress,
                                center = Offset(trackStart, centerY),
                                style = rippleStroke
                            )
                            drawCircle(
                                color = secondaryColor.copy(alpha = (1f - targetRippleProgress) * 0.36f * streamAlpha),
                                radius = rippleMinRadius + maxRippleRadius * targetRippleProgress,
                                center = Offset(trackEnd, centerY),
                                style = rippleStroke
                            )
                        }

                        // 4. Crisp conduit endpoint nodes
                        drawCircle(
                            color = primaryColor.copy(alpha = streamAlpha),
                            radius = nodeRadius,
                            center = Offset(trackStart, centerY)
                        )
                        drawCircle(
                            color = secondaryColor.copy(alpha = streamAlpha),
                            radius = nodeRadius,
                            center = Offset(trackEnd, centerY)
                        )

                        // 5. Multi-packet directional capsule stream
                        for (i in packetOffsets.indices) {
                            val t = (activePhase + packetOffsets[i]) % 1f
                            val envelope = sin(t * PI).toFloat().coerceIn(0f, 1f)
                            val alpha = (0.18f + 0.82f * envelope) * streamAlpha
                            val x = trackStart + t * travelSpan
                            val packetColor = packetColors[i]

                            // Soft outer packet glow
                            drawRoundRect(
                                color = packetColor.copy(alpha = alpha * 0.28f),
                                topLeft = Offset(x - packetGlowPad * 0.5f, centerY - (packetHeight + packetGlowPad) / 2f),
                                size = Size(packetLength + packetGlowPad, packetHeight + packetGlowPad),
                                cornerRadius = glowCorner
                            )
                            // Crisp packet core
                            drawRoundRect(
                                color = packetColor.copy(alpha = alpha),
                                topLeft = Offset(x, centerY - packetHeight / 2f),
                                size = Size(packetLength, packetHeight),
                                cornerRadius = packetCorner
                            )
                        }
                    }
                }
            }
    )
}

@Composable
private fun CompletedLottieBridge(
    successColor: Color,
    onSuccessColor: Color,
    playAnimation: Boolean
) {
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
            AnimatedCompletedCheckBadge(
                badgeColor = successColor,
                checkColor = onSuccessColor,
                playAnimation = playAnimation,
                modifier = Modifier.fillMaxSize()
            )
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
private fun AnimatedCompletedCheckBadge(
    badgeColor: Color,
    checkColor: Color,
    playAnimation: Boolean,
    modifier: Modifier = Modifier
) {
    val progress = remember(playAnimation) { Animatable(if (playAnimation) 0f else 1f) }
    LaunchedEffect(playAnimation) {
        if (playAnimation) {
            progress.snapTo(0f)
            progress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 520, easing = FastOutSlowInEasing)
            )
        } else {
            progress.snapTo(1f)
        }
    }

    val fullCheckPath = remember { Path() }
    val trimmedCheckPath = remember { Path() }
    val pathMeasure = remember { PathMeasure() }

    Canvas(modifier = modifier) {
        val t = progress.value.coerceIn(0f, 1f)
        val minDim = size.minDimension
        val center = Offset(size.width / 2f, size.height / 2f)

        // Subtle expanding completion halo
        if (t in 0.05f..0.95f) {
            val haloT = (t / 0.95f).coerceIn(0f, 1f)
            drawCircle(
                color = badgeColor.copy(alpha = (1f - haloT) * 0.45f),
                radius = minDim * (0.36f + 0.14f * haloT),
                center = center,
                style = Stroke(width = (minDim * 0.08f).coerceAtLeast(1.2f))
            )
        }

        // Badge disc with gentle pop curve
        val circleScale = when {
            !playAnimation -> 1f
            t < 0.55f -> 0.45f + (t / 0.55f) * 0.62f
            else -> 1.07f - ((t - 0.55f) / 0.45f) * 0.07f
        }.coerceIn(0f, 1.1f)
        drawCircle(
            color = badgeColor,
            radius = minDim * 0.40f * circleScale,
            center = center
        )

        // Progressive crisp checkmark stroke
        val checkT = if (playAnimation) ((t - 0.25f) / 0.75f).coerceIn(0f, 1f) else 1f
        if (checkT > 0f) {
            fullCheckPath.reset()
            fullCheckPath.moveTo(size.width * 0.30f, size.height * 0.52f)
            fullCheckPath.lineTo(size.width * 0.44f, size.height * 0.65f)
            fullCheckPath.lineTo(size.width * 0.71f, size.height * 0.37f)

            trimmedCheckPath.reset()
            pathMeasure.setPath(fullCheckPath, forceClosed = false)
            pathMeasure.getSegment(0f, pathMeasure.length * checkT, trimmedCheckPath, startWithMoveTo = true)

            drawPath(
                path = trimmedCheckPath,
                color = checkColor,
                style = Stroke(
                    width = (minDim * 0.11f).coerceAtLeast(1.8f),
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round
                )
            )
        }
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
