package com.example.shareflow.network.transfer

import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.test.core.app.ApplicationProvider
import com.example.MainActivity
import com.example.shareflow.core.common.DefaultDispatcherProvider
import com.example.shareflow.core.designsystem.theme.ShareFlowTheme
import com.example.shareflow.data.repository.SettingsRepositoryImpl
import com.example.shareflow.data.update.fcm.ShareFlowUpdateNotificationManager
import com.example.shareflow.domain.model.AppLanguage
import com.example.shareflow.domain.model.PeerDevice
import com.example.shareflow.domain.model.ThemeMode
import com.example.shareflow.domain.model.TransferDirection
import com.example.shareflow.domain.model.TransferItem
import com.example.shareflow.domain.model.TransferSession
import com.example.shareflow.domain.model.TransferState
import com.example.shareflow.navigation.ShareFlowRoutes
import com.example.shareflow.navigation.TransferKeepScreenOnEffect
import com.example.shareflow.ui.settings.GeneralDeviceSettingsCard
import java.io.File
import java.util.Locale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class TransferForegroundServiceAndKeepScreenOnTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val context: Context
        get() = ApplicationProvider.getApplicationContext()

    private fun samplePeer(name: String = "Pixel Peer") = PeerDevice(
        deviceId = "peer-device-1234",
        displayName = name
    )

    private fun sampleSession(
        sessionId: String = "session-1",
        direction: TransferDirection = TransferDirection.SENT,
        state: TransferState = TransferState.TRANSFERRING,
        items: List<TransferItem> = listOf(
            TransferItem(
                itemId = "item-1",
                sessionId = sessionId,
                fileName = "holiday_4k.mp4",
                fileSizeBytes = 100_000_000L,
                bytesTransferred = 50_000_000L,
                state = state
            )
        ),
        speedBytesPerSec: Long = 10_000_000L,
        etaSeconds: Long? = 5L
    ) = TransferSession(
        sessionId = sessionId,
        peer = samplePeer(),
        direction = direction,
        currentSpeedBytesPerSec = speedBytesPerSec,
        state = state,
        transferItems = items,
        estimatedRemainingSeconds = etaSeconds
    )

    @Test
    fun `buildSnapshot formats single-file sending, multi-file receiving, verifying, paused, and preparing states`() {
        val sending = sampleSession()
        val sendSnap = TransferNotificationBuilder.buildSnapshot(context, listOf(sending), Locale.US)
        assertEquals(50, sendSnap.progressPercent)
        assertFalse(sendSnap.indeterminate)
        assertEquals(1, sendSnap.activeSessionCount)
        assertTrue(sendSnap.title.contains("holiday_4k.mp4"))
        assertTrue(sendSnap.contentText.contains("50%"))

        val multiReceive = sampleSession(
            direction = TransferDirection.RECEIVED,
            items = listOf(
                TransferItem(
                    itemId = "i1",
                    sessionId = "s2",
                    fileName = "photo_1.jpg",
                    fileSizeBytes = 10_000L,
                    bytesTransferred = 10_000L,
                    state = TransferState.COMPLETED
                ),
                TransferItem(
                    itemId = "i2",
                    sessionId = "s2",
                    fileName = "photo_2.jpg",
                    fileSizeBytes = 10_000L,
                    bytesTransferred = 5_000L,
                    state = TransferState.TRANSFERRING
                )
            )
        )
        val multiSnap = TransferNotificationBuilder.buildSnapshot(context, listOf(multiReceive), Locale.US)
        assertEquals(75, multiSnap.progressPercent)
        assertFalse(multiSnap.indeterminate)
        assertTrue(multiSnap.title.contains("2 of 2"))
        assertTrue(multiSnap.title.contains("photo_2.jpg"))

        val verifyingSnap = TransferNotificationBuilder.buildSnapshot(
            context,
            listOf(sampleSession(state = TransferState.VERIFYING)),
            Locale.US
        )
        assertTrue(verifyingSnap.indeterminate)
        assertTrue(verifyingSnap.title.contains("holiday_4k.mp4"))

        val pausedSnap = TransferNotificationBuilder.buildSnapshot(
            context,
            listOf(sampleSession(state = TransferState.PAUSED, speedBytesPerSec = 0L, etaSeconds = null)),
            Locale.US
        )
        assertFalse(pausedSnap.indeterminate)
        assertTrue(pausedSnap.title.contains("holiday_4k.mp4"))

        val emptySnap = TransferNotificationBuilder.buildSnapshot(context, emptyList(), Locale.US)
        assertTrue(emptySnap.indeterminate)
        assertEquals(0, emptySnap.activeSessionCount)
    }

    @Test
    fun `buildProgressNotification configures persistent ongoing progress bar, deep-link tap, and cancel action`() {
        val snapshot = TransferNotificationBuilder.buildSnapshot(
            context,
            listOf(sampleSession()),
            Locale.US
        )
        val notification = TransferNotificationBuilder.buildProgressNotification(context, snapshot)

        assertEquals(TransferNotificationBuilder.CHANNEL_ID_PROGRESS, notification.channelId)
        assertTrue((notification.flags and Notification.FLAG_ONGOING_EVENT) != 0)
        assertEquals(50, notification.extras.getInt(Notification.EXTRA_PROGRESS))
        assertEquals(100, notification.extras.getInt(Notification.EXTRA_PROGRESS_MAX))
        assertFalse(notification.extras.getBoolean(Notification.EXTRA_PROGRESS_INDETERMINATE))

        // Verify notification channels were created cleanly with silent progress channel
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val progressChannel = nm.getNotificationChannel(TransferNotificationBuilder.CHANNEL_ID_PROGRESS)
        assertNotNull(progressChannel)
        assertEquals(NotificationManager.IMPORTANCE_LOW, progressChannel.importance)

        // Verify contentIntent targets MainActivity -> TRANSFER_PROGRESS
        assertNotNull(notification.contentIntent)
        val contentIntent = shadowOf(notification.contentIntent).savedIntent
        assertEquals(MainActivity::class.java.name, contentIntent.component?.className)
        assertEquals(TransferNotificationBuilder.ACTION_OPEN_TRANSFER_PROGRESS, contentIntent.action)
        assertEquals(
            ShareFlowRoutes.TRANSFER_PROGRESS,
            contentIntent.getStringExtra(ShareFlowUpdateNotificationManager.EXTRA_OPEN_ROUTE)
        )

        // Verify Cancel action targets TransferForegroundService with ACTION_CANCEL_ALL_TRANSFERS
        assertNotNull(notification.actions)
        assertEquals(1, notification.actions.size)
        val cancelIntent = shadowOf(notification.actions[0].actionIntent).savedIntent
        assertEquals(TransferForegroundService::class.java.name, cancelIntent.component?.className)
        assertEquals(TransferNotificationBuilder.ACTION_CANCEL_ALL_TRANSFERS, cancelIntent.action)
    }

    @Test
    fun `buildCompletionNotification configures auto-cancel status notification for sent, received, and failed transfers`() {
        val completedSent = TransferNotificationBuilder.buildCompletionNotification(
            context,
            sampleSession(direction = TransferDirection.SENT, state = TransferState.COMPLETED)
        )
        assertEquals(TransferNotificationBuilder.CHANNEL_ID_STATUS, completedSent.channelId)
        assertTrue((completedSent.flags and Notification.FLAG_AUTO_CANCEL) != 0)
        assertNotNull(completedSent.contentIntent)

        val failed = TransferNotificationBuilder.buildCompletionNotification(
            context,
            sampleSession(direction = TransferDirection.RECEIVED, state = TransferState.FAILED)
        )
        assertEquals(TransferNotificationBuilder.CHANNEL_ID_STATUS, failed.channelId)
        assertTrue((failed.flags and Notification.FLAG_AUTO_CANCEL) != 0)
    }

    @Test
    fun `TransferNotificationBuilder caches launcher large icon bitmap and reuses same instance across updates`() {
        TransferNotificationBuilder.clearLauncherLargeIconCacheForTest()
        val firstBitmap = TransferNotificationBuilder.getOrDecodeLauncherLargeIcon(context)
        val secondBitmap = TransferNotificationBuilder.getOrDecodeLauncherLargeIcon(context)

        assertNotNull(firstBitmap)
        assertFalse(firstBitmap!!.isRecycled)
        org.junit.Assert.assertSame(firstBitmap, secondBitmap)

        val snapshot = TransferNotificationBuilder.buildSnapshot(
            context,
            listOf(sampleSession()),
            Locale.US
        )
        val progressA = TransferNotificationBuilder.buildProgressNotification(context, snapshot)
        val progressB = TransferNotificationBuilder.buildProgressNotification(context, snapshot)
        val completion = TransferNotificationBuilder.buildCompletionNotification(
            context,
            sampleSession(direction = TransferDirection.SENT, state = TransferState.COMPLETED)
        )

        val iconA = progressA.getLargeIcon()
        val iconB = progressB.getLargeIcon()
        val iconDone = completion.getLargeIcon()

        assertNotNull(iconA)
        assertNotNull(iconB)
        assertNotNull(iconDone)
        assertFalse(firstBitmap.isRecycled)
    }

    @Test
    fun `MainActivity extractDeepLinkRoute resolves transfer progress action and explicit route extra`() {
        val actionIntent = Intent(TransferNotificationBuilder.ACTION_OPEN_TRANSFER_PROGRESS)
        assertEquals(ShareFlowRoutes.TRANSFER_PROGRESS, MainActivity.extractDeepLinkRoute(actionIntent))

        val extraIntent = Intent().apply {
            putExtra(ShareFlowUpdateNotificationManager.EXTRA_OPEN_ROUTE, ShareFlowRoutes.TRANSFER_PROGRESS)
        }
        assertEquals(ShareFlowRoutes.TRANSFER_PROGRESS, MainActivity.extractDeepLinkRoute(extraIntent))
    }

    @Test
    fun `SettingsRepositoryImpl persists keepScreenOnDuringTransfer and restores default true on reset`() = runBlocking {
        val storeFile = File(context.cacheDir, "keep_screen_on_test_${System.nanoTime()}.preferences_pb")
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        try {
            val dataStore = PreferenceDataStoreFactory.create(
                scope = scope,
                produceFile = { storeFile }
            )
            val repo = SettingsRepositoryImpl(
                dataStore = dataStore,
                dispatchers = DefaultDispatcherProvider()
            )

            assertTrue(repo.settings.first().keepScreenOnDuringTransfer)

            repo.updateKeepScreenOnDuringTransfer(false)
            assertFalse(repo.settings.first().keepScreenOnDuringTransfer)

            repo.updateKeepScreenOnDuringTransfer(true)
            assertTrue(repo.settings.first().keepScreenOnDuringTransfer)

            repo.updateKeepScreenOnDuringTransfer(false)
            assertFalse(repo.settings.first().keepScreenOnDuringTransfer)

            repo.resetToDefaults()
            assertTrue(repo.settings.first().keepScreenOnDuringTransfer)
        } finally {
            scope.cancel()
            storeFile.delete()
        }
    }

    @Test
    fun `TransferKeepScreenOnEffect toggles FLAG_KEEP_SCREEN_ON on window and cleans up on dispose`() {
        var keepAwake by mutableStateOf(false)
        var mounted by mutableStateOf(true)

        composeRule.setContent {
            if (mounted) {
                TransferKeepScreenOnEffect(keepScreenOn = keepAwake)
            }
        }
        composeRule.waitForIdle()

        val initialFlags = composeRule.activity.window.attributes.flags
        assertEquals(0, initialFlags and WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        keepAwake = true
        composeRule.waitForIdle()
        val activeFlags = composeRule.activity.window.attributes.flags
        assertTrue((activeFlags and WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) != 0)

        keepAwake = false
        composeRule.waitForIdle()
        val clearedFlags = composeRule.activity.window.attributes.flags
        assertEquals(0, clearedFlags and WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        // Enable again and verify disposal clears the flag cleanly
        keepAwake = true
        composeRule.waitForIdle()
        assertTrue((composeRule.activity.window.attributes.flags and WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) != 0)

        mounted = false
        composeRule.waitForIdle()
        assertEquals(0, composeRule.activity.window.attributes.flags and WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    @Test
    fun `GeneralDeviceSettingsCard displays keep screen on switch and dispatches toggle callback`() {
        var keepScreenOn by mutableStateOf(true)

        composeRule.setContent {
            ShareFlowTheme {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    GeneralDeviceSettingsCard(
                        appLanguage = AppLanguage.ENGLISH,
                        onAppLanguageSelected = {},
                        themeMode = ThemeMode.DARK,
                        onThemeModeSelected = {},
                        deviceNameDraft = "My Phone",
                        persistedDeviceName = "My Phone",
                        deviceNameError = false,
                        isSaving = false,
                        onDeviceNameDraftChange = {},
                        onSaveDeviceName = {},
                        keepScreenOnDuringTransfer = keepScreenOn,
                        onKeepScreenOnDuringTransferChanged = { keepScreenOn = it }
                    )
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("settings_keep_screen_on_row")
            .performScrollTo()
            .assertIsDisplayed()
        composeRule.onNodeWithTag("settings_keep_screen_on_switch")
            .performScrollTo()
            .assertIsDisplayed()
            .assertIsOn()
            .performClick()

        composeRule.waitForIdle()
        assertFalse(keepScreenOn)
    }
}
