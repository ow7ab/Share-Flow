package com.example.shareflow.core.common

import android.content.Context
import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.util.Size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import coil.ImageLoader
import coil.compose.AsyncImage
import coil.decode.DataSource
import coil.disk.DiskCache
import coil.fetch.DrawableResult
import coil.fetch.FetchResult
import coil.fetch.Fetcher
import coil.memory.MemoryCache
import coil.request.CachePolicy
import coil.request.ImageRequest
import coil.request.Options
import coil.size.Precision
import coil.size.Scale
import coil.size.pxOrElse
import com.example.shareflow.core.designsystem.theme.ShareFlowDesign
import com.example.shareflow.core.performance.DevicePerformanceClassifier
import com.example.shareflow.core.performance.DevicePerformanceProfile
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Typed Coil model wrapper for downsampled local video thumbnails so Coil caches decoded
 * video frames in its shared RAM & disk cache without decoding full video streams on Main Thread.
 */
data class VideoThumbnailModel(
    val uriString: String,
    val targetSizePx: Int = 224,
    val lastModifiedEpochMillis: Long = 0L
)

/**
 * Adaptive high-performance Coil [ImageLoader] configuration for ShareFlow:
 * - Tier-scaled RAM memory cache (12% LOW / 18% BALANCED / 22% HIGH) to prevent GC churn & OOM.
 * - Tier-scaled disk cache (32 MB / 48 MB / 64 MB) for decoded thumbnails.
 * - Hardware bitmaps + RGB_565 default for thumbnails (50% RAM reduction vs ARGB_8888).
 * - Built-in [AndroidVideoThumbnailFetcher] for local content:// and file:// videos.
 */
object ShareFlowCoilImageLoaderFactory {

    fun create(
        context: Context,
        performanceProfile: DevicePerformanceProfile = DevicePerformanceClassifier.fromContext(context)
    ): ImageLoader {
        val appContext = context.applicationContext
        val builder = ImageLoader.Builder(appContext)
            .memoryCache {
                MemoryCache.Builder(appContext)
                    .maxSizePercent(performanceProfile.coilMemoryCachePercent)
                    .strongReferencesEnabled(true)
                    .weakReferencesEnabled(true)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(File(appContext.cacheDir, "sf_thumbnail_cache"))
                    .maxSizeBytes(performanceProfile.coilDiskCacheBytes)
                    .build()
            }
            .components {
                add(AndroidVideoThumbnailFetcher.Factory(appContext))
            }
            .bitmapConfig(Bitmap.Config.RGB_565)
            .allowHardware(true)
            .respectCacheHeaders(false)

        if (performanceProfile.thumbnailCrossfadeMs > 0) {
            builder.crossfade(performanceProfile.thumbnailCrossfadeMs)
        } else {
            builder.crossfade(false)
        }
        return builder.build()
    }
}

/**
 * Lightweight, IO-dispatched Coil [Fetcher] extracting strictly downsampled video thumbnails
 * via [android.content.ContentResolver.loadThumbnail] on API 29+ and [MediaMetadataRetriever]
 * fallback on API 24–28. Never executes disk/codec I/O on the Main Thread.
 */
class AndroidVideoThumbnailFetcher(
    private val appContext: Context,
    private val model: VideoThumbnailModel,
    private val options: Options
) : Fetcher {

    override suspend fun fetch(): FetchResult? = withContext(Dispatchers.IO) {
        kotlinx.coroutines.currentCoroutineContext().let { ctx ->
            if (!ctx[kotlinx.coroutines.Job]?.isActive.let { it != false }) {
                return@withContext null
            }
        }
        val width = options.size.width.pxOrElse { model.targetSizePx }.coerceIn(64, 512)
        val height = options.size.height.pxOrElse { model.targetSizePx }.coerceIn(64, 512)
        val uri = runCatching { Uri.parse(model.uriString) }.getOrNull() ?: return@withContext null

        val bitmap = loadViaContentResolver(uri, width, height)
            ?: loadViaMetadataRetriever(uri, width, height)
            ?: return@withContext null

        DrawableResult(
            drawable = BitmapDrawable(appContext.resources, bitmap),
            isSampled = true,
            dataSource = DataSource.DISK
        )
    }

    private fun loadViaContentResolver(uri: Uri, width: Int, height: Int): Bitmap? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null
        if (uri.scheme != "content") return null
        return runCatching {
            appContext.contentResolver.loadThumbnail(uri, Size(width, height), null)
        }.getOrNull()
    }

    private fun loadViaMetadataRetriever(uri: Uri, width: Int, height: Int): Bitmap? {
        val retriever = MediaMetadataRetriever()
        return try {
            when (uri.scheme) {
                "file" -> retriever.setDataSource(uri.path)
                else -> retriever.setDataSource(appContext, uri)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                retriever.getScaledFrameAtTime(
                    0L,
                    MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                    width,
                    height
                )
            } else {
                retriever.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
            }
        } catch (_: Throwable) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    class Factory(private val appContext: Context) : Fetcher.Factory<VideoThumbnailModel> {
        override fun create(
            data: VideoThumbnailModel,
            options: Options,
            imageLoader: ImageLoader
        ): Fetcher = AndroidVideoThumbnailFetcher(appContext, data, options)
    }
}

/**
 * Remembered, strictly downsampled Coil [ImageRequest] for scrolling lists and grids.
 * Prevents full-resolution 12MP–48MP image decoding during LazyColumn / LazyVerticalGrid scrolling.
 */
@Composable
fun rememberThumbnailImageRequest(
    uriString: String,
    targetSizePx: Int = 192,
    isVideo: Boolean = false,
    lastModifiedEpochMillis: Long = 0L
): ImageRequest {
    val context = LocalContext.current
    val perf = ShareFlowDesign.performanceProfile
    val safeSize = targetSizePx.coerceIn(64, perf.gridThumbnailMaxPx)
    val crossfadeMs = perf.thumbnailCrossfadeMs
    return remember(context, uriString, safeSize, isVideo, lastModifiedEpochMillis, crossfadeMs) {
        val data: Any = if (isVideo) {
            VideoThumbnailModel(
                uriString = uriString,
                targetSizePx = safeSize,
                lastModifiedEpochMillis = lastModifiedEpochMillis
            )
        } else {
            Uri.parse(uriString)
        }
        val cacheKey = if (isVideo) {
            "vid_${safeSize}_${lastModifiedEpochMillis}_$uriString"
        } else {
            "img_${safeSize}_${lastModifiedEpochMillis}_$uriString"
        }
        ImageRequest.Builder(context)
            .data(data)
            .size(safeSize, safeSize)
            .scale(Scale.FILL)
            .precision(Precision.INEXACT)
            .bitmapConfig(Bitmap.Config.RGB_565)
            .allowHardware(true)
            .memoryCachePolicy(CachePolicy.ENABLED)
            .diskCachePolicy(CachePolicy.ENABLED)
            .memoryCacheKey(cacheKey)
            .diskCacheKey(cacheKey)
            .apply {
                if (crossfadeMs > 0) crossfade(crossfadeMs) else crossfade(false)
            }
            .build()
    }
}

/**
 * Remembered, screen-bounded Coil [ImageRequest] for modal/detail previews (never decodes 8K raw bitmaps).
 */
@Composable
fun rememberPreviewImageRequest(
    uriString: String,
    maxSizePx: Int = 1080
): ImageRequest {
    val context = LocalContext.current
    val perf = ShareFlowDesign.performanceProfile
    val safeSize = maxSizePx.coerceIn(320, perf.previewMaxSizePx)
    val crossfadeMs = perf.thumbnailCrossfadeMs
    return remember(context, uriString, safeSize, crossfadeMs) {
        ImageRequest.Builder(context)
            .data(Uri.parse(uriString))
            .size(safeSize, safeSize)
            .scale(Scale.FIT)
            .precision(Precision.INEXACT)
            .allowHardware(true)
            .memoryCachePolicy(CachePolicy.ENABLED)
            .diskCachePolicy(CachePolicy.ENABLED)
            .memoryCacheKey("prev_${safeSize}_$uriString")
            .apply {
                if (crossfadeMs > 0) crossfade(crossfadeMs) else crossfade(false)
            }
            .build()
    }
}

/**
 * Downsampled, asynchronously decoded ShareFlow brand mark cached in [AppIconBitmapCache]
 * on [Dispatchers.IO] without forcing eager Coil [ImageLoader] / [DiskCache] initialization
 * during cold-start Frame 1 on Onboarding or Home.
 */
@Composable
fun ShareFlowBrandLogoImage(
    drawableResId: Int,
    contentDescription: String?,
    targetSize: Dp,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Fit
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val robolectric = remember { isRobolectricRuntime() }
    val targetPx = remember(density, targetSize) {
        with(density) { targetSize.roundToPx().coerceIn(32, 256) }
    }
    val cacheKey = remember(drawableResId, targetPx) {
        "brand_logo:${drawableResId}_$targetPx"
    }
    var decodedBitmap by remember(cacheKey) {
        val existing = com.example.shareflow.ui.common.AppIconBitmapCache.get(cacheKey)
        val initial = if (existing == null && robolectric) {
            decodeSampledBrandLogo(
                context = context,
                drawableResId = drawableResId,
                targetPx = targetPx
            )?.also { loaded ->
                com.example.shareflow.ui.common.AppIconBitmapCache.put(cacheKey, loaded)
            }
        } else {
            existing
        }
        mutableStateOf(initial)
    }

    if (!robolectric) {
        LaunchedEffect(context, drawableResId, targetPx, cacheKey) {
            if (decodedBitmap != null) return@LaunchedEffect
            com.example.shareflow.ui.common.AppIconBitmapCache.get(cacheKey)?.let { cached ->
                decodedBitmap = cached
                return@LaunchedEffect
            }
            val ioDispatcher = (context.applicationContext as? com.example.ShareFlowApplication)
                ?.container
                ?.dispatchers
                ?.io
                ?: Dispatchers.IO
            val loaded = withContext(ioDispatcher) {
                decodeSampledBrandLogo(
                    context = context,
                    drawableResId = drawableResId,
                    targetPx = targetPx
                )
            }
            if (loaded != null) {
                com.example.shareflow.ui.common.AppIconBitmapCache.put(cacheKey, loaded)
                decodedBitmap = loaded
            }
        }
    }

    val bitmap = decodedBitmap
    if (bitmap != null) {
        androidx.compose.foundation.Image(
            bitmap = bitmap,
            contentDescription = contentDescription,
            contentScale = contentScale,
            modifier = modifier
        )
    } else {
        androidx.compose.foundation.layout.Box(
            modifier = modifier.then(
                if (!contentDescription.isNullOrBlank()) {
                    Modifier.semantics {
                        this.contentDescription = contentDescription
                    }
                } else {
                    Modifier
                }
            )
        )
    }
}

private fun decodeSampledBrandLogo(
    context: Context,
    drawableResId: Int,
    targetPx: Int
): androidx.compose.ui.graphics.ImageBitmap? = runCatching {
    val res = context.resources
    val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
    android.graphics.BitmapFactory.decodeResource(res, drawableResId, bounds)
    var sampleSize = 1
    if (bounds.outWidth > targetPx || bounds.outHeight > targetPx) {
        val halfW = bounds.outWidth / 2
        val halfH = bounds.outHeight / 2
        while ((halfW / sampleSize) >= targetPx && (halfH / sampleSize) >= targetPx) {
            sampleSize *= 2
        }
    }
    val decodeOpts = android.graphics.BitmapFactory.Options().apply {
        inSampleSize = sampleSize
        inPreferredConfig = Bitmap.Config.ARGB_8888
    }
    val raw = android.graphics.BitmapFactory.decodeResource(res, drawableResId, decodeOpts)
        ?: return@runCatching null
    val finalBitmap = if (raw.width > (targetPx * 3) / 2 || raw.height > (targetPx * 3) / 2) {
        val scale = targetPx.toFloat() / maxOf(raw.width, raw.height).toFloat()
        val dstW = (raw.width * scale).toInt().coerceAtLeast(1)
        val dstH = (raw.height * scale).toInt().coerceAtLeast(1)
        android.graphics.Bitmap.createScaledBitmap(raw, dstW, dstH, true).also { scaled ->
            if (scaled !== raw) raw.recycle()
        }
    } else {
        raw
    }
    finalBitmap.asImageBitmap()
}.getOrNull()

