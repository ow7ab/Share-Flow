package com.example.shareflow.data.files

import android.content.ContentResolver
import android.content.ContentUris
import android.database.ContentObserver
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.webkit.MimeTypeMap
import com.example.shareflow.core.common.AppError
import com.example.shareflow.core.common.AppResult
import com.example.shareflow.core.common.SafDocumentInspector
import com.example.shareflow.domain.model.FileCapabilities
import com.example.shareflow.domain.model.FileSource
import com.example.shareflow.domain.model.LocalFileEntry
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

/**
 * Compliant MediaStore reader and ContentObserver.
 * Queries only collections accessible under Android Scoped Storage without requiring broad permissions,
 * and gracefully reports SecurityException / permission denial without crashing.
 */
class MediaStoreScanner(
    private val contentResolver: ContentResolver
) {
    private data class CollectionSpec(
        val uri: Uri,
        val isDownloadCollection: Boolean
    )

    private fun collections(): List<CollectionSpec> = buildList {
        add(CollectionSpec(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, false))
        add(CollectionSpec(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, false))
        add(CollectionSpec(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, false))
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            add(CollectionSpec(MediaStore.Downloads.EXTERNAL_CONTENT_URI, true))
        }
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
                } catch (ce: CancellationException) {
                    throw ce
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

    private fun queryCollection(
        collectionUri: Uri,
        isDownloadCollection: Boolean
    ): List<LocalFileEntry> {
        val projection = arrayOf(
            MediaStore.MediaColumns._ID,
            MediaStore.MediaColumns.DISPLAY_NAME,
            MediaStore.MediaColumns.MIME_TYPE,
            MediaStore.MediaColumns.SIZE,
            MediaStore.MediaColumns.DATE_MODIFIED
        )

        val sortOrder = "${MediaStore.MediaColumns.DATE_MODIFIED} DESC"
        val parentUriString = collectionUri.toString()
        val results = contentResolver.query(collectionUri, projection, null, null, sortOrder)?.use { cursor ->
            val list = ArrayList<LocalFileEntry>(cursor.count.coerceAtLeast(16))
            val idIdx = cursor.getColumnIndex(MediaStore.MediaColumns._ID)
            val nameIdx = cursor.getColumnIndex(MediaStore.MediaColumns.DISPLAY_NAME)
            val mimeIdx = cursor.getColumnIndex(MediaStore.MediaColumns.MIME_TYPE)
            val sizeIdx = cursor.getColumnIndex(MediaStore.MediaColumns.SIZE)
            val modIdx = cursor.getColumnIndex(MediaStore.MediaColumns.DATE_MODIFIED)

            while (cursor.moveToNext()) {
                if (idIdx < 0 || cursor.isNull(idIdx)) continue
                val id = cursor.getLong(idIdx)
                val itemUri = ContentUris.withAppendedId(collectionUri, id)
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
                val modifiedSeconds = if (modIdx >= 0 && !cursor.isNull(modIdx)) {
                    cursor.getLong(modIdx).coerceAtLeast(0L)
                } else {
                    0L
                }

                list.add(
                    LocalFileEntry(
                        uriString = itemUri.toString(),
                        displayName = name,
                        mimeType = mime,
                        sizeBytes = size,
                        lastModifiedEpochMillis = modifiedSeconds * 1000L,
                        category = SafDocumentInspector.classifyCategory(mime, name),
                        isDirectory = false,
                        parentUriString = parentUriString,
                        source = FileSource.MEDIA_STORE,
                        capabilities = MEDIA_STORE_CAPABILITIES,
                        isAccessible = true,
                        isDownload = isDownloadCollection
                    )
                )
            }
            list
        }
        return results ?: emptyList()
    }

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

    companion object {
        private val MEDIA_STORE_CAPABILITIES = FileCapabilities(
            canRead = true,
            canWrite = false,
            canRename = false,
            canDelete = true,
            canCreateChildren = false
        )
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
}
