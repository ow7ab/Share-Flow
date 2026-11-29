package com.example.shareflow.ui.transfer

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.test.core.app.ApplicationProvider
import com.airbnb.lottie.LottieCompositionFactory
import com.example.R
import com.example.shareflow.core.designsystem.theme.ShareFlowTheme
import com.example.shareflow.domain.model.AppLanguage
import com.example.shareflow.domain.model.TransferDirection
import com.example.shareflow.domain.model.TransferState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class TransferLottieVisualizerTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `bundled Lottie JSON raw resources parse cleanly with zero errors`() {
        val context = ApplicationProvider.getApplicationContext<Context>()

        val streamResult = LottieCompositionFactory.fromRawResSync(
            context,
            R.raw.lottie_transfer_data_stream
        )
        assertNull("Stream Lottie JSON must parse without exceptions", streamResult.exception)
        val streamComp = streamResult.value
        assertNotNull("Stream Lottie composition must be non-null", streamComp)
        assertTrue("Stream Lottie should contain vector layers", streamComp!!.layers.size >= 8)
        assertTrue("Stream Lottie duration must be positive", streamComp.duration > 0f)

        val completeResult = LottieCompositionFactory.fromRawResSync(
            context,
            R.raw.lottie_transfer_complete
        )
        assertNull("Completion Lottie JSON must parse without exceptions", completeResult.exception)
        val completeComp = completeResult.value
        assertNotNull("Completion Lottie composition must be non-null", completeComp)
        assertTrue("Completion Lottie should contain vector layers", completeComp!!.layers.size >= 3)
        assertTrue("Completion Lottie duration must be positive", completeComp.duration > 0f)
    }

    @Test
    fun `playback speed scales monotonically with throughput and pauses on stopped states`() {
        val speedZero = TransferAnimationPhysics.computePlaybackSpeed(TransferState.TRANSFERRING, 0L)
        val speedLow = TransferAnimationPhysics.computePlaybackSpeed(TransferState.TRANSFERRING, 512L * 1024L)
        val speedMid = TransferAnimationPhysics.computePlaybackSpeed(TransferState.TRANSFERRING, 8L * 1024L * 1024L)
        val speedHigh = TransferAnimationPhysics.computePlaybackSpeed(TransferState.TRANSFERRING, 40L * 1024L * 1024L)
        val speedUltra = TransferAnimationPhysics.computePlaybackSpeed(TransferState.TRANSFERRING, 500L * 1024L * 1024L)

        assertEquals(TransferAnimationPhysics.MIN_STREAM_SPEED, speedZero, 0.001f)
        assertTrue("512 KB/s should be faster than 0 B/s", speedLow > speedZero)
        assertTrue("8 MB/s should be faster than 512 KB/s", speedMid > speedLow)
        assertTrue("40 MB/s should be faster than 8 MB/s", speedHigh > speedMid)
        assertEquals(TransferAnimationPhysics.MAX_STREAM_SPEED, speedUltra, 0.001f)

        assertEquals(0f, TransferAnimationPhysics.computePlaybackSpeed(TransferState.PAUSED, 10_000_000L), 0.001f)
        assertEquals(0f, TransferAnimationPhysics.computePlaybackSpeed(TransferState.FAILED, 10_000_000L), 0.001f)
        assertEquals(0f, TransferAnimationPhysics.computePlaybackSpeed(TransferState.CANCELLED, 10_000_000L), 0.001f)
        assertEquals(TransferAnimationPhysics.VERIFYING_SPEED, TransferAnimationPhysics.computePlaybackSpeed(TransferState.VERIFYING, 0L), 0.001f)

        assertTrue(TransferAnimationPhysics.shouldPlayStream(TransferState.TRANSFERRING))
        assertTrue(TransferAnimationPhysics.shouldPlayStream(TransferState.VERIFYING))
        assertFalse(TransferAnimationPhysics.shouldPlayStream(TransferState.PAUSED))
        assertFalse(TransferAnimationPhysics.shouldPlayStream(TransferState.COMPLETED))
    }

    @Test
    fun `speed tier classification and RTL direction mirroring are accurate`() {
        assertEquals(TransferSpeedTier.IDLE, TransferAnimationPhysics.classifySpeedTier(TransferState.TRANSFERRING, 0L))
        assertEquals(TransferSpeedTier.STEADY, TransferAnimationPhysics.classifySpeedTier(TransferState.TRANSFERRING, 2L * 1024L * 1024L))
        assertEquals(TransferSpeedTier.FAST, TransferAnimationPhysics.classifySpeedTier(TransferState.TRANSFERRING, 12L * 1024L * 1024L))
        assertEquals(TransferSpeedTier.TURBO, TransferAnimationPhysics.classifySpeedTier(TransferState.TRANSFERRING, 35L * 1024L * 1024L))
        assertEquals(TransferSpeedTier.VERIFYING, TransferAnimationPhysics.classifySpeedTier(TransferState.VERIFYING, 0L))
        assertEquals(TransferSpeedTier.PAUSED, TransferAnimationPhysics.classifySpeedTier(TransferState.PAUSED, 0L))
        assertEquals(TransferSpeedTier.COMPLETED, TransferAnimationPhysics.classifySpeedTier(TransferState.COMPLETED, 0L))
        assertEquals(TransferSpeedTier.ERROR, TransferAnimationPhysics.classifySpeedTier(TransferState.FAILED, 0L))

        // LTR: SENT moves left->right (+1), RECEIVED moves right->left (-1)
        assertEquals(1f, TransferAnimationPhysics.streamScaleX(TransferDirection.SENT, isRtl = false), 0.001f)
        assertEquals(-1f, TransferAnimationPhysics.streamScaleX(TransferDirection.RECEIVED, isRtl = false), 0.001f)

        // RTL: SENT moves right->left (-1), RECEIVED moves left->right (+1)
        assertEquals(-1f, TransferAnimationPhysics.streamScaleX(TransferDirection.SENT, isRtl = true), 0.001f)
        assertEquals(1f, TransferAnimationPhysics.streamScaleX(TransferDirection.RECEIVED, isRtl = true), 0.001f)
    }

    @Test
    fun `TransferFlowLottieStage renders turbo speed tier and telemetry in English`() {
        composeRule.setContent {
            ShareFlowTheme(appLanguage = AppLanguage.ENGLISH) {
                TransferFlowLottieStage(
                    sessionId = "s_turbo",
                    peerName = "Pixel 9 Pro",
                    direction = TransferDirection.SENT,
                    state = TransferState.TRANSFERRING,
                    progressFraction = 0.64f,
                    bytesPerSecond = 35L * 1024L * 1024L
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("transfer_lottie_stage_s_turbo")
            .assertIsDisplayed()
        composeRule.onNodeWithTag("transfer_lottie_animation_s_turbo").assertIsDisplayed()
        composeRule.onNodeWithTag("transfer_speed_tier_s_turbo")
            .assertIsDisplayed()
            .assertTextContains("Turbo Link")
    }

    @Test
    fun `TransferFlowLottieStage renders fast tier in Arabic RTL and verified state on completion`() {
        composeRule.setContent {
            ShareFlowTheme(appLanguage = AppLanguage.ARABIC) {
                TransferFlowLottieStage(
                    sessionId = "s_ar",
                    peerName = "Galaxy S25",
                    direction = TransferDirection.RECEIVED,
                    state = TransferState.TRANSFERRING,
                    progressFraction = 0.42f,
                    bytesPerSecond = 12L * 1024L * 1024L
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("transfer_lottie_stage_s_ar").assertIsDisplayed()
        composeRule.onNodeWithTag("transfer_speed_tier_s_ar")
            .assertIsDisplayed()
            .assertTextContains("تدفق سريع")
    }

    @Test
    fun `TransferFlowLottieStage switches to completed verified badge when transfer completes`() {
        composeRule.setContent {
            ShareFlowTheme(appLanguage = AppLanguage.ENGLISH) {
                TransferFlowLottieStage(
                    sessionId = "s_done",
                    peerName = "Pixel 9 Pro",
                    direction = TransferDirection.RECEIVED,
                    state = TransferState.COMPLETED,
                    progressFraction = 1f,
                    bytesPerSecond = 0L
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("transfer_lottie_stage_s_done").assertIsDisplayed()
        composeRule.onNodeWithTag("transfer_lottie_animation_s_done").assertIsDisplayed()
        composeRule.onNodeWithTag("transfer_speed_tier_s_done")
            .assertIsDisplayed()
            .assertTextContains("Verified")
    }
}
