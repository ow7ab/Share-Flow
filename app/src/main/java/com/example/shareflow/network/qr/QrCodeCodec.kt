package com.example.shareflow.network.qr

import android.graphics.Bitmap
import android.graphics.Color
import android.os.Build
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.EncodeHintType
import com.google.zxing.LuminanceSource
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.Result
import com.google.zxing.common.GlobalHistogramBinarizer
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import kotlin.math.abs

/**
 * Pure ISO/IEC 18004 QR bit matrix suitable for crisp vector rendering on Jetpack Compose Canvas.
 */
data class QrCodeMatrix(
    val width: Int,
    val height: Int,
    val modules: BooleanArray
) {
    fun get(x: Int, y: Int): Boolean = modules[y * width + x]

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is QrCodeMatrix) return false
        return width == other.width && height == other.height && modules.contentEquals(other.modules)
    }

    override fun hashCode(): Int {
        var result = width
        result = 31 * result + height
        result = 31 * result + modules.contentHashCode()
        return result
    }
}

/**
 * Decoded QR payload with optional normalized bounding width (`0f..1f`) for distant auto-zoom hints.
 */
data class QrDecodeResult(
    val text: String,
    val boundingWidthFraction: Float? = null
)

/**
 * High-speed offline ISO/IEC 18004 QR code encoder and YUV/Bitmap decoder backed by ZXing Core.
 * Requires zero native `.so` binaries, zero internet connectivity, and zero Google Play Services.
 */
object QrCodeCodec {

    private const val ISO_QUIET_ZONE_MODULES = 4
    private const val MIN_MODULE_SIZE_PX = 4
    private const val MAX_BITMAP_DECODE_DIM_PX = 2048
    private const val UPSCALE_FALLBACK_THRESHOLD_PX = 420

    private val encodeHints: Map<EncodeHintType, Any> = mapOf(
        EncodeHintType.CHARACTER_SET to "UTF-8",
        EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M,
        EncodeHintType.MARGIN to ISO_QUIET_ZONE_MODULES
    )

    private val decodeHints: Map<DecodeHintType, Any> = mapOf(
        DecodeHintType.POSSIBLE_FORMATS to listOf(BarcodeFormat.QR_CODE),
        DecodeHintType.CHARACTER_SET to "UTF-8",
        DecodeHintType.TRY_HARDER to true,
        DecodeHintType.ALSO_INVERTED to true
    )

    private val pureDecodeHints: Map<DecodeHintType, Any> = mapOf(
        DecodeHintType.POSSIBLE_FORMATS to listOf(BarcodeFormat.QR_CODE),
        DecodeHintType.CHARACTER_SET to "UTF-8",
        DecodeHintType.PURE_BARCODE to true
    )

    private val threadLocalQrReader = ThreadLocal.withInitial { QRCodeReader() }

    fun encodeQrMatrix(payload: String): QrCodeMatrix? {
        if (payload.isBlank()) return null
        return runCatching {
            val bitMatrix = QRCodeWriter().encode(
                payload,
                BarcodeFormat.QR_CODE,
                0,
                0,
                encodeHints
            )
            val width = bitMatrix.width
            val height = bitMatrix.height
            val modules = BooleanArray(width * height)
            for (y in 0 until height) {
                for (x in 0 until width) {
                    modules[y * width + x] = bitMatrix.get(x, y)
                }
            }
            QrCodeMatrix(width = width, height = height, modules = modules)
        }.getOrNull()
    }

    fun decodeFromYuvLuminance(
        yPlaneData: ByteArray,
        width: Int,
        height: Int
    ): String? = decodeFromYuvLuminanceDetailed(
        yPlaneData = yPlaneData,
        width = width,
        height = height,
        rowStride = width
    )?.text

    /**
     * Decodes a QR code directly from a CameraX Y-plane luminance buffer with stride awareness,
     * fast center-crop pass, full-frame fallback, and inverted/histogram binarizer resilience.
     */
    fun decodeFromYuvLuminanceDetailed(
        yPlaneData: ByteArray,
        width: Int,
        height: Int,
        rowStride: Int = width
    ): QrDecodeResult? {
        if (width <= 0 || height <= 0 || rowStride < width) return null
        val requiredBytes = rowStride * (height - 1) + width
        if (yPlaneData.size < requiredBytes) return null

        val reader = threadLocalQrReader.get() ?: QRCodeReader()

        // 1. Fast center-region pass matching the on-screen viewfinder (reduces binarization work)
        val cropSide = (minOf(width, height) * 0.72f).toInt().coerceAtLeast(120)
        if (cropSide < width && cropSide < height) {
            val left = ((width - cropSide) / 2).coerceAtLeast(0)
            val top = ((height - cropSide) / 2).coerceAtLeast(0)
            val croppedSource = PlanarYUVLuminanceSource(
                yPlaneData,
                rowStride,
                height,
                left,
                top,
                cropSide,
                cropSide,
                false
            )
            decodeWithFallbacks(reader, croppedSource, allowPureBarcode = false)?.let { result ->
                return QrDecodeResult(
                    text = result.text,
                    boundingWidthFraction = estimateBoundingWidthFraction(result, width)
                )
            }
        }

        // 2. Full-frame pass for off-center or tilted QR codes
        val fullSource = PlanarYUVLuminanceSource(
            yPlaneData,
            rowStride,
            height,
            0,
            0,
            width,
            height,
            false
        )
        val fullResult = decodeWithFallbacks(reader, fullSource, allowPureBarcode = false) ?: return null
        return QrDecodeResult(
            text = fullResult.text,
            boundingWidthFraction = estimateBoundingWidthFraction(fullResult, width)
        )
    }

    /**
     * Renders an offline UTF-8 ISO/IEC 18004 QR bitmap with an integer module size and 4-module
     * quiet zone so dense ShareFlow V3 pairing URIs always stay crisp and cleanly decodable.
     */
    fun renderQrBitmap(
        payload: String,
        sizePx: Int = 900,
        foregroundColor: Int = Color.rgb(11, 26, 60),
        backgroundColor: Int = Color.WHITE
    ): Bitmap? {
        if (payload.isBlank() || sizePx <= 0) return null
        return runCatching {
            val rawMatrix = QRCodeWriter().encode(
                payload,
                BarcodeFormat.QR_CODE,
                0,
                0,
                encodeHints
            )
            val modulesW = rawMatrix.width
            val modulesH = rawMatrix.height
            val maxModules = maxOf(modulesW, modulesH)
            if (maxModules <= 0) return@runCatching null

            val minReadableSize = maxModules * MIN_MODULE_SIZE_PX
            val targetSize = maxOf(sizePx, minReadableSize)
            val modulePx = (targetSize / maxModules).coerceAtLeast(MIN_MODULE_SIZE_PX)
            val qrDrawW = modulesW * modulePx
            val qrDrawH = modulesH * modulePx
            val outSize = maxOf(targetSize, maxOf(qrDrawW, qrDrawH))
            val offsetX = (outSize - qrDrawW) / 2
            val offsetY = (outSize - qrDrawH) / 2

            val pixels = IntArray(outSize * outSize) { backgroundColor }
            for (my in 0 until modulesH) {
                val baseY = offsetY + my * modulePx
                for (mx in 0 until modulesW) {
                    if (!rawMatrix.get(mx, my)) continue
                    val baseX = offsetX + mx * modulePx
                    for (dy in 0 until modulePx) {
                        val rowStart = (baseY + dy) * outSize + baseX
                        for (dx in 0 until modulePx) {
                            pixels[rowStart + dx] = foregroundColor
                        }
                    }
                }
            }

            Bitmap.createBitmap(outSize, outSize, Bitmap.Config.ARGB_8888).apply {
                setPixels(pixels, 0, outSize, 0, 0, outSize, outSize)
            }
        }.getOrNull()
    }

    /**
     * Decodes a QR payload from a [Bitmap] with resilience for high-density V3 QR matrices,
     * pure unskewed QR PNGs, rotated gallery photos, and bounded memory usage.
     */
    fun decodeFromBitmap(bitmap: Bitmap?): String? {
        if (bitmap == null || bitmap.isRecycled) return null
        val srcW = bitmap.width
        val srcH = bitmap.height
        if (srcW <= 0 || srcH <= 0) return null

        var tempBitmap: Bitmap? = null
        return try {
            var working = bitmap
            val maxDim = maxOf(srcW, srcH)
            if (maxDim > MAX_BITMAP_DECODE_DIM_PX) {
                val scale = MAX_BITMAP_DECODE_DIM_PX.toFloat() / maxDim.toFloat()
                val scaledW = (srcW * scale).toInt().coerceAtLeast(1)
                val scaledH = (srcH * scale).toInt().coerceAtLeast(1)
                tempBitmap = Bitmap.createScaledBitmap(bitmap, scaledW, scaledH, false)
                working = tempBitmap
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && bitmap.config == Bitmap.Config.HARDWARE) {
                tempBitmap = bitmap.copy(Bitmap.Config.ARGB_8888, false)
                if (tempBitmap != null) {
                    working = tempBitmap
                }
            }

            val width = working.width
            val height = working.height
            if (width <= 0 || height <= 0) return null

            val pixels = IntArray(width * height)
            working.getPixels(pixels, 0, width, 0, 0, width, height)

            val reader = threadLocalQrReader.get() ?: QRCodeReader()
            val primarySource = RGBLuminanceSource(width, height, pixels)
            decodeWithFallbacks(reader, primarySource, allowPureBarcode = true)?.text?.let {
                return it
            }

            // High-density Version 16+ QR codes with dense cryptographic data can occasionally trigger
            // false finder candidates in ZXing's horizontal row scan order; rotating 90 deg changes
            // scan order and resolves rotated/padded gallery captures cleanly.
            val rot90 = rotateClockwise90(pixels, width, height)
            decodeWithFallbacks(
                reader,
                RGBLuminanceSource(height, width, rot90),
                allowPureBarcode = false
            )?.text?.let { return it }

            // Low-resolution bitmap fallback: 2x nearest-neighbor upscale helps HybridBinarizer 8x8 blocks.
            if (minOf(width, height) < UPSCALE_FALLBACK_THRESHOLD_PX) {
                val upW = width * 2
                val upH = height * 2
                val upscaled = upscale2xNearest(pixels, width, height)
                decodeWithFallbacks(
                    reader,
                    RGBLuminanceSource(upW, upH, upscaled),
                    allowPureBarcode = true
                )?.text?.let { return it }
            }

            null
        } catch (_: Throwable) {
            null
        } finally {
            if (tempBitmap != null && tempBitmap !== bitmap && !tempBitmap.isRecycled) {
                tempBitmap.recycle()
            }
        }
    }

    private fun decodeWithFallbacks(
        reader: QRCodeReader,
        source: LuminanceSource,
        allowPureBarcode: Boolean
    ): Result? {
        val hybridResult = tryDecode(reader, BinaryBitmap(HybridBinarizer(source)), decodeHints)
        if (hybridResult != null && !hybridResult.text.isNullOrBlank()) {
            return hybridResult
        }

        val histogramResult = tryDecode(reader, BinaryBitmap(GlobalHistogramBinarizer(source)), decodeHints)
        if (histogramResult != null && !histogramResult.text.isNullOrBlank()) {
            return histogramResult
        }

        if (allowPureBarcode) {
            val pureHybrid = tryDecode(reader, BinaryBitmap(HybridBinarizer(source)), pureDecodeHints)
            if (pureHybrid != null && !pureHybrid.text.isNullOrBlank()) {
                return pureHybrid
            }
            val pureHistogram = tryDecode(reader, BinaryBitmap(GlobalHistogramBinarizer(source)), pureDecodeHints)
            if (pureHistogram != null && !pureHistogram.text.isNullOrBlank()) {
                return pureHistogram
            }
        }

        return null
    }

    private fun tryDecode(
        reader: QRCodeReader,
        binaryBitmap: BinaryBitmap,
        hints: Map<DecodeHintType, Any>
    ): Result? = try {
        reader.decode(binaryBitmap, hints)
    } catch (_: Throwable) {
        null
    } finally {
        reader.reset()
    }

    private fun rotateClockwise90(pixels: IntArray, width: Int, height: Int): IntArray {
        val rotated = IntArray(width * height)
        for (y in 0 until height) {
            val rowOffset = y * width
            val dstCol = height - 1 - y
            for (x in 0 until width) {
                rotated[x * height + dstCol] = pixels[rowOffset + x]
            }
        }
        return rotated
    }

    private fun upscale2xNearest(pixels: IntArray, width: Int, height: Int): IntArray {
        val upW = width * 2
        val out = IntArray(upW * height * 2)
        for (y in 0 until height) {
            val srcRow = y * width
            val dstRow0 = (y * 2) * upW
            val dstRow1 = dstRow0 + upW
            for (x in 0 until width) {
                val p = pixels[srcRow + x]
                val dx = x * 2
                out[dstRow0 + dx] = p
                out[dstRow0 + dx + 1] = p
                out[dstRow1 + dx] = p
                out[dstRow1 + dx + 1] = p
            }
        }
        return out
    }

    private fun estimateBoundingWidthFraction(result: Result, frameWidth: Int): Float? {
        val points = result.resultPoints ?: return null
        if (points.size < 2 || frameWidth <= 0) return null
        var minX = Float.MAX_VALUE
        var maxX = Float.MIN_VALUE
        for (point in points) {
            if (point != null) {
                if (point.x < minX) minX = point.x
                if (point.x > maxX) maxX = point.x
            }
        }
        if (minX == Float.MAX_VALUE || maxX == Float.MIN_VALUE) return null
        val span = abs(maxX - minX)
        return (span / frameWidth.toFloat()).takeIf { it > 0f && it <= 1f }
    }
}
