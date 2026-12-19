package com.example.shareflow.media

import android.content.ComponentCallbacks2
import android.content.ContentResolver
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.database.ContentObserver
import android.graphics.BitmapFactory
import android.media.ExifInterface
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.util.LruCache
import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import androidx.paging.PagingSource
import androidx.paging.PagingState
import com.example.shareflow.core.common.AppError
import com.example.shareflow.core.common.AppResult
import com.example.shareflow.core.common.Clock
import com.example.shareflow.core.common.DispatcherProvider
import com.example.shareflow.data.local.database.dao.MediaPlaybackDao
import com.example.shareflow.data.local.database.dao.MusicPlaylistDao
import com.example.shareflow.data.local.database.entity.MediaPlaybackStateEntity
import com.example.shareflow.data.local.database.entity.MusicPlaylistEntity
import com.example.shareflow.data.local.database.entity.MusicPlaylistTrackEntity
import com.example.shareflow.domain.model.FileCategory
import com.example.shareflow.domain.model.FileOperationResult
import com.example.shareflow.domain.model.LocalFileEntry
import com.example.shareflow.domain.model.MediaAudioTrack
import com.example.shareflow.domain.model.MediaImageItem
import com.example.shareflow.domain.model.MediaPlaybackSnapshot
import com.example.shareflow.domain.model.MediaVideoItem
import com.example.shareflow.domain.model.MusicPlaylist
import com.example.shareflow.domain.repository.FileManagerRepository
import java.io.File
import java.io.InputStream
import java.util.UUID
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext

/**
 * Play-policy-compliant media repository for ShareFlow Media Center.
 * Reads local images, videos, and audio strictly through scoped MediaStore, Photo Picker, and SAF URIs
 * without requiring broad storage permissions, and persists playback resume positions & playlists in Room.
 */
class MediaCenterRepository(
    context: Context,
    private val fileManagerRepository: FileManagerRepository,
    private val mediaPlaybackDao: MediaPlaybackDao,
    private val musicPlaylistDao: MusicPlaylistDao,
    private val dispatchers: DispatcherProvider,
    private val clock: Clock
) {
    private val appContext = context.applicationContext
    private val contentResolver: ContentResolver = appContext.contentResolver

    private val imageMetaCache = LruCache<String, MediaImageItem>(IMAGE_META_CACHE_MAX)
    private val videoMetaCache = LruCache<String, MediaVideoItem>(VIDEO_META_CACHE_MAX)
    private val audioMetaCache = LruCache<String, MediaAudioTrack>(AUDIO_META_CACHE_MAX)

    /**
     * Reactive MediaStore observer emitting whenever local images, videos, or audio change.
     * Safely handles environments where ContentObserver registration is unavailable.
     */
    fun observeMediaStoreChanges(): Flow<Unit> = callbackFlow {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                trySend(Unit)
            }
        }
        val uris = listOf(
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        )
        val registered = uris.count { uri ->
            runCatching {
                contentResolver.registerContentObserver(uri, true, observer)
                true
            }.getOrDefault(false)
        }
        awaitClose {
            if (registered > 0) {
                runCatching { contentResolver.unregisterContentObserver(observer) }
            }
        }
    }

    /**
     * Frees bounded metadata LRU caches when Android signals memory pressure.
     */
    @Suppress("DEPRECATION")
    fun clearMemoryCaches(trimLevel: Int = ComponentCallbacks2.TRIM_MEMORY_COMPLETE) {
        when {
            trimLevel >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND ||
                trimLevel == ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL -> {
                imageMetaCache.evictAll()
                videoMetaCache.evictAll()
                audioMetaCache.evictAll()
            }
            trimLevel >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW ||
                trimLevel == ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN -> {
                imageMetaCache.trimToSize((IMAGE_META_CACHE_MAX / 2).coerceAtLeast(16))
                videoMetaCache.trimToSize((VIDEO_META_CACHE_MAX / 2).coerceAtLeast(16))
                audioMetaCache.trimToSize((AUDIO_META_CACHE_MAX / 2).coerceAtLeast(16))
            }
        }
    }

    /**
     * Paging 3 stream over an immutable media snapshot for memory-bounded, smooth scrolling.
     */
    fun createImagePagerFlow(
        itemsProvider: () -> List<MediaImageItem>,
        pageSize: Int = DEFAULT_PAGE_SIZE
    ): Flow<PagingData<MediaImageItem>> = Pager(
        config = PagingConfig(
            pageSize = pageSize.coerceAtLeast(12),
            prefetchDistance = (pageSize / 2).coerceAtLeast(6),
            enablePlaceholders = false
        ),
        pagingSourceFactory = { InMemoryMediaPagingSource(itemsProvider) }
    ).flow

    /**
     * Paging 3 stream over video items for large video libraries.
     */
    fun createVideoPagerFlow(
        itemsProvider: () -> List<MediaVideoItem>,
        pageSize: Int = DEFAULT_PAGE_SIZE
    ): Flow<PagingData<MediaVideoItem>> = Pager(
        config = PagingConfig(
            pageSize = pageSize.coerceAtLeast(12),
            prefetchDistance = (pageSize / 2).coerceAtLeast(6),
            enablePlaceholders = false
        ),
        pagingSourceFactory = { InMemoryMediaPagingSource(itemsProvider) }
    ).flow

    private class InMemoryMediaPagingSource<T : Any>(
        private val itemsProvider: () -> List<T>
    ) : PagingSource<Int, T>() {
        override fun getRefreshKey(state: PagingState<Int, T>): Int? {
            val anchor = state.anchorPosition ?: return null
            val page = state.closestPageToPosition(anchor)
            return page?.prevKey?.plus(1) ?: page?.nextKey?.minus(1)
        }

        override suspend fun load(params: LoadParams<Int>): LoadResult<Int, T> {
            val snapshot = itemsProvider()
            val page = params.key ?: 0
            val pageSize = params.loadSize.coerceAtLeast(1)
            val fromIndex = (page * pageSize).coerceAtLeast(0)
            if (fromIndex >= snapshot.size) {
                return LoadResult.Page(data = emptyList(), prevKey = if (page == 0) null else page - 1, nextKey = null)
            }
            val toIndex = (fromIndex + pageSize).coerceAtMost(snapshot.size)
            return LoadResult.Page(
                data = snapshot.subList(fromIndex, toIndex),
                prevKey = if (page == 0) null else page - 1,
                nextKey = if (toIndex >= snapshot.size) null else page + 1
            )
        }
    }

    private data class BatchImageMeta(
        val albumName: String?,
        val widthPx: Int,
        val heightPx: Int,
        val orientationLabel: String?
    )

    private data class BatchVideoMeta(
        val folderName: String?,
        val widthPx: Int,
        val heightPx: Int,
        val durationMs: Long
    )

    private data class BatchAudioMeta(
        val title: String?,
        val artist: String?,
        val album: String?,
        val durationMs: Long
    )

    private fun entryCacheKey(entry: LocalFileEntry): String =
        "${entry.uriString}|${entry.sizeBytes}|${entry.lastModifiedEpochMillis}"

    suspend fun loadImages(extraUris: List<String> = emptyList()): AppResult<List<MediaImageItem>> =
        withContext(dispatchers.io) {
            val baseEntries = when (val res = fileManagerRepository.queryByCategory(FileCategory.IMAGES)) {
                is AppResult.Success -> res.data
                is AppResult.Failure -> emptyList()
            }
            val validEntries = baseEntries.filter { !it.isDirectory && it.isAccessible }
            val batchMeta = if (validEntries.any { it.uriString.startsWith("content://media/") }) {
                queryBatchImageMetadata()
            } else {
                emptyMap()
            }

            val byUri = linkedMapOf<String, MediaImageItem>()
            val pendingFallback = ArrayList<LocalFileEntry>()

            for (entry in validEntries) {
                val cacheKey = entryCacheKey(entry)
                val cached = imageMetaCache.get(cacheKey)
                if (cached != null) {
                    byUri[entry.uriString] = cached
                    continue
                }
                val batch = batchMeta[entry.uriString]
                if (batch != null) {
                    val uri = runCatching { Uri.parse(entry.uriString) }.getOrNull()
                    val item = MediaImageItem(
                        uriString = entry.uriString,
                        displayName = entry.displayName,
                        albumName = batch.albumName ?: uri?.let(::inferFolderNameFromUri) ?: DEFAULT_ALBUM_NAME,
                        mimeType = entry.mimeType,
                        sizeBytes = entry.sizeBytes,
                        widthPx = batch.widthPx,
                        heightPx = batch.heightPx,
                        dateModifiedEpochMillis = entry.lastModifiedEpochMillis,
                        cameraModel = null,
                        orientationLabel = batch.orientationLabel ?: "Normal",
                        canDelete = entry.capabilities.canDelete
                    )
                    imageMetaCache.put(cacheKey, item)
                    byUri[entry.uriString] = item
                } else {
                    pendingFallback.add(entry)
                }
            }

            if (pendingFallback.isNotEmpty()) {
                val semaphore = Semaphore(FALLBACK_CONCURRENCY)
                val inspected = coroutineScope {
                    pendingFallback.map { entry ->
                        async(dispatchers.io) {
                            semaphore.withPermit {
                                inspectImageFromEntry(entry)?.also { item ->
                                    imageMetaCache.put(entryCacheKey(entry), item)
                                }
                            }
                        }
                    }.awaitAll()
                }
                for (item in inspected) {
                    if (item != null) {
                        byUri[item.uriString] = item
                    }
                }
            }

            val missingExtras = extraUris.filter { it.isNotBlank() && !byUri.containsKey(it) }
            if (missingExtras.isNotEmpty()) {
                val semaphore = Semaphore(FALLBACK_CONCURRENCY)
                val inspectedExtras = coroutineScope {
                    missingExtras.map { uriStr ->
                        async(dispatchers.io) {
                            semaphore.withPermit { inspectImageUri(uriStr) }
                        }
                    }.awaitAll()
                }
                for (item in inspectedExtras) {
                    if (item != null) {
                        byUri[item.uriString] = item
                    }
                }
            }

            AppResult.Success(
                byUri.values.sortedByDescending { it.dateModifiedEpochMillis }
            )
        }

    suspend fun inspectImageUri(uriString: String): MediaImageItem? = withContext(dispatchers.io) {
        val uri = runCatching { Uri.parse(uriString) }.getOrNull() ?: return@withContext null
        if (!isUriReadableInternal(uri)) return@withContext null

        val basic = queryBasicUriInfo(uri, defaultMime = "image/*")
        val album = queryAlbumName(uri) ?: inferFolderNameFromUri(uri) ?: DEFAULT_ALBUM_NAME
        val bounds = readImageBounds(uri)
        val exif = readExifMetadata(uri)

        MediaImageItem(
            uriString = uriString,
            displayName = basic.displayName,
            albumName = album,
            mimeType = basic.mimeType,
            sizeBytes = basic.sizeBytes,
            widthPx = bounds.first,
            heightPx = bounds.second,
            dateModifiedEpochMillis = basic.dateModifiedMillis,
            cameraModel = exif.cameraModel,
            orientationLabel = exif.orientationLabel,
            canDelete = uri.scheme == ContentResolver.SCHEME_CONTENT || uri.scheme == "file"
        )
    }

    /**
     * Lazily hydrates full image bounds and EXIF metadata (camera model, orientation)
     * when a user opens an image info sheet, avoiding expensive per-file I/O during grid loads.
     */
    suspend fun hydrateImageDetails(image: MediaImageItem): MediaImageItem = withContext(dispatchers.io) {
        if (image.widthPx > 0 && image.heightPx > 0 && !image.cameraModel.isNullOrBlank()) {
            return@withContext image
        }
        val uri = runCatching { Uri.parse(image.uriString) }.getOrNull() ?: return@withContext image
        if (!isUriReadableInternal(uri)) return@withContext image

        val (widthPx, heightPx) = if (image.widthPx <= 0 || image.heightPx <= 0) {
            readImageBounds(uri)
        } else {
            image.widthPx to image.heightPx
        }
        val exif = if (image.cameraModel == null) readExifMetadata(uri) else null
        val updated = image.copy(
            widthPx = widthPx.takeIf { it > 0 } ?: image.widthPx,
            heightPx = heightPx.takeIf { it > 0 } ?: image.heightPx,
            cameraModel = exif?.cameraModel ?: image.cameraModel,
            orientationLabel = exif?.orientationLabel ?: image.orientationLabel
        )
        val cacheKey = "${image.uriString}|${image.sizeBytes}|${image.dateModifiedEpochMillis}"
        imageMetaCache.put(cacheKey, updated)
        updated
    }

    suspend fun loadVideos(extraUris: List<String> = emptyList()): AppResult<List<MediaVideoItem>> =
        withContext(dispatchers.io) {
            val baseEntries = when (val res = fileManagerRepository.queryByCategory(FileCategory.VIDEOS)) {
                is AppResult.Success -> res.data
                is AppResult.Failure -> emptyList()
            }
            val savedStates = mediaPlaybackDao.getAll().associateBy { it.mediaUri }
            val validEntries = baseEntries.filter { !it.isDirectory && it.isAccessible }
            val batchMeta = if (validEntries.any { it.uriString.startsWith("content://media/") }) {
                queryBatchVideoMetadata()
            } else {
                emptyMap()
            }

            val byUri = linkedMapOf<String, MediaVideoItem>()
            val pendingFallback = ArrayList<LocalFileEntry>()

            for (entry in validEntries) {
                val cacheKey = entryCacheKey(entry)
                val state = savedStates[entry.uriString]
                val cached = videoMetaCache.get(cacheKey)
                if (cached != null) {
                    byUri[entry.uriString] = cached.copy(
                        durationMs = cached.durationMs.takeIf { it > 0L } ?: (state?.durationMs ?: 0L),
                        lastPositionMs = state?.positionMs ?: 0L,
                        lastPlaybackSpeed = state?.playbackSpeed ?: 1.0f
                    )
                    continue
                }
                val batch = batchMeta[entry.uriString]
                if (batch != null) {
                    val uri = runCatching { Uri.parse(entry.uriString) }.getOrNull()
                    val item = MediaVideoItem(
                        uriString = entry.uriString,
                        displayName = entry.displayName,
                        folderName = batch.folderName ?: uri?.let(::inferFolderNameFromUri) ?: DEFAULT_VIDEO_FOLDER,
                        mimeType = entry.mimeType,
                        sizeBytes = entry.sizeBytes,
                        durationMs = batch.durationMs.takeIf { it > 0L } ?: (state?.durationMs ?: 0L),
                        widthPx = batch.widthPx,
                        heightPx = batch.heightPx,
                        dateModifiedEpochMillis = entry.lastModifiedEpochMillis,
                        lastPositionMs = state?.positionMs ?: 0L,
                        lastPlaybackSpeed = state?.playbackSpeed ?: 1.0f
                    )
                    videoMetaCache.put(cacheKey, item)
                    byUri[entry.uriString] = item
                } else {
                    pendingFallback.add(entry)
                }
            }

            if (pendingFallback.isNotEmpty()) {
                val semaphore = Semaphore(VIDEO_RETRIEVER_CONCURRENCY)
                val inspected = coroutineScope {
                    pendingFallback.map { entry ->
                        async(dispatchers.io) {
                            semaphore.withPermit {
                                inspectVideoUri(
                                    uriString = entry.uriString,
                                    fallbackEntry = entry,
                                    savedState = savedStates[entry.uriString]
                                )?.also { item ->
                                    videoMetaCache.put(entryCacheKey(entry), item)
                                }
                            }
                        }
                    }.awaitAll()
                }
                for (item in inspected) {
                    if (item != null) {
                        byUri[item.uriString] = item
                    }
                }
            }

            val missingExtras = extraUris.filter { it.isNotBlank() && !byUri.containsKey(it) }
            if (missingExtras.isNotEmpty()) {
                val semaphore = Semaphore(VIDEO_RETRIEVER_CONCURRENCY)
                val inspectedExtras = coroutineScope {
                    missingExtras.map { uriStr ->
                        async(dispatchers.io) {
                            semaphore.withPermit {
                                inspectVideoUri(
                                    uriString = uriStr,
                                    fallbackEntry = null,
                                    savedState = savedStates[uriStr]
                                )
                            }
                        }
                    }.awaitAll()
                }
                for (item in inspectedExtras) {
                    if (item != null) {
                        byUri[item.uriString] = item
                    }
                }
            }

            AppResult.Success(
                byUri.values.sortedByDescending { it.dateModifiedEpochMillis }
            )
        }

    suspend fun inspectVideoUri(
        uriString: String,
        fallbackEntry: LocalFileEntry? = null,
        savedState: MediaPlaybackStateEntity? = null
    ): MediaVideoItem? = withContext(dispatchers.io) {
        val uri = runCatching { Uri.parse(uriString) }.getOrNull() ?: return@withContext null
        if (!isUriReadableInternal(uri)) return@withContext null

        val basic = if (fallbackEntry != null) {
            BasicUriInfo(
                displayName = fallbackEntry.displayName,
                mimeType = fallbackEntry.mimeType,
                sizeBytes = fallbackEntry.sizeBytes,
                dateModifiedMillis = fallbackEntry.lastModifiedEpochMillis
            )
        } else {
            queryBasicUriInfo(uri, defaultMime = "video/*")
        }

        val state = savedState ?: mediaPlaybackDao.getByUri(uriString)
        val retrieverInfo = extractMediaMetadata(uri)
        val folder = queryAlbumName(uri) ?: inferFolderNameFromUri(uri) ?: DEFAULT_VIDEO_FOLDER

        MediaVideoItem(
            uriString = uriString,
            displayName = basic.displayName,
            folderName = folder,
            mimeType = basic.mimeType,
            sizeBytes = basic.sizeBytes,
            durationMs = retrieverInfo.durationMs.takeIf { it > 0L } ?: (state?.durationMs ?: 0L),
            widthPx = retrieverInfo.widthPx,
            heightPx = retrieverInfo.heightPx,
            dateModifiedEpochMillis = basic.dateModifiedMillis,
            lastPositionMs = state?.positionMs ?: 0L,
            lastPlaybackSpeed = state?.playbackSpeed ?: 1.0f
        )
    }

    suspend fun loadAudioTracks(extraUris: List<String> = emptyList()): AppResult<List<MediaAudioTrack>> =
        withContext(dispatchers.io) {
            val baseEntries = when (val res = fileManagerRepository.queryByCategory(FileCategory.AUDIO)) {
                is AppResult.Success -> res.data
                is AppResult.Failure -> emptyList()
            }
            val savedStates = mediaPlaybackDao.getAll().associateBy { it.mediaUri }
            val validEntries = baseEntries.filter { !it.isDirectory && it.isAccessible }
            val batchMeta = if (validEntries.any { it.uriString.startsWith("content://media/") }) {
                queryBatchAudioMetadata()
            } else {
                emptyMap()
            }

            val byUri = linkedMapOf<String, MediaAudioTrack>()
            val pendingFallback = ArrayList<LocalFileEntry>()

            for (entry in validEntries) {
                val cacheKey = entryCacheKey(entry)
                val state = savedStates[entry.uriString]
                val cached = audioMetaCache.get(cacheKey)
                if (cached != null) {
                    byUri[entry.uriString] = cached.copy(
                        durationMs = cached.durationMs.takeIf { it > 0L } ?: (state?.durationMs ?: 0L),
                        lastPositionMs = state?.positionMs ?: 0L
                    )
                    continue
                }
                val batch = batchMeta[entry.uriString]
                if (batch != null) {
                    val cleanTitle = batch.title?.takeIf { it.isNotBlank() }
                        ?: entry.displayName.substringBeforeLast('.').ifBlank { entry.displayName }
                    val item = MediaAudioTrack(
                        uriString = entry.uriString,
                        title = cleanTitle,
                        artist = batch.artist?.takeIf { it.isNotBlank() } ?: DEFAULT_ARTIST,
                        album = batch.album?.takeIf { it.isNotBlank() } ?: DEFAULT_MUSIC_ALBUM,
                        mimeType = entry.mimeType,
                        sizeBytes = entry.sizeBytes,
                        durationMs = batch.durationMs.takeIf { it > 0L } ?: (state?.durationMs ?: 0L),
                        lastPositionMs = state?.positionMs ?: 0L
                    )
                    audioMetaCache.put(cacheKey, item)
                    byUri[entry.uriString] = item
                } else {
                    pendingFallback.add(entry)
                }
            }

            if (pendingFallback.isNotEmpty()) {
                val semaphore = Semaphore(FALLBACK_CONCURRENCY)
                val inspected = coroutineScope {
                    pendingFallback.map { entry ->
                        async(dispatchers.io) {
                            semaphore.withPermit {
                                inspectAudioUri(
                                    uriString = entry.uriString,
                                    fallbackEntry = entry,
                                    savedState = savedStates[entry.uriString]
                                )?.also { item ->
                                    audioMetaCache.put(entryCacheKey(entry), item)
                                }
                            }
                        }
                    }.awaitAll()
                }
                for (item in inspected) {
                    if (item != null) {
                        byUri[item.uriString] = item
                    }
                }
            }

            val missingExtras = extraUris.filter { it.isNotBlank() && !byUri.containsKey(it) }
            if (missingExtras.isNotEmpty()) {
                val semaphore = Semaphore(FALLBACK_CONCURRENCY)
                val inspectedExtras = coroutineScope {
                    missingExtras.map { uriStr ->
                        async(dispatchers.io) {
                            semaphore.withPermit {
                                inspectAudioUri(
                                    uriString = uriStr,
                                    fallbackEntry = null,
                                    savedState = savedStates[uriStr]
                                )
                            }
                        }
                    }.awaitAll()
                }
                for (item in inspectedExtras) {
                    if (item != null) {
                        byUri[item.uriString] = item
                    }
                }
            }

            AppResult.Success(
                byUri.values.sortedBy { it.title.lowercase() }
            )
        }

    suspend fun inspectAudioUri(
        uriString: String,
        fallbackEntry: LocalFileEntry? = null,
        savedState: MediaPlaybackStateEntity? = null
    ): MediaAudioTrack? = withContext(dispatchers.io) {
        val uri = runCatching { Uri.parse(uriString) }.getOrNull() ?: return@withContext null
        if (!isUriReadableInternal(uri)) return@withContext null

        val basic = if (fallbackEntry != null) {
            BasicUriInfo(
                displayName = fallbackEntry.displayName,
                mimeType = fallbackEntry.mimeType,
                sizeBytes = fallbackEntry.sizeBytes,
                dateModifiedMillis = fallbackEntry.lastModifiedEpochMillis
            )
        } else {
            queryBasicUriInfo(uri, defaultMime = "audio/*")
        }

        val state = savedState ?: mediaPlaybackDao.getByUri(uriString)
        val meta = extractMediaMetadata(uri)
        val cleanTitle = meta.title?.takeIf { it.isNotBlank() }
            ?: basic.displayName.substringBeforeLast('.')
                .ifBlank { basic.displayName }

        MediaAudioTrack(
            uriString = uriString,
            title = cleanTitle,
            artist = meta.artist?.takeIf { it.isNotBlank() } ?: DEFAULT_ARTIST,
            album = meta.album?.takeIf { it.isNotBlank() } ?: DEFAULT_MUSIC_ALBUM,
            mimeType = basic.mimeType,
            sizeBytes = basic.sizeBytes,
            durationMs = meta.durationMs.takeIf { it > 0L } ?: (state?.durationMs ?: 0L),
            lastPositionMs = state?.positionMs ?: 0L
        )
    }

    suspend fun verifyUriReadable(uriString: String): Boolean = withContext(dispatchers.io) {
        val uri = runCatching { Uri.parse(uriString) }.getOrNull() ?: return@withContext false
        isUriReadableInternal(uri)
    }

    suspend fun savePlaybackPosition(
        mediaUri: String,
        mediaType: String,
        positionMs: Long,
        durationMs: Long,
        playbackSpeed: Float = 1.0f
    ) = withContext(dispatchers.io) {
        if (mediaUri.isBlank()) return@withContext
        val sanitizedPos = if (durationMs > 0L && positionMs >= durationMs - 2_000L) {
            0L
        } else {
            positionMs.coerceAtLeast(0L)
        }
        mediaPlaybackDao.upsert(
            MediaPlaybackStateEntity(
                mediaUri = mediaUri,
                mediaType = mediaType,
                positionMs = sanitizedPos,
                durationMs = durationMs.coerceAtLeast(0L),
                playbackSpeed = playbackSpeed.coerceIn(0.25f, 3.0f),
                updatedAtEpochMillis = clock.nowEpochMillis()
            )
        )
    }

    suspend fun getPlaybackPosition(mediaUri: String): MediaPlaybackSnapshot? = withContext(dispatchers.io) {
        val entity = mediaPlaybackDao.getByUri(mediaUri) ?: return@withContext null
        MediaPlaybackSnapshot(
            mediaUri = entity.mediaUri,
            positionMs = entity.positionMs,
            durationMs = entity.durationMs,
            playbackSpeed = entity.playbackSpeed
        )
    }

    fun observePlaylists(): Flow<List<MusicPlaylist>> = combine(
        musicPlaylistDao.observePlaylists(),
        musicPlaylistDao.observeAllPlaylistTracks()
    ) { playlists, allTracks ->
        val grouped = allTracks.groupBy { it.playlistId }
        playlists.map { pl ->
            MusicPlaylist(
                id = pl.id,
                name = pl.name,
                createdAtEpochMillis = pl.createdAtEpochMillis,
                tracks = grouped[pl.id].orEmpty().map { track ->
                    MediaAudioTrack(
                        uriString = track.trackUri,
                        title = track.title,
                        artist = track.artist,
                        album = track.album,
                        mimeType = "audio/*",
                        durationMs = track.durationMs
                    )
                }
            )
        }
    }

    suspend fun createPlaylist(name: String): AppResult<MusicPlaylist> = withContext(dispatchers.io) {
        val trimmed = name.trim()
        if (trimmed.isEmpty() || trimmed.length > 80) {
            return@withContext AppResult.Failure(AppError.Validation("Playlist name must be 1–80 characters."))
        }
        val id = UUID.randomUUID().toString()
        val now = clock.nowEpochMillis()
        musicPlaylistDao.upsertPlaylist(
            MusicPlaylistEntity(
                id = id,
                name = trimmed,
                createdAtEpochMillis = now
            )
        )
        AppResult.Success(
            MusicPlaylist(
                id = id,
                name = trimmed,
                tracks = emptyList(),
                createdAtEpochMillis = now
            )
        )
    }

    suspend fun deletePlaylist(playlistId: String): AppResult<Unit> = withContext(dispatchers.io) {
        musicPlaylistDao.deletePlaylist(playlistId)
        AppResult.Success(Unit)
    }

    suspend fun addTrackToPlaylist(playlistId: String, track: MediaAudioTrack): AppResult<Unit> =
        withContext(dispatchers.io) {
            val existing = musicPlaylistDao.getTracksForPlaylist(playlistId)
            if (existing.any { it.trackUri == track.uriString }) {
                return@withContext AppResult.Success(Unit)
            }
            val nextOrder = (existing.maxOfOrNull { it.sortOrder } ?: -1) + 1
            musicPlaylistDao.upsertTrack(
                MusicPlaylistTrackEntity(
                    playlistId = playlistId,
                    trackUri = track.uriString,
                    title = track.title,
                    artist = track.artist,
                    album = track.album,
                    durationMs = track.durationMs,
                    sortOrder = nextOrder
                )
            )
            AppResult.Success(Unit)
        }

    suspend fun removeTrackFromPlaylist(playlistId: String, trackUri: String): AppResult<Unit> =
        withContext(dispatchers.io) {
            musicPlaylistDao.removeTrackFromPlaylist(playlistId, trackUri)
            AppResult.Success(Unit)
        }

    suspend fun deleteMediaUri(uriString: String): AppResult<FileOperationResult> = withContext(dispatchers.io) {
        val uri = runCatching { Uri.parse(uriString) }.getOrNull()
            ?: return@withContext AppResult.Failure(AppError.Validation("Invalid media URI."))
        if (uri.scheme == null) {
            return@withContext AppResult.Failure(AppError.Validation("Invalid media URI."))
        }
        val res = fileManagerRepository.deleteFiles(listOf(uriString))
        if (res is AppResult.Success && res.data.succeededCount > 0) {
            mediaPlaybackDao.deleteByUri(uriString)
            evictCachedUri(uriString)
        }
        res
    }

    private fun evictCachedUri(uriString: String) {
        val prefix = "$uriString|"
        imageMetaCache.snapshot().keys.forEach { key ->
            if (key.startsWith(prefix)) imageMetaCache.remove(key)
        }
        videoMetaCache.snapshot().keys.forEach { key ->
            if (key.startsWith(prefix)) videoMetaCache.remove(key)
        }
        audioMetaCache.snapshot().keys.forEach { key ->
            if (key.startsWith(prefix)) audioMetaCache.remove(key)
        }
    }

    fun createShareImageIntent(image: MediaImageItem): Intent? {
        val uri = runCatching { Uri.parse(image.uriString) }.getOrNull() ?: return null
        val shareUri = if (uri.scheme == "file") {
            val f = uri.path?.let { File(it) } ?: return null
            runCatching {
                androidx.core.content.FileProvider.getUriForFile(
                    appContext,
                    "${appContext.packageName}.fileprovider",
                    f
                )
            }.getOrNull() ?: return null
        } else {
            uri
        }
        return Intent(Intent.ACTION_SEND).apply {
            type = image.mimeType.ifBlank { "image/*" }
            putExtra(Intent.EXTRA_STREAM, shareUri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    private fun inspectImageFromEntry(entry: LocalFileEntry): MediaImageItem? {
        val uri = runCatching { Uri.parse(entry.uriString) }.getOrNull() ?: return null
        if (!isUriReadableInternal(uri)) return null
        val album = queryAlbumName(uri) ?: inferFolderNameFromUri(uri) ?: DEFAULT_ALBUM_NAME
        val bounds = readImageBounds(uri)
        return MediaImageItem(
            uriString = entry.uriString,
            displayName = entry.displayName,
            albumName = album,
            mimeType = entry.mimeType,
            sizeBytes = entry.sizeBytes,
            widthPx = bounds.first,
            heightPx = bounds.second,
            dateModifiedEpochMillis = entry.lastModifiedEpochMillis,
            cameraModel = null,
            orientationLabel = "Normal",
            canDelete = entry.capabilities.canDelete
        )
    }

    private fun isUriReadableInternal(uri: Uri): Boolean {
        return when (uri.scheme) {
            "file" -> uri.path?.let { File(it).let { f -> f.exists() && f.isFile && f.canRead() } } ?: false
            ContentResolver.SCHEME_CONTENT -> runCatching {
                contentResolver.openAssetFileDescriptor(uri, "r")?.use { true } ?: false
            }.getOrDefault(false)
            else -> false
        }
    }

    private fun openInputStream(uri: Uri): InputStream? = when (uri.scheme) {
        "file" -> uri.path?.let { File(it) }?.takeIf { it.exists() && it.canRead() }?.inputStream()
        ContentResolver.SCHEME_CONTENT -> runCatching { contentResolver.openInputStream(uri) }.getOrNull()
        else -> null
    }

    private fun readImageBounds(uri: Uri): Pair<Int, Int> {
        return runCatching {
            openInputStream(uri)?.use { stream ->
                val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeStream(stream, null, opts)
                val w = opts.outWidth.coerceAtLeast(0)
                val h = opts.outHeight.coerceAtLeast(0)
                w to h
            } ?: (0 to 0)
        }.getOrDefault(0 to 0)
    }

    private data class ExifSummary(
        val cameraModel: String? = null,
        val orientationLabel: String? = null
    )

    private fun readExifMetadata(uri: Uri): ExifSummary {
        return runCatching {
            openInputStream(uri)?.use { stream ->
                val exif = ExifInterface(stream)
                val make = exif.getAttribute(ExifInterface.TAG_MAKE)?.trim().orEmpty()
                val model = exif.getAttribute(ExifInterface.TAG_MODEL)?.trim().orEmpty()
                val camera = when {
                    make.isNotEmpty() && model.isNotEmpty() && !model.startsWith(make, ignoreCase = true) -> "$make $model"
                    model.isNotEmpty() -> model
                    make.isNotEmpty() -> make
                    else -> null
                }
                val orientation = when (
                    exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
                ) {
                    ExifInterface.ORIENTATION_ROTATE_90 -> "90°"
                    ExifInterface.ORIENTATION_ROTATE_180 -> "180°"
                    ExifInterface.ORIENTATION_ROTATE_270 -> "270°"
                    else -> "Normal"
                }
                ExifSummary(cameraModel = camera, orientationLabel = orientation)
            } ?: ExifSummary()
        }.getOrDefault(ExifSummary())
    }

    private data class RetrievedMediaMeta(
        val title: String? = null,
        val artist: String? = null,
        val album: String? = null,
        val durationMs: Long = 0L,
        val widthPx: Int = 0,
        val heightPx: Int = 0
    )

    private fun extractMediaMetadata(uri: Uri): RetrievedMediaMeta {
        val retriever = MediaMetadataRetriever()
        return try {
            when (uri.scheme) {
                "file" -> uri.path?.let { retriever.setDataSource(it) }
                ContentResolver.SCHEME_CONTENT -> retriever.setDataSource(appContext, uri)
                else -> return RetrievedMediaMeta()
            }
            RetrievedMediaMeta(
                title = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE),
                artist = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST),
                album = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM),
                durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                    ?.toLongOrNull() ?: 0L,
                widthPx = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
                    ?.toIntOrNull() ?: 0,
                heightPx = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
                    ?.toIntOrNull() ?: 0
            )
        } catch (_: Exception) {
            RetrievedMediaMeta()
        } finally {
            runCatching { retriever.release() }
        }
    }

    private data class BasicUriInfo(
        val displayName: String,
        val mimeType: String,
        val sizeBytes: Long,
        val dateModifiedMillis: Long
    )

    private fun queryBasicUriInfo(uri: Uri, defaultMime: String): BasicUriInfo {
        if (uri.scheme == "file") {
            val f = uri.path?.let { File(it) }
            val name = f?.name ?: "media"
            val ext = name.substringAfterLast('.', "").lowercase()
            val mime = when (ext) {
                "png" -> "image/png"
                "jpg", "jpeg" -> "image/jpeg"
                "webp" -> "image/webp"
                "mp4" -> "video/mp4"
                "mkv" -> "video/x-matroska"
                "webm" -> "video/webm"
                "mp3" -> "audio/mpeg"
                "wav" -> "audio/wav"
                "m4a" -> "audio/mp4"
                "ogg" -> "audio/ogg"
                "flac" -> "audio/flac"
                else -> defaultMime
            }
            return BasicUriInfo(
                displayName = name,
                mimeType = mime,
                sizeBytes = f?.length() ?: 0L,
                dateModifiedMillis = f?.lastModified() ?: 0L
            )
        }

        var name = uri.lastPathSegment?.substringAfterLast('/') ?: "media"
        var size = 0L
        runCatching {
            contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (nameIdx >= 0) cursor.getString(nameIdx)?.takeIf { it.isNotBlank() }?.let { name = it }
                    if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) size = cursor.getLong(sizeIdx).coerceAtLeast(0L)
                }
            }
        }
        val mime = runCatching { contentResolver.getType(uri) }.getOrNull() ?: defaultMime
        return BasicUriInfo(
            displayName = name,
            mimeType = mime,
            sizeBytes = size,
            dateModifiedMillis = clock.nowEpochMillis()
        )
    }

    private fun queryAlbumName(uri: Uri): String? {
        if (uri.scheme != ContentResolver.SCHEME_CONTENT) return null
        return runCatching {
            contentResolver.query(
                uri,
                arrayOf(MediaStore.MediaColumns.BUCKET_DISPLAY_NAME),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(MediaStore.MediaColumns.BUCKET_DISPLAY_NAME)
                    if (idx >= 0) cursor.getString(idx)?.takeIf { it.isNotBlank() } else null
                } else {
                    null
                }
            }
        }.getOrNull()
    }

    private fun inferFolderNameFromUri(uri: Uri): String? {
        if (uri.scheme == "file") {
            return uri.path?.let { File(it).parentFile?.name }?.takeIf { it.isNotBlank() }
        }
        val segments = uri.pathSegments
        return if (segments.size >= 2) segments[segments.size - 2]?.takeIf { it.isNotBlank() } else null
    }

    private fun queryBatchImageMetadata(): Map<String, BatchImageMeta> {
        val result = HashMap<String, BatchImageMeta>()
        runCatching {
            val projection = arrayOf(
                MediaStore.Images.Media._ID,
                MediaStore.MediaColumns.BUCKET_DISPLAY_NAME,
                MediaStore.MediaColumns.WIDTH,
                MediaStore.MediaColumns.HEIGHT,
                MediaStore.Images.ImageColumns.ORIENTATION
            )
            contentResolver.query(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                projection,
                null,
                null,
                null
            )?.use { cursor ->
                val idIdx = cursor.getColumnIndex(MediaStore.Images.Media._ID)
                val bucketIdx = cursor.getColumnIndex(MediaStore.MediaColumns.BUCKET_DISPLAY_NAME)
                val widthIdx = cursor.getColumnIndex(MediaStore.MediaColumns.WIDTH)
                val heightIdx = cursor.getColumnIndex(MediaStore.MediaColumns.HEIGHT)
                val orientIdx = cursor.getColumnIndex(MediaStore.Images.ImageColumns.ORIENTATION)
                if (idIdx < 0) return@use

                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idIdx)
                    val uriStr = ContentUris.withAppendedId(
                        MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                        id
                    ).toString()
                    val album = if (bucketIdx >= 0) {
                        cursor.getString(bucketIdx)?.trim()?.takeIf { it.isNotEmpty() }
                    } else null
                    val w = if (widthIdx >= 0 && !cursor.isNull(widthIdx)) cursor.getInt(widthIdx).coerceAtLeast(0) else 0
                    val h = if (heightIdx >= 0 && !cursor.isNull(heightIdx)) cursor.getInt(heightIdx).coerceAtLeast(0) else 0
                    val orientDeg = if (orientIdx >= 0 && !cursor.isNull(orientIdx)) cursor.getInt(orientIdx) else 0
                    val orientLabel = when (orientDeg) {
                        90 -> "90°"
                        180 -> "180°"
                        270 -> "270°"
                        else -> "Normal"
                    }
                    result[uriStr] = BatchImageMeta(
                        albumName = album,
                        widthPx = w,
                        heightPx = h,
                        orientationLabel = orientLabel
                    )
                }
            }
        }
        return result
    }

    private fun queryBatchVideoMetadata(): Map<String, BatchVideoMeta> {
        val result = HashMap<String, BatchVideoMeta>()
        runCatching {
            val projection = arrayOf(
                MediaStore.Video.Media._ID,
                MediaStore.MediaColumns.BUCKET_DISPLAY_NAME,
                MediaStore.MediaColumns.WIDTH,
                MediaStore.MediaColumns.HEIGHT,
                MediaStore.Video.VideoColumns.DURATION
            )
            contentResolver.query(
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                projection,
                null,
                null,
                null
            )?.use { cursor ->
                val idIdx = cursor.getColumnIndex(MediaStore.Video.Media._ID)
                val bucketIdx = cursor.getColumnIndex(MediaStore.MediaColumns.BUCKET_DISPLAY_NAME)
                val widthIdx = cursor.getColumnIndex(MediaStore.MediaColumns.WIDTH)
                val heightIdx = cursor.getColumnIndex(MediaStore.MediaColumns.HEIGHT)
                val durationIdx = cursor.getColumnIndex(MediaStore.Video.VideoColumns.DURATION)
                if (idIdx < 0) return@use

                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idIdx)
                    val uriStr = ContentUris.withAppendedId(
                        MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                        id
                    ).toString()
                    val folder = if (bucketIdx >= 0) {
                        cursor.getString(bucketIdx)?.trim()?.takeIf { it.isNotEmpty() }
                    } else null
                    val w = if (widthIdx >= 0 && !cursor.isNull(widthIdx)) cursor.getInt(widthIdx).coerceAtLeast(0) else 0
                    val h = if (heightIdx >= 0 && !cursor.isNull(heightIdx)) cursor.getInt(heightIdx).coerceAtLeast(0) else 0
                    val durationMs = if (durationIdx >= 0 && !cursor.isNull(durationIdx)) {
                        cursor.getLong(durationIdx).coerceAtLeast(0L)
                    } else 0L
                    result[uriStr] = BatchVideoMeta(
                        folderName = folder,
                        widthPx = w,
                        heightPx = h,
                        durationMs = durationMs
                    )
                }
            }
        }
        return result
    }

    private fun queryBatchAudioMetadata(): Map<String, BatchAudioMeta> {
        val result = HashMap<String, BatchAudioMeta>()
        runCatching {
            val projection = arrayOf(
                MediaStore.Audio.Media._ID,
                MediaStore.Audio.AudioColumns.TITLE,
                MediaStore.Audio.AudioColumns.ARTIST,
                MediaStore.Audio.AudioColumns.ALBUM,
                MediaStore.Audio.AudioColumns.DURATION
            )
            contentResolver.query(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                projection,
                null,
                null,
                null
            )?.use { cursor ->
                val idIdx = cursor.getColumnIndex(MediaStore.Audio.Media._ID)
                val titleIdx = cursor.getColumnIndex(MediaStore.Audio.AudioColumns.TITLE)
                val artistIdx = cursor.getColumnIndex(MediaStore.Audio.AudioColumns.ARTIST)
                val albumIdx = cursor.getColumnIndex(MediaStore.Audio.AudioColumns.ALBUM)
                val durationIdx = cursor.getColumnIndex(MediaStore.Audio.AudioColumns.DURATION)
                if (idIdx < 0) return@use

                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idIdx)
                    val uriStr = ContentUris.withAppendedId(
                        MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                        id
                    ).toString()
                    val title = if (titleIdx >= 0) {
                        cursor.getString(titleIdx)?.trim()?.takeIf { it.isNotEmpty() }
                    } else null
                    val artist = if (artistIdx >= 0) {
                        cursor.getString(artistIdx)?.trim()?.takeIf {
                            it.isNotEmpty() && !it.equals("<unknown>", ignoreCase = true)
                        }
                    } else null
                    val album = if (albumIdx >= 0) {
                        cursor.getString(albumIdx)?.trim()?.takeIf {
                            it.isNotEmpty() && !it.equals("<unknown>", ignoreCase = true)
                        }
                    } else null
                    val durationMs = if (durationIdx >= 0 && !cursor.isNull(durationIdx)) {
                        cursor.getLong(durationIdx).coerceAtLeast(0L)
                    } else 0L
                    result[uriStr] = BatchAudioMeta(
                        title = title,
                        artist = artist,
                        album = album,
                        durationMs = durationMs
                    )
                }
            }
        }
        return result
    }

    companion object {
        const val MEDIA_TYPE_VIDEO = "VIDEO"
        const val MEDIA_TYPE_AUDIO = "AUDIO"
        private const val DEFAULT_ALBUM_NAME = "Gallery"
        private const val DEFAULT_VIDEO_FOLDER = "Videos"
        private const val DEFAULT_ARTIST = "Unknown Artist"
        private const val DEFAULT_MUSIC_ALBUM = "Local Library"
        private const val IMAGE_META_CACHE_MAX = 512
        private const val VIDEO_META_CACHE_MAX = 256
        private const val AUDIO_META_CACHE_MAX = 512
        private const val FALLBACK_CONCURRENCY = 6
        private const val VIDEO_RETRIEVER_CONCURRENCY = 4
        private const val DEFAULT_PAGE_SIZE = 48
    }
}
