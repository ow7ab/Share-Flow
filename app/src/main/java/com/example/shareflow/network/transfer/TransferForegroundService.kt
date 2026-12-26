package com.example.shareflow.network.transfer

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.ShareFlowApplication
import com.example.shareflow.core.common.ShareFlowFormatters
import com.example.shareflow.data.update.fcm.ShareFlowUpdateNotificationManager
import com.example.shareflow.domain.model.TransferDirection
import com.example.shareflow.domain.model.TransferSession
import com.example.shareflow.domain.model.TransferState
import com.example.shareflow.navigation.ShareFlowRoutes
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/**
 * Pure, testable summary snapshot rendered into the persistent foreground transfer notification.
 */
data class TransferNotificationSnapshot(
    val title: String,
    val contentText: String,
    val progressPercent: Int,
    val indeterminate: Boolean,
    val activeSessionCount: Int,
    val stateKey: String,
    val fileKey: String
)

/**
 * Builds Android 8–16 compliant persistent transfer progress notifications and completion summaries
 * with live progress bars, speed/ETA telemetry, deep-link tap navigation, and a Cancel action.
 */
object TransferNotificationBuilder {

    const val CHANNEL_ID_PROGRESS = "shareflow_transfer_progress_channel"
    const val CHANNEL_ID_STATUS = "shareflow_transfer_status_channel"
    const val FOREGROUND_NOTIFICATION_ID = 42019
    const val COMPLETION_NOTIFICATION_ID = 42020

    const val ACTION_START_OR_SYNC = "com.share.ow7ab.action.TRANSFER_FGS_START_OR_SYNC"
    const val ACTION_CANCEL_ALL_TRANSFERS = "com.share.ow7ab.action.TRANSFER_FGS_CANCEL_ALL"
    const val ACTION_OPEN_TRANSFER_PROGRESS = "OPEN_SHAREFLOW_TRANSFER_PROGRESS"

    fun ensureNotificationChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val appCtx = context.applicationContext ?: context
        val nm = appCtx.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return

        if (nm.getNotificationChannel(CHANNEL_ID_PROGRESS) == null) {
            val progressChannel = NotificationChannel(
                CHANNEL_ID_PROGRESS,
                appCtx.getString(R.string.transfer_notif_channel_progress_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = appCtx.getString(R.string.transfer_notif_channel_progress_desc)
                setShowBadge(false)
                enableLights(false)
                enableVibration(false)
                setSound(null, null)
            }
            nm.createNotificationChannel(progressChannel)
        }

        if (nm.getNotificationChannel(CHANNEL_ID_STATUS) == null) {
            val statusChannel = NotificationChannel(
                CHANNEL_ID_STATUS,
                appCtx.getString(R.string.transfer_notif_channel_status_name),
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = appCtx.getString(R.string.transfer_notif_channel_status_desc)
                setShowBadge(true)
            }
            nm.createNotificationChannel(statusChannel)
        }
    }

    fun canPostNotifications(context: Context): Boolean {
        val appCtx = context.applicationContext ?: context
        val hasRuntimePerm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                appCtx,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
        if (!hasRuntimePerm) return false
        return runCatching {
            NotificationManagerCompat.from(appCtx).areNotificationsEnabled()
        }.getOrDefault(true)
    }

    fun buildSnapshot(
        context: Context,
        activeSessions: List<TransferSession>,
        locale: Locale = Locale.getDefault()
    ): TransferNotificationSnapshot {
        val running = activeSessions.filter { it.state.isActive }
        if (running.isEmpty()) {
            return TransferNotificationSnapshot(
                title = context.getString(R.string.transfer_notif_title_preparing),
                contentText = context.getString(R.string.transfer_notif_body_preparing),
                progressPercent = 0,
                indeterminate = true,
                activeSessionCount = 0,
                stateKey = "PREPARING",
                fileKey = ""
            )
        }

        val primary = running.firstOrNull {
            it.state == TransferState.TRANSFERRING || it.state == TransferState.VERIFYING
        } ?: running.first()

        val totalBytes = running.sumOf { it.totalBytes.coerceAtLeast(0L) }
        val transferredBytes = running.sumOf { it.transferredBytes.coerceAtLeast(0L) }
        val totalFiles = running.sumOf { it.totalFileCount.coerceAtLeast(0) }.coerceAtLeast(1)
        val completedFiles = running.sumOf { it.completedFileCount.coerceAtLeast(0) }
        val currentFileIndex = (completedFiles + 1).coerceIn(1, totalFiles)
        val currentFileName = primary.activeItem?.fileName?.takeIf { it.isNotBlank() }
            ?: primary.peer.displayName

        val aggregateProgressFraction = if (totalBytes > 0L) {
            (transferredBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
        } else {
            primary.progressFraction
        }
        val progressPercent = (aggregateProgressFraction * 100f).toInt().coerceIn(0, 100)
        val aggregateSpeed = running.sumOf { it.currentSpeedBytesPerSec.coerceAtLeast(0L) }
        val etaSeconds = if (aggregateSpeed > 0L && totalBytes > transferredBytes) {
            ((totalBytes - transferredBytes) / aggregateSpeed).coerceAtLeast(1L)
        } else {
            primary.estimatedRemainingSeconds
        }

        val isSending = primary.direction == TransferDirection.SENT
        val indeterminate = primary.state == TransferState.PENDING ||
            primary.state == TransferState.CONNECTING ||
            primary.state == TransferState.WAITING_APPROVAL ||
            primary.state == TransferState.VERIFYING ||
            totalBytes <= 0L

        val title = when (primary.state) {
            TransferState.VERIFYING -> context.getString(
                R.string.transfer_notif_title_verifying,
                currentFileName
            )
            TransferState.PAUSED -> context.getString(
                R.string.transfer_notif_title_paused,
                currentFileName
            )
            TransferState.PENDING,
            TransferState.CONNECTING,
            TransferState.WAITING_APPROVAL -> context.getString(R.string.transfer_notif_title_preparing)
            else -> if (totalFiles > 1) {
                if (isSending) {
                    context.getString(
                        R.string.transfer_notif_title_sending_multi,
                        currentFileIndex,
                        totalFiles,
                        currentFileName
                    )
                } else {
                    context.getString(
                        R.string.transfer_notif_title_receiving_multi,
                        currentFileIndex,
                        totalFiles,
                        currentFileName
                    )
                }
            } else {
                if (isSending) {
                    context.getString(R.string.transfer_notif_title_sending, currentFileName)
                } else {
                    context.getString(R.string.transfer_notif_title_receiving, currentFileName)
                }
            }
        }

        val percentStr = ShareFlowFormatters.formatPercentage(aggregateProgressFraction, locale)
        val transferredStr = ShareFlowFormatters.formatBytes(transferredBytes, locale)
        val totalStr = ShareFlowFormatters.formatBytes(totalBytes, locale)

        val contentText = when {
            primary.state == TransferState.VERIFYING ->
                context.getString(R.string.transfer_notif_body_verifying)
            primary.state == TransferState.PENDING ||
                primary.state == TransferState.CONNECTING ||
                primary.state == TransferState.WAITING_APPROVAL ->
                context.getString(R.string.transfer_notif_body_preparing)
            aggregateSpeed > 0L && etaSeconds != null -> {
                val speedStr = ShareFlowFormatters.formatTransferSpeed(aggregateSpeed, locale)
                val etaStr = ShareFlowFormatters.formatRemainingTime(etaSeconds, locale)
                context.getString(
                    R.string.transfer_notif_body_progress_with_eta,
                    percentStr,
                    transferredStr,
                    totalStr,
                    speedStr,
                    etaStr
                )
            }
            aggregateSpeed > 0L -> {
                val speedStr = ShareFlowFormatters.formatTransferSpeed(aggregateSpeed, locale)
                context.getString(
                    R.string.transfer_notif_body_progress_with_speed,
                    percentStr,
                    transferredStr,
                    totalStr,
                    speedStr
                )
            }
            else -> context.getString(
                R.string.transfer_notif_body_progress_simple,
                percentStr,
                transferredStr,
                totalStr
            )
        }

        return TransferNotificationSnapshot(
            title = title,
            contentText = contentText,
            progressPercent = progressPercent,
            indeterminate = indeterminate,
            activeSessionCount = running.size,
            stateKey = "${primary.state.name}_${primary.direction.name}_${running.size}",
            fileKey = currentFileName
        )
    }

    fun buildOpenTransferProgressPendingIntent(context: Context): PendingIntent {
        val appCtx = context.applicationContext ?: context
        val intent = Intent(appCtx, MainActivity::class.java).apply {
            action = ACTION_OPEN_TRANSFER_PROGRESS
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_SINGLE_TOP or
                Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(ShareFlowUpdateNotificationManager.EXTRA_OPEN_ROUTE, ShareFlowRoutes.TRANSFER_PROGRESS)
        }
        return PendingIntent.getActivity(
            appCtx,
            FOREGROUND_NOTIFICATION_ID,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    fun buildCancelAllPendingIntent(context: Context): PendingIntent {
        val appCtx = context.applicationContext ?: context
        val cancelIntent = Intent(appCtx, TransferForegroundService::class.java).apply {
            action = ACTION_CANCEL_ALL_TRANSFERS
        }
        return PendingIntent.getService(
            appCtx,
            FOREGROUND_NOTIFICATION_ID + 1,
            cancelIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    @Volatile
    private var cachedLauncherLargeIcon: Bitmap? = null
    private val launcherIconLock = Any()

    internal fun getOrDecodeLauncherLargeIcon(context: Context): Bitmap? {
        cachedLauncherLargeIcon?.takeIf { !it.isRecycled }?.let { return it }
        synchronized(launcherIconLock) {
            cachedLauncherLargeIcon?.takeIf { !it.isRecycled }?.let { return it }
            val appCtx = context.applicationContext ?: context
            val decoded = runCatching {
                val opts = BitmapFactory.Options().apply {
                    inSampleSize = 8 // 1024x1024 nodpi -> compact crisp 128x128 notification largeIcon
                    inPreferredConfig = Bitmap.Config.ARGB_8888
                }
                BitmapFactory.decodeResource(
                    appCtx.resources,
                    R.drawable.ic_shareflow_foreground_art,
                    opts
                ) ?: BitmapFactory.decodeResource(appCtx.resources, R.mipmap.ic_launcher, opts)
            }.getOrNull()
            if (decoded != null && !decoded.isRecycled) {
                cachedLauncherLargeIcon = decoded
            }
            return decoded
        }
    }

    @androidx.annotation.VisibleForTesting
    internal fun clearLauncherLargeIconCacheForTest() {
        synchronized(launcherIconLock) {
            cachedLauncherLargeIcon = null
        }
    }

    fun buildProgressNotification(
        context: Context,
        snapshot: TransferNotificationSnapshot,
        ensureChannels: Boolean = true
    ): Notification {
        val appCtx = context.applicationContext ?: context
        if (ensureChannels) {
            ensureNotificationChannels(appCtx)
        }

        val largeIcon: Bitmap? = getOrDecodeLauncherLargeIcon(appCtx)

        return NotificationCompat.Builder(appCtx, CHANNEL_ID_PROGRESS)
            .setSmallIcon(R.drawable.ic_notification_transfer)
            .setColor(ContextCompat.getColor(appCtx, R.color.shareflow_brand_ruby))
            .setContentTitle(snapshot.title)
            .setContentText(snapshot.contentText)
            .setProgress(100, snapshot.progressPercent, snapshot.indeterminate)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setContentIntent(buildOpenTransferProgressPendingIntent(appCtx))
            .apply {
                if (largeIcon != null) {
                    setLargeIcon(largeIcon)
                }
            }
            .addAction(
                0,
                appCtx.getString(R.string.transfer_notif_action_cancel),
                buildCancelAllPendingIntent(appCtx)
            )
            .build()
    }

    fun buildCompletionNotification(
        context: Context,
        session: TransferSession
    ): Notification {
        val appCtx = context.applicationContext ?: context
        ensureNotificationChannels(appCtx)

        val isCompleted = session.state == TransferState.COMPLETED
        val title = when {
            isCompleted && session.direction == TransferDirection.SENT ->
                appCtx.getString(R.string.transfer_notif_done_title_sent)
            isCompleted ->
                appCtx.getString(R.string.transfer_notif_done_title_received)
            else ->
                appCtx.getString(R.string.transfer_notif_failed_title)
        }
        val body = if (isCompleted) {
            appCtx.getString(
                R.string.transfer_notif_done_body_format,
                session.totalFileCount.coerceAtLeast(1),
                session.peer.displayName
            )
        } else {
            appCtx.getString(
                R.string.transfer_notif_failed_body_format,
                session.peer.displayName
            )
        }

        val largeIcon: Bitmap? = getOrDecodeLauncherLargeIcon(appCtx)

        return NotificationCompat.Builder(appCtx, CHANNEL_ID_STATUS)
            .setSmallIcon(R.drawable.ic_notification_transfer)
            .setColor(ContextCompat.getColor(appCtx, R.color.shareflow_brand_ruby))
            .setContentTitle(title)
            .setContentText(body)
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setContentIntent(buildOpenTransferProgressPendingIntent(appCtx))
            .apply {
                if (largeIcon != null) {
                    setLargeIcon(largeIcon)
                }
            }
            .build()
    }
}

/**
 * Google Play-compliant Foreground Service (`foregroundServiceType="dataSync"`) keeping
 * ShareFlow's encrypted peer-to-peer file transfers visible with a real-time progress bar
 * when the user leaves the app, and stopping cleanly as soon as transfers finish or cancel.
 */
class TransferForegroundService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var observerJob: Job? = null
    private var isInForeground = false
    private var lastNotifyEpochMs = 0L
    private var lastSnapshotKey: String? = null
    private var lastNotifiedPercent = -1
    private val trackedActiveSessionIds: MutableSet<String> = ConcurrentHashMap.newKeySet()

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        TransferNotificationBuilder.ensureNotificationChannels(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action ?: TransferNotificationBuilder.ACTION_START_OR_SYNC
        val app = application as? ShareFlowApplication
        if (app == null) {
            stopSelfSafely()
            return START_NOT_STICKY
        }

        if (action == TransferNotificationBuilder.ACTION_CANCEL_ALL_TRANSFERS) {
            handleCancelAllAction(app)
            return START_NOT_STICKY
        }

        val transferManager = app.container.transferManager
        val initialActive = transferManager.activeSessions.value.filter { it.state.isActive }
        val initialSnapshot = TransferNotificationBuilder.buildSnapshot(this, initialActive)
        promoteToForeground(initialSnapshot)

        if (initialActive.isEmpty()) {
            stopSelfSafely()
            return START_NOT_STICKY
        }

        trackedActiveSessionIds.addAll(initialActive.map { it.sessionId })
        ensureObserverRunning(app)
        return START_NOT_STICKY
    }

    private fun handleCancelAllAction(app: ShareFlowApplication) {
        val transferManager = app.container.transferManager
        val currentActive = transferManager.activeSessions.value.filter { it.state.isActive }
        if (!isInForeground) {
            promoteToForeground(TransferNotificationBuilder.buildSnapshot(this, currentActive))
        }
        serviceScope.launch {
            currentActive.forEach { session ->
                runCatching { transferManager.cancelTransfer(session.sessionId) }
                    .onFailure { if (it is CancellationException) throw it }
            }
            trackedActiveSessionIds.clear()
            stopSelfSafely()
        }
    }

    private fun ensureObserverRunning(app: ShareFlowApplication) {
        if (observerJob?.isActive == true) return
        observerJob = serviceScope.launch {
            app.container.transferManager.allSessions.collectLatest { allSessions ->
                val active = allSessions.filter { it.state.isActive }
                if (active.isEmpty()) {
                    maybePostBackgroundCompletionSummary(app, allSessions)
                    trackedActiveSessionIds.clear()
                    stopSelfSafely()
                    return@collectLatest
                }

                trackedActiveSessionIds.addAll(active.map { it.sessionId })
                if (isInForeground && shouldSkipSnapshotFormatting(active)) {
                    return@collectLatest
                }
                val snapshot = TransferNotificationBuilder.buildSnapshot(this@TransferForegroundService, active)
                updateNotificationThrottled(snapshot)
            }
        }
    }

    private fun shouldSkipSnapshotFormatting(active: List<TransferSession>): Boolean {
        val elapsed = System.currentTimeMillis() - lastNotifyEpochMs
        if (elapsed >= MIN_NOTIFICATION_UPDATE_INTERVAL_MS) return false
        val primary = active.firstOrNull { it.state == TransferState.TRANSFERRING || it.state == TransferState.VERIFYING }
            ?: active.firstOrNull()
            ?: return false
        val currentFileName = primary.activeItem?.fileName?.takeIf { it.isNotBlank() }
            ?: primary.peer.displayName
        val quickStateKey = "${primary.state.name}_${primary.direction.name}_${active.size}|$currentFileName"
        val totalBytes = active.sumOf { it.totalBytes.coerceAtLeast(0L) }
        val transferredBytes = active.sumOf { it.transferredBytes.coerceAtLeast(0L) }
        val quickPercent = if (totalBytes > 0L) {
            ((transferredBytes * 100L) / totalBytes).toInt().coerceIn(0, 100)
        } else {
            -1
        }
        return quickStateKey == lastSnapshotKey && quickPercent != 100
    }

    private fun promoteToForeground(snapshot: TransferNotificationSnapshot) {
        val notification = TransferNotificationBuilder.buildProgressNotification(this, snapshot)
        val promoted = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ServiceCompat.startForeground(
                    this,
                    TransferNotificationBuilder.FOREGROUND_NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
                )
            } else {
                startForeground(TransferNotificationBuilder.FOREGROUND_NOTIFICATION_ID, notification)
            }
            true
        }.getOrDefault(false)

        if (promoted) {
            isInForeground = true
            lastNotifyEpochMs = System.currentTimeMillis()
            lastSnapshotKey = "${snapshot.stateKey}|${snapshot.fileKey}"
            lastNotifiedPercent = snapshot.progressPercent
        }
    }

    private fun updateNotificationThrottled(snapshot: TransferNotificationSnapshot) {
        val now = System.currentTimeMillis()
        val key = "${snapshot.stateKey}|${snapshot.fileKey}"
        val stateOrFileChanged = key != lastSnapshotKey
        val reachedBoundary = (snapshot.progressPercent == 100 && lastNotifiedPercent != 100)
        val intervalElapsed = (now - lastNotifyEpochMs) >= MIN_NOTIFICATION_UPDATE_INTERVAL_MS
        val meaningfulProgressDelta = snapshot.progressPercent != lastNotifiedPercent || snapshot.indeterminate

        if (!isInForeground) {
            promoteToForeground(snapshot)
            return
        }
        if (!stateOrFileChanged && !reachedBoundary && (!intervalElapsed || !meaningfulProgressDelta)) {
            return
        }

        lastNotifyEpochMs = now
        lastSnapshotKey = key
        lastNotifiedPercent = snapshot.progressPercent

        val notification = TransferNotificationBuilder.buildProgressNotification(
            context = this,
            snapshot = snapshot,
            ensureChannels = false
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            androidx.core.content.ContextCompat.checkSelfPermission(
                this,
                android.Manifest.permission.POST_NOTIFICATIONS
            ) != android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        runCatching {
            NotificationManagerCompat.from(this).notify(
                TransferNotificationBuilder.FOREGROUND_NOTIFICATION_ID,
                notification
            )
        }
    }

    private fun maybePostBackgroundCompletionSummary(
        app: ShareFlowApplication,
        allSessions: List<TransferSession>
    ) {
        if (trackedActiveSessionIds.isEmpty()) return
        if (app.container.appForegroundTracker.isInForeground) return
        if (!TransferNotificationBuilder.canPostNotifications(this)) return

        val finishedSession = allSessions.firstOrNull { session ->
            session.sessionId in trackedActiveSessionIds &&
                (session.state == TransferState.COMPLETED || session.state == TransferState.FAILED)
        } ?: return

        val completionNotification = TransferNotificationBuilder.buildCompletionNotification(
            context = this,
            session = finishedSession
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            androidx.core.content.ContextCompat.checkSelfPermission(
                this,
                android.Manifest.permission.POST_NOTIFICATIONS
            ) != android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        runCatching {
            NotificationManagerCompat.from(this).notify(
                TransferNotificationBuilder.COMPLETION_NOTIFICATION_ID,
                completionNotification
            )
        }
    }

    private fun stopSelfSafely() {
        observerJob?.cancel()
        observerJob = null
        if (isInForeground) {
            runCatching {
                ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
            }
            isInForeground = false
        }
        runCatching { stopSelf() }
    }

    override fun onDestroy() {
        observerJob?.cancel()
        serviceScope.cancel()
        isInForeground = false
        super.onDestroy()
    }

    companion object {
        internal const val MIN_NOTIFICATION_UPDATE_INTERVAL_MS = 450L

        /**
         * Starts or synchronizes [TransferForegroundService] safely across API 24–36.
         * Handles Android 12+ background FGS launch restrictions gracefully without crashing.
         */
        fun startOrSync(context: Context): Boolean {
            val appCtx = context.applicationContext ?: context
            val intent = Intent(appCtx, TransferForegroundService::class.java).apply {
                action = TransferNotificationBuilder.ACTION_START_OR_SYNC
            }
            return runCatching {
                ContextCompat.startForegroundService(appCtx, intent)
                true
            }.getOrDefault(false)
        }

        fun stop(context: Context) {
            val appCtx = context.applicationContext ?: context
            runCatching {
                appCtx.stopService(Intent(appCtx, TransferForegroundService::class.java))
            }
        }
    }
}
