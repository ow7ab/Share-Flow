package com.example.shareflow.data.apps

import com.example.shareflow.domain.model.LogicalTransferType
import com.example.shareflow.domain.model.TransferComponentRecord
import com.example.shareflow.domain.model.TransferDirection
import com.example.shareflow.domain.model.TransferFileType
import com.example.shareflow.domain.model.TransferItem
import com.example.shareflow.domain.model.TransferRecord
import com.example.shareflow.domain.model.TransferSession
import com.example.shareflow.domain.model.TransferState
import com.example.shareflow.domain.model.TransferStatus
import com.example.shareflow.ui.common.TransferDisplayPresentation

/**
 * Pure, deterministic logical transfer aggregator that maps physical [TransferItem]s (including
 * multi-part Split APK bundles) and legacy pre-v5 flat [TransferRecord]s into unified parent-child
 * logical transfers without mutating or merging underlying APK files.
 */
object LogicalTransferGrouper {

    /**
     * Returns the stable logical group key for an item when it belongs to an application bundle
     * (either via explicit [TransferItem.logicalGroupId] or a legacy `*_split_apk` folder path),
     * or `null` for ordinary standalone files.
     */
    fun resolveLogicalGroupKey(item: TransferItem): String? {
        if (!item.logicalGroupId.isNullOrBlank()) return item.logicalGroupId
        val folder = item.relativePath.trim().trim('/').substringBefore('/')
        if (folder.endsWith("_split_apk", ignoreCase = true)) {
            return "legacy_folder_${folder.lowercase()}"
        }
        return null
    }

    /**
     * Stable parent `transfer_history.id` for a logical application group within a session.
     * Prevents duplicate history cards when multiple split APK components complete in sequence.
     */
    fun parentHistoryId(sessionId: String, logicalGroupKey: String): String =
        "grp_${sessionId}_${logicalGroupKey}"

    /**
     * Identifies internal bundle manifest JSON files (`shareflow_app_manifest.json` or
     * `shareflow_apk_bundle.json`) that must still be verified on disk for Split APK installation
     * but should NEVER surface as standalone user-facing transfer cards.
     */
    fun isInternalBundleManifest(fileName: String): Boolean =
        TransferDisplayPresentation.isHiddenInternalArtifact(fileName)

    /**
     * Builds the authoritative parent [TransferRecord] and its child [TransferComponentRecord]s
     * for a logical group inside [session].
     *
     * CRITICAL INTEGRITY RULE:
     * The parent record is NEVER marked [TransferStatus.COMPLETED_VERIFIED] until ALL required
     * items in the logical group (base APK + every split APK + manifest if present) have reached
     * [TransferState.COMPLETED] with non-blank verified SHA-256 checksums.
     */
    fun buildLogicalGroupHistoryRecord(
        session: TransferSession,
        groupKey: String,
        groupItems: List<TransferItem>,
        nowEpochMillis: Long
    ): Pair<TransferRecord, List<TransferComponentRecord>> {
        val parentId = parentHistoryId(session.sessionId, groupKey)
        val apkItems = groupItems.filterNot { isInternalBundleManifest(it.fileName) }
            .ifEmpty { groupItems }
        val baseItem = apkItems.firstOrNull { it.isBaseApk }
            ?: apkItems.firstOrNull { it.fileName.equals("base.apk", ignoreCase = true) }
            ?: apkItems.first()

        val declaredCount = apkItems.maxOfOrNull { it.expectedComponentCount }
            ?.coerceAtLeast(apkItems.size)
            ?: apkItems.size
        val verifiedApkCount = apkItems.count {
            it.state == TransferState.COMPLETED && !it.verifiedSha256.isNullOrBlank()
        }
        val allGroupItemsVerified = groupItems.all {
            it.state == TransferState.COMPLETED && !it.verifiedSha256.isNullOrBlank()
        } && verifiedApkCount >= declaredCount

        val aggregatedStatus = when {
            allGroupItemsVerified -> TransferStatus.COMPLETED_VERIFIED
            groupItems.any { it.state == TransferState.FAILED } -> TransferStatus.FAILED
            groupItems.any { it.state == TransferState.CANCELLED } -> TransferStatus.CANCELLED
            groupItems.any { it.state == TransferState.VERIFYING } -> TransferStatus.VERIFYING
            groupItems.any { it.state == TransferState.TRANSFERRING || it.state == TransferState.PAUSED } ->
                TransferStatus.IN_PROGRESS
            else -> TransferStatus.QUEUED
        }

        val totalSizeBytes = apkItems.sumOf { it.fileSizeBytes.coerceAtLeast(0L) }
        val transferredBytes = apkItems.sumOf { item ->
            if (item.state == TransferState.COMPLETED) item.fileSizeBytes else item.bytesTransferred.coerceAtLeast(0L)
        }
        val resolvedAppName = baseItem.appName?.takeIf { it.isNotBlank() }
            ?: TransferDisplayPresentation.cleanAppDisplayName(baseItem.fileName, baseItem.relativePath)

        val startedAt = groupItems.minOfOrNull {
            it.startedAtEpochMillis.takeIf { ts -> ts > 0L } ?: session.createdAtEpochMillis
        } ?: session.createdAtEpochMillis
        val completedAt = if (allGroupItemsVerified) {
            groupItems.mapNotNull { it.completedAtEpochMillis }.maxOrNull() ?: nowEpochMillis
        } else {
            null
        }
        val durationMs = ((completedAt ?: nowEpochMillis) - startedAt).coerceAtLeast(1L)
        val avgSpeed = if (transferredBytes > 0L) {
            (transferredBytes * 1000L) / durationMs
        } else {
            null
        }

        val childComponents = apkItems.map { item ->
            val compVerified = item.state == TransferState.COMPLETED && !item.verifiedSha256.isNullOrBlank()
            val compUri = if (session.direction == TransferDirection.RECEIVED) {
                item.destinationUri ?: item.sourceUri
            } else {
                item.sourceUri ?: item.destinationUri
            }
            TransferComponentRecord(
                componentId = item.itemId,
                parentTransferId = parentId,
                sessionId = session.sessionId,
                fileName = item.fileName,
                relativePath = item.relativePath,
                fileSizeBytes = item.fileSizeBytes,
                bytesTransferred = if (item.state == TransferState.COMPLETED) item.fileSizeBytes else item.bytesTransferred,
                sha256Checksum = item.verifiedSha256 ?: item.expectedSha256.takeIf { it.isNotBlank() },
                isChecksumVerified = compVerified,
                isBaseApk = item.isBaseApk || item.fileName.equals("base.apk", ignoreCase = true),
                splitName = item.splitName ?: ApkMetadataExtractor.inferSplitNameFromFileName(item.fileName),
                localUri = compUri,
                status = item.state.toHistoryStatus()
            )
        }

        val baseLocalUri = if (session.direction == TransferDirection.RECEIVED) {
            baseItem.destinationUri ?: baseItem.sourceUri
        } else {
            baseItem.sourceUri ?: baseItem.destinationUri
        }

        val parentRecord = TransferRecord(
            id = parentId,
            sessionId = session.sessionId,
            fileName = resolvedAppName,
            mimeType = "application/vnd.android.package-archive",
            fileType = TransferFileType.APK,
            fileSizeBytes = totalSizeBytes,
            bytesTransferred = transferredBytes,
            direction = session.direction,
            status = aggregatedStatus,
            peerDeviceId = session.peer.deviceId,
            peerDeviceName = session.peer.displayName,
            localUri = baseLocalUri,
            sha256Checksum = baseItem.verifiedSha256 ?: baseItem.expectedSha256.takeIf { it.isNotBlank() },
            isChecksumVerified = allGroupItemsVerified,
            startedAtEpochMillis = startedAt,
            completedAtEpochMillis = completedAt,
            logicalTransferType = LogicalTransferType.APPLICATION_PACKAGE,
            logicalGroupId = groupKey,
            packageName = baseItem.packageName,
            appName = resolvedAppName,
            versionName = baseItem.versionName,
            versionCode = baseItem.versionCode,
            componentCount = declaredCount,
            completedComponentCount = verifiedApkCount,
            iconCachePath = baseItem.iconCachePath,
            averageSpeedBytesPerSec = avgSpeed,
            components = childComponents
        )

        return parentRecord to childComponents
    }

    /**
     * Consolidates any legacy pre-v5 flat history records (where each split APK + manifest was
     * persisted as a separate row in `transfer_history`) into unified logical parent records at
     * read time while leaving already-unified v5 records untouched.
     */
    fun unifyHistoryRecordsForDisplay(records: List<TransferRecord>): List<TransferRecord> {
        if (records.isEmpty()) return emptyList()

        val result = mutableListOf<TransferRecord>()
        val legacySplitBuckets = linkedMapOf<String, MutableList<TransferRecord>>()
        val orderedPlaceholders = mutableListOf<Pair<String?, TransferRecord?>>()

        for (record in records) {
            // Strip standalone internal manifest JSON records from legacy v4 history
            val leafName = record.fileName.substringAfterLast('/')
            if (isInternalBundleManifest(leafName)) continue

            // Already-unified v5 parent record (with or without child components)
            if (record.logicalTransferType == LogicalTransferType.APPLICATION_PACKAGE &&
                record.id.startsWith("grp_")
            ) {
                orderedPlaceholders.add(null to record)
                continue
            }

            val legacyFolder = extractLegacySplitFolder(record)
            if (legacyFolder != null) {
                val bucketKey = "${record.sessionId}|${record.direction.name}|$legacyFolder"
                if (bucketKey !in legacySplitBuckets) {
                    legacySplitBuckets[bucketKey] = mutableListOf()
                    orderedPlaceholders.add(bucketKey to null)
                }
                legacySplitBuckets[bucketKey]?.add(record)
            } else {
                orderedPlaceholders.add(null to record)
            }
        }

        for ((bucketKey, singleRecord) in orderedPlaceholders) {
            if (bucketKey != null) {
                val parts = legacySplitBuckets[bucketKey].orEmpty()
                if (parts.isEmpty()) continue
                val basePart = parts.firstOrNull {
                    it.fileName.substringAfterLast('/').equals("base.apk", ignoreCase = true)
                } ?: parts.first()
                val folderName = extractLegacySplitFolder(basePart).orEmpty()
                val cleanName = basePart.appName?.takeIf { it.isNotBlank() }
                    ?: TransferDisplayPresentation.cleanAppDisplayName(basePart.fileName, folderName)
                val allVerified = parts.all {
                    it.status == TransferStatus.COMPLETED_VERIFIED && it.isChecksumVerified
                }
                val combinedStatus = when {
                    allVerified -> TransferStatus.COMPLETED_VERIFIED
                    parts.any { it.status == TransferStatus.FAILED } -> TransferStatus.FAILED
                    parts.any { it.status == TransferStatus.CANCELLED } -> TransferStatus.CANCELLED
                    parts.any { it.status == TransferStatus.VERIFYING } -> TransferStatus.VERIFYING
                    parts.any { it.status == TransferStatus.IN_PROGRESS } -> TransferStatus.IN_PROGRESS
                    else -> TransferStatus.QUEUED
                }
                val parentId = basePart.id
                val components = parts.map { part ->
                    val name = part.fileName.substringAfterLast('/')
                    TransferComponentRecord(
                        componentId = part.id,
                        parentTransferId = parentId,
                        sessionId = part.sessionId,
                        fileName = name,
                        relativePath = folderName,
                        fileSizeBytes = part.fileSizeBytes,
                        bytesTransferred = part.bytesTransferred,
                        sha256Checksum = part.sha256Checksum,
                        isChecksumVerified = part.isChecksumVerified,
                        isBaseApk = name.equals("base.apk", ignoreCase = true),
                        splitName = ApkMetadataExtractor.inferSplitNameFromFileName(name),
                        localUri = part.localUri,
                        status = part.status
                    )
                }
                result.add(
                    basePart.copy(
                        fileName = cleanName,
                        fileSizeBytes = parts.sumOf { it.fileSizeBytes.coerceAtLeast(0L) },
                        bytesTransferred = parts.sumOf { it.bytesTransferred.coerceAtLeast(0L) },
                        status = combinedStatus,
                        isChecksumVerified = allVerified,
                        startedAtEpochMillis = parts.minOf { it.startedAtEpochMillis },
                        completedAtEpochMillis = if (allVerified) parts.mapNotNull { it.completedAtEpochMillis }.maxOrNull() else null,
                        logicalTransferType = LogicalTransferType.APPLICATION_PACKAGE,
                        logicalGroupId = basePart.logicalGroupId ?: "legacy_folder_${folderName.lowercase()}",
                        appName = cleanName,
                        componentCount = components.size,
                        completedComponentCount = components.count { it.isChecksumVerified && it.status == TransferStatus.COMPLETED_VERIFIED },
                        components = components
                    )
                )
            } else if (singleRecord != null) {
                result.add(singleRecord)
            }
        }

        return result
    }

    private fun extractLegacySplitFolder(record: TransferRecord): String? {
        val slashIndex = record.fileName.indexOf('/')
        if (slashIndex <= 0) return null
        val folder = record.fileName.substring(0, slashIndex)
        return folder.takeIf { it.endsWith("_split_apk", ignoreCase = true) }
    }
}
