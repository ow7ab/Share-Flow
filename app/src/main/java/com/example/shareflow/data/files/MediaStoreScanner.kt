package com.example.shareflow.data.files

import android.content.ContentResolver
import android.content.ContentUris
import android.content.Context
import android.database.ContentObserver
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.webkit.MimeTypeMap
import com.example.shareflow.core.common.AppError
import com.example.shareflow.core.common.AppResult
import com.example.shareflow.core.common.Clock
import com.example.shareflow.core.common.SafDocumentInspector
import com.example.shareflow.core.common.SystemClock
import com.example.shareflow.data.local.database.dao.IndexedFileDao
import com.example.shareflow.data.local.database.dao.StorageIndexMetadataDao
import com.example.shareflow.data.local.database.entity.IndexedFileEntity
import com.example.shareflow.data.local.database.entity.StorageIndexMetadataEntity
import com.example.shareflow.domain.model.FileCapabilities
import com.example.shareflow.domain.model.FileSource
import com.example.shareflow.domain.model.LocalFileEntry
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.withContext

/**
 * Result summary of a single persistent MediaStore synchronization pass.
 */
data class MediaStoreSyncOutcome(
    val addedOrUpdatedCount: Int,
    val removedCount: Int,
    val totalIndexedCount: Int,
    val skippedUnchangedVolumes: Int,
    val usedGenerationTracking: Boolean,
    val permissionDenied: Boolean
) {
    val changedCount: Int get() = addedOrUpdatedCount + removedCount
}

/**
 * Compliant MediaStore reader, generation-based incremental indexer, and ContentObserver.
 *
 * - On Android 11+ (API 30+): tracks `MediaStore.getGeneration(context, volumeName)` per storage
 *   volume in Room (`storage_index_metadata`). Unchanged volumes are skipped with ZERO row reads;
 *   changed volumes query only rows with `GENERATION_MODIFIED > lastGeneration` plus a lightweight
 *   `_ID`-only pass to detect deletions.
 * - On Android 7–10 (API 24–29): falls back cleanly to `(DATE_MODIFIED, SIZE, _ID)` incremental diffing
 *   against the Room index so unchanged rows are never rewritten.
 */
class MediaStoreScanner(
    private val contentResolver: ContentResolver,
    private val generationProvider: ((String) -> Long)? = null,
    private val volumeNamesProvider: (() -> Set<String>)? = null,
    private val sdkIntProvider: () -> Int = { Build.VERSION.SDK_INT }
) {
    private data class CollectionSpec(
        val uri: Uri,
        val isDownloadCollection: Boolean
    )

    private fun collectionsForVolume(volumeName: String): List<CollectionSpec> = buildList {
        if (sdkIntProvider() >= Build.VERSION_CODES.Q) {
            add(CollectionSpec(MediaStore.Images.Media.getContentUri(volumeName), false))
            add(CollectionSpec(MediaStore.Video.Media.getContentUri(volumeName), false))
            add(CollectionSpec(MediaStore.Audio.Media.getContentUri(volumeName), false))
            add(CollectionSpec(MediaStore.Downloads.getContentUri(volumeName), true))
        } else {
            add(CollectionSpec(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, false))
            add(CollectionSpec(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, false))
            add(CollectionSpec(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, false))
        }
    }

    private fun collections(): List<CollectionSpec> = collectionsForVolume(MediaStore.VOLUME_EXTERNAL_PRIMARY)

    private fun discoverVolumeNames(context: Context): Set<String> {
        volumeNamesProvider?.let { provider ->
            val names = runCatching { provider() }.getOrNull()
            if (!names.isNullOrEmpty()) return names
        }
        if (sdkIntProvider() >= Build.VERSION_CODES.Q) {
            val names = runCatching { MediaStore.getExternalVolumeNames(context) }.getOrNull()
            if (!names.isNullOrEmpty()) return names
        }
        return setOf(MediaStore.VOLUME_EXTERNAL_PRIMARY)
    }

    private fun readGeneration(context: Context, volumeName: String): Long? {
        generationProvider?.let { provider ->
            return runCatching { provider(volumeName) }.getOrNull()
        }
        if (sdkIntProvider() >= Build.VERSION_CODES.R) {
            return runCatching { MediaStore.getGeneration(context, volumeName) }.getOrNull()
        }
        return null
    }

    /**
     * Incrementally synchronizes all mounted MediaStore volumes into Room (`indexed_files` with
     * `source_type = MEDIA_STORE`) and persists per-volume generation checkpoints.
     */
    suspend fun syncIncrementalToDatabase(
        context: Context,
        indexedFileDao: IndexedFileDao,
        metadataDao: StorageIndexMetadataDao,
        ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
        clock: Clock = SystemClock(),
        forceFullRescan: Boolean = false
    ): MediaStoreSyncOutcome = withContext(ioDispatcher) {
        val volumeNames = discoverVolumeNames(context)
        var addedOrUpdated = 0
        var removed = 0
        var skippedUnchanged = 0
        var usedGeneration = false
        var securityDeniedVolumes = 0

        for (volumeName in volumeNames) {
            val metaVolumeId = "$META_VOLUME_PREFIX$volumeName"
            val existingMeta = metadataDao.getByVolumeId(metaVolumeId)
            val currentGen = readGeneration(context, volumeName)
            val supportsGen = currentGen != null
            if (supportsGen) usedGeneration = true

            val existingFingerprints = indexedFileDao
                .getFingerprintsByVolume(metaVolumeId, SOURCE_MEDIA_STORE)
                .associateBy { it.canonicalPath }

            val initialCompleted = existingMeta?.initialScanCompleted == true
            val genUnchanged = supportsGen &&
                !forceFullRescan &&
                initialCompleted &&
                existingMeta.lastGeneration == currentGen
            if (genUnchanged) {
                skippedUnchanged++
                metadataDao.upsert(
                    existingMeta.copy(
                        lastSyncEpochMillis = clock.nowEpochMillis(),
                        scanState = StorageIndexMetadataEntity.STATE_READY
                    )
                )
                continue
            }

            val genRolledBack = supportsGen &&
                initialCompleted &&
                currentGen < existingMeta.lastGeneration

            val useDeltaQuery = supportsGen &&
                !forceFullRescan &&
                initialCompleted &&
                !genRolledBack &&
                existingMeta.lastGeneration > 0L

            val specs = collectionsForVolume(volumeName)
            val now = clock.nowEpochMillis()
            val upserts = ArrayList<IndexedFileEntity>(128)
            val seenPaths = HashSet<String>(existingFingerprints.size.coerceAtLeast(64))
            val succeededCollectionPrefixes = HashSet<String>(specs.size)
            var securityFailures = 0
            var otherFailures = 0
            var totalCollectionsQueried = 0

            metadataDao.upsert(
                StorageIndexMetadataEntity(
                    volumeId = metaVolumeId,
                    sourceType = SOURCE_MEDIA_STORE,
                    rootPath = volumeName,
                    initialScanCompleted = initialCompleted,
                    scanState = StorageIndexMetadataEntity.STATE_SCANNING,
                    lastGeneration = existingMeta?.lastGeneration ?: 0L,
                    lastCheckpointPath = null,
                    lastSyncEpochMillis = now,
                    lastCompletedEpochMillis = existingMeta?.lastCompletedEpochMillis,
                    indexedCount = existingFingerprints.size,
                    lastError = null
                )
            )

            try {
                for (spec in specs) {
                    totalCollectionsQueried++
                    val collectionPrefix = spec.uri.toString().trimEnd('/') + "/"
                    try {
                        if (useDeltaQuery) {
                            val lastGen = existingMeta.lastGeneration
                            // 1. Read full metadata ONLY for rows modified/added after lastGeneration.
                            val changedEntities = queryCollectionEntities(
                                collectionUri = spec.uri,
                                isDownloadCollection = spec.isDownloadCollection,
                                volumeId = metaVolumeId,
                                indexedAtEpochMillis = now,
                                defaultGeneration = currentGen,
                                minGenerationExclusive = lastGen
                            )
                            upserts.addAll(changedEntities)
                            changedEntities.forEach { seenPaths.add(it.canonicalPath) }

                            // 2. Lightweight _ID-only query to detect deleted items without reading unchanged metadata.
                            val activeIds = queryCollectionIds(spec.uri)
                            for (id in activeIds) {
                                seenPaths.add(ContentUris.withAppendedId(spec.uri, id).toString())
                            }
                        } else {
                            val scanned = queryCollectionEntities(
                                collectionUri = spec.uri,
                                isDownloadCollection = spec.isDownloadCollection,
                                volumeId = metaVolumeId,
                                indexedAtEpochMillis = now,
                                defaultGeneration = currentGen ?: 0L,
                                minGenerationExclusive = null
                            )
                            for (entity in scanned) {
                                seenPaths.add(entity.canonicalPath)
                                val prev = existingFingerprints[entity.canonicalPath]
                                val unchanged = !forceFullRescan &&
                                    prev != null &&
                                    prev.sizeBytes == entity.sizeBytes &&
                                    prev.lastModifiedEpochMillis == entity.lastModifiedEpochMillis &&
                                    prev.category == entity.category &&
                                    prev.isDownload == entity.isDownload
                                if (!unchanged) {
                                    upserts.add(entity)
                                }
                            }
                        }
                        succeededCollectionPrefixes.add(collectionPrefix)
                    } catch (ce: CancellationException) {
                        throw ce
                    } catch (_: SecurityException) {
                        securityFailures++
                    } catch (_: Throwable) {
                        // Skip individual unavailable collection without discarding its cached rows
                        otherFailures++
                    }
                }
            } catch (ce: CancellationException) {
                withContext(NonCancellable) {
                    val partialCount = indexedFileDao.countByVolume(metaVolumeId, SOURCE_MEDIA_STORE)
                    metadataDao.upsert(
                        StorageIndexMetadataEntity(
                            volumeId = metaVolumeId,
                            sourceType = SOURCE_MEDIA_STORE,
                            rootPath = volumeName,
                            initialScanCompleted = initialCompleted,
                            scanState = StorageIndexMetadataEntity.STATE_INTERRUPTED,
                            lastGeneration = existingMeta?.lastGeneration ?: 0L,
                            lastCheckpointPath = null,
                            lastSyncEpochMillis = clock.nowEpochMillis(),
                            lastCompletedEpochMillis = existingMeta?.lastCompletedEpochMillis,
                            indexedCount = partialCount,
                            lastError = "MediaStore sync interrupted; will resume on next sync."
                        )
                    )
                }
                throw ce
            }

            if (securityFailures == totalCollectionsQueried && seenPaths.isEmpty()) {
                securityDeniedVolumes++
                metadataDao.upsert(
                    StorageIndexMetadataEntity(
                        volumeId = metaVolumeId,
                        sourceType = SOURCE_MEDIA_STORE,
                        rootPath = volumeName,
                        initialScanCompleted = false,
                        scanState = StorageIndexMetadataEntity.STATE_PERMISSION_REVOKED,
                        lastGeneration = existingMeta?.lastGeneration ?: 0L,
                        lastCheckpointPath = null,
                        lastSyncEpochMillis = clock.nowEpochMillis(),
                        lastCompletedEpochMillis = existingMeta?.lastCompletedEpochMillis,
                        indexedCount = existingFingerprints.size,
                        lastError = "MediaStore access restricted."
                    )
                )
                continue
            }

            // CRITICAL: Only mark rows as deleted if their owning collection actually succeeded;
            // prevents wiping valid cached entries when a single collection transiently fails.
            val deletedPaths = existingFingerprints.keys.filter { path ->
                path !in seenPaths && succeededCollectionPrefixes.any { prefix -> path.startsWith(prefix) }
            }
            if (upserts.isNotEmpty() || deletedPaths.isNotEmpty()) {
                indexedFileDao.applyVolumeIncrementalDiff(
                    volumeId = metaVolumeId,
                    sourceType = SOURCE_MEDIA_STORE,
                    upserts = upserts,
                    deletePaths = deletedPaths
                )
            }

            val allCollectionsSucceeded = securityFailures == 0 && otherFailures == 0
            addedOrUpdated += upserts.size
            removed += deletedPaths.size
            val volumeCount = indexedFileDao.countByVolume(metaVolumeId, SOURCE_MEDIA_STORE)
            val completedAt = clock.nowEpochMillis()
            metadataDao.upsert(
                StorageIndexMetadataEntity(
                    volumeId = metaVolumeId,
                    sourceType = SOURCE_MEDIA_STORE,
                    rootPath = volumeName,
                    initialScanCompleted = allCollectionsSucceeded || initialCompleted,
                    scanState = if (allCollectionsSucceeded) {
                        StorageIndexMetadataEntity.STATE_READY
                    } else {
                        StorageIndexMetadataEntity.STATE_FAILED
                    },
                    // Only advance lastGeneration once ALL collections in the volume succeed.
                    lastGeneration = if (allCollectionsSucceeded) {
                        currentGen ?: (existingMeta?.lastGeneration ?: 0L)
                    } else {
                        existingMeta?.lastGeneration ?: 0L
                    },
                    lastCheckpointPath = null,
                    lastSyncEpochMillis = completedAt,
                    lastCompletedEpochMillis = if (allCollectionsSucceeded) completedAt else existingMeta?.lastCompletedEpochMillis,
                    indexedCount = volumeCount,
                    lastError = if (allCollectionsSucceeded) null else "One or more MediaStore collections were temporarily unavailable."
                )
            )
        }

        val totalCount = indexedFileDao.countBySourceType(SOURCE_MEDIA_STORE)
        MediaStoreSyncOutcome(
            addedOrUpdatedCount = addedOrUpdated,
            removedCount = removed,
            totalIndexedCount = totalCount,
            skippedUnchangedVolumes = skippedUnchanged,
            usedGenerationTracking = usedGeneration,
            permissionDenied = securityDeniedVolumes == volumeNames.size && totalCount == 0
        )
    }

    fun scanAccessibleMedia(): AppResult<List<LocalFileEntry>> {
        val entries = LinkedHashMap<String, LocalFileEntry>()
        var securityFailures = 0
        val specs = collections()

        for (spec in specs) {
            try {
                queryCollection(spec.uri, spec.isDownloadCollection).forEach { entry ->
                    entries[entry.uriString] = entry
                }
            } catch (_: SecurityException) {
                securityFailures++
            } catch (_: Throwable) {
                // Skip individual unavailable collection without discarding others
            }
        }

        if (securityFailures == specs.size && entries.isEmpty()) {
            return AppResult.Failure(
                AppError.PermissionDenied(
                    "MediaStore access is currently restricted. Use Photo Picker or select a folder via SAF."
                )
            )
        }

        return AppResult.Success(entries.values.toList())
    }

    suspend fun scanAccessibleMediaParallel(
        ioDispatcher: CoroutineDispatcher = Dispatchers.IO
    ): AppResult<List<LocalFileEntry>> = coroutineScope {
        val specs = collections()
        val deferred = specs.map { spec ->
            async(ioDispatcher) {
                try {
                    CollectionQueryOutcome.Success(
                        queryCollection(spec.uri, spec.isDownloadCollection)
                    )
                } catch (_: SecurityException) {
                    CollectionQueryOutcome.SecurityDenied
                } catch (_: Throwable) {
                    CollectionQueryOutcome.Unavailable
                }
            }
        }

        val outcomes = deferred.awaitAll()
        var securityFailures = 0
        var totalEstimated = 0
        for (outcome in outcomes) {
            when (outcome) {
                is CollectionQueryOutcome.Success -> totalEstimated += outcome.entries.size
                CollectionQueryOutcome.SecurityDenied -> securityFailures++
                CollectionQueryOutcome.Unavailable -> Unit
            }
        }

        val entries = LinkedHashMap<String, LocalFileEntry>(totalEstimated.coerceAtLeast(16))
        for (outcome in outcomes) {
            if (outcome is CollectionQueryOutcome.Success) {
                for (entry in outcome.entries) {
                    entries[entry.uriString] = entry
                }
            }
        }

        if (securityFailures == specs.size && entries.isEmpty()) {
            AppResult.Failure(
                AppError.PermissionDenied(
                    "MediaStore access is currently restricted. Use Photo Picker or select a folder via SAF."
                )
            )
        } else {
            AppResult.Success(entries.values.toList())
        }
    }

    private sealed interface CollectionQueryOutcome {
        data class Success(val entries: List<LocalFileEntry>) : CollectionQueryOutcome
        data object SecurityDenied : CollectionQueryOutcome
        data object Unavailable : CollectionQueryOutcome
    }

    private fun queryCollectionIds(collectionUri: Uri): List<Long> {
        val projection = arrayOf(MediaStore.MediaColumns._ID)
        return contentResolver.query(collectionUri, projection, null, null, null)?.use { cursor ->
            val ids = ArrayList<Long>(cursor.count.coerceAtLeast(16))
            val idIdx = cursor.getColumnIndex(MediaStore.MediaColumns._ID)
            if (idIdx < 0) return@use emptyList()
            while (cursor.moveToNext()) {
                if (!cursor.isNull(idIdx)) {
                    ids.add(cursor.getLong(idIdx))
                }
            }
            ids
        } ?: emptyList()
    }

    private fun queryCollectionEntities(
        collectionUri: Uri,
        isDownloadCollection: Boolean,
        volumeId: String,
        indexedAtEpochMillis: Long,
        defaultGeneration: Long,
        minGenerationExclusive: Long?
    ): List<IndexedFileEntity> {
        val supportsGenColumns = sdkIntProvider() >= Build.VERSION_CODES.R
        val projection = buildList {
            add(MediaStore.MediaColumns._ID)
            add(MediaStore.MediaColumns.DISPLAY_NAME)
            add(MediaStore.MediaColumns.MIME_TYPE)
            add(MediaStore.MediaColumns.SIZE)
            add(MediaStore.MediaColumns.DATE_ADDED)
            add(MediaStore.MediaColumns.DATE_MODIFIED)
            if (supportsGenColumns) {
                add(MediaStore.MediaColumns.GENERATION_MODIFIED)
            }
        }.toTypedArray()

        val selection = if (supportsGenColumns && minGenerationExclusive != null) {
            "${MediaStore.MediaColumns.GENERATION_MODIFIED} > ?"
        } else {
            null
        }
        val selectionArgs = if (selection != null) {
            arrayOf(minGenerationExclusive.toString())
        } else {
            null
        }
        val sortOrder = "${MediaStore.MediaColumns.DATE_MODIFIED} DESC"
        val parentUriString = collectionUri.toString()

        val results = contentResolver.query(collectionUri, projection, selection, selectionArgs, sortOrder)?.use { cursor ->
            val list = ArrayList<IndexedFileEntity>(cursor.count.coerceAtLeast(16))
            val idIdx = cursor.getColumnIndex(MediaStore.MediaColumns._ID)
            val nameIdx = cursor.getColumnIndex(MediaStore.MediaColumns.DISPLAY_NAME)
            val mimeIdx = cursor.getColumnIndex(MediaStore.MediaColumns.MIME_TYPE)
            val sizeIdx = cursor.getColumnIndex(MediaStore.MediaColumns.SIZE)
            val addedIdx = cursor.getColumnIndex(MediaStore.MediaColumns.DATE_ADDED)
            val modIdx = cursor.getColumnIndex(MediaStore.MediaColumns.DATE_MODIFIED)
            val genIdx = if (supportsGenColumns) {
                cursor.getColumnIndex(MediaStore.MediaColumns.GENERATION_MODIFIED)
            } else {
                -1
            }

            while (cursor.moveToNext()) {
                if (idIdx < 0 || cursor.isNull(idIdx)) continue
                val id = cursor.getLong(idIdx)
                val itemUri = ContentUris.withAppendedId(collectionUri, id).toString()
                val name = if (nameIdx >= 0 && !cursor.isNull(nameIdx)) {
                    cursor.getString(nameIdx)
                } else {
                    "Media_$id"
                }
                val mime = if (mimeIdx >= 0 && !cursor.isNull(mimeIdx)) {
                    cursor.getString(mimeIdx)?.takeIf { it.isNotBlank() }
                        ?: inferMimeFast(name, collectionUri)
                } else {
                    inferMimeFast(name, collectionUri)
                }
                val size = if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) {
                    cursor.getLong(sizeIdx).coerceAtLeast(0L)
                } else {
                    0L
                }
                val addedSeconds = if (addedIdx >= 0 && !cursor.isNull(addedIdx)) {
                    cursor.getLong(addedIdx).coerceAtLeast(0L)
                } else {
                    0L
                }
                val modifiedSeconds = if (modIdx >= 0 && !cursor.isNull(modIdx)) {
                    cursor.getLong(modIdx).coerceAtLeast(0L)
                } else {
                    0L
                }
                val rowGen = if (genIdx >= 0 && !cursor.isNull(genIdx)) {
                    cursor.getLong(genIdx).coerceAtLeast(0L)
                } else {
                    defaultGeneration
                }

                list.add(
                    IndexedFileEntity(
                        canonicalPath = itemUri,
                        uriString = itemUri,
                        displayName = name,
                        mimeType = mime,
                        sizeBytes = size,
                        lastModifiedEpochMillis = modifiedSeconds * 1000L,
                        category = SafDocumentInspector.classifyCategory(mime, name).name,
                        isDirectory = false,
                        parentPath = parentUriString,
                        rootPath = parentUriString,
                        isDownload = isDownloadCollection,
                        canRead = true,
                        canWrite = false,
                        indexedAtEpochMillis = indexedAtEpochMillis,
                        volumeId = volumeId,
                        dateAddedEpochMillis = addedSeconds * 1000L,
                        sourceType = SOURCE_MEDIA_STORE,
                        mediaStoreGeneration = rowGen
                    )
                )
            }
            list
        }
        return results ?: emptyList()
    }

    private fun queryCollection(
        collectionUri: Uri,
        isDownloadCollection: Boolean
    ): List<LocalFileEntry> = queryCollectionEntities(
        collectionUri = collectionUri,
        isDownloadCollection = isDownloadCollection,
        volumeId = "$META_VOLUME_PREFIX${MediaStore.VOLUME_EXTERNAL_PRIMARY}",
        indexedAtEpochMillis = System.currentTimeMillis(),
        defaultGeneration = 0L,
        minGenerationExclusive = null
    ).map { it.toDomainModel() }

    private fun inferMimeFast(displayName: String, collectionUri: Uri): String {
        val dotIdx = displayName.lastIndexOf('.')
        if (dotIdx in 1 until displayName.lastIndex) {
            val ext = displayName.substring(dotIdx + 1).lowercase()
            MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)?.let { return it }
            when (ext) {
                "jpg", "jpeg" -> return "image/jpeg"
                "png" -> return "image/png"
                "webp" -> return "image/webp"
                "heic", "heif" -> return "image/heic"
                "mp4", "m4v" -> return "video/mp4"
                "mkv" -> return "video/x-matroska"
                "mp3" -> return "audio/mpeg"
                "m4a" -> return "audio/mp4"
                "wav" -> return "audio/wav"
                "flac" -> return "audio/flac"
                "pdf" -> return "application/pdf"
                "apk" -> return "application/vnd.android.package-archive"
                "zip" -> return "application/zip"
            }
        }
        return when (collectionUri) {
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI -> "image/*"
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI -> "video/*"
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI -> "audio/*"
            else -> "application/octet-stream"
        }
    }

    fun observeChanges(): Flow<Unit> = callbackFlow {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                trySend(Unit)
            }
        }
        val registered = collections().filter { spec ->
            runCatching {
                contentResolver.registerContentObserver(spec.uri, true, observer)
                true
            }.getOrDefault(false)
        }
        awaitClose {
            if (registered.isNotEmpty()) {
                runCatching { contentResolver.unregisterContentObserver(observer) }
            }
        }
    }

    companion object {
        const val SOURCE_MEDIA_STORE = StorageIndexMetadataEntity.SOURCE_MEDIA_STORE
        const val META_VOLUME_PREFIX = "mediastore:"

        @Suppress("unused")
        private val MEDIA_STORE_CAPABILITIES = FileCapabilities(
            canRead = true,
            canWrite = false,
            canRename = false,
            canDelete = true,
            canCreateChildren = false
        )
    }
}
