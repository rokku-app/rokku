package eu.kanade.tachiyomi.data.coil

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Rect
import android.os.Build
import ca.mpreg.imagedecoder.ImageDecoder
import coil3.ImageLoader
import coil3.asImage
import coil3.decode.DecodeResult
import coil3.decode.DecodeUtils
import coil3.decode.Decoder
import coil3.decode.ImageSource
import coil3.fetch.SourceFetchResult
import coil3.request.Options
import coil3.request.bitmapConfig
import com.davemorrissey.labs.subscaleview.CropBorders
import eu.kanade.tachiyomi.util.system.ImageUtil
import okio.BufferedSource
import kotlin.math.ceil
import kotlin.math.sqrt

/**
 * A [Decoder] that uses [ImageDecoder] to decode images that is not supported by the system.
 */
class TachiyomiImageDecoder(private val resources: ImageSource, private val options: Options) : Decoder {

    override suspend fun decode(): DecodeResult {
        val source = checkNotNull(resources.sourceOrNull()) { "Failed to initialize decoder." }
        val decoded = source.use {
            try {
                decodeWithLibrary(it)
            } catch (e: ImageDecoder.OutOfMemoryException) {
                throw e
            } catch (e: ImageDecoder.DecodeException) {
                decodeWithSystem(it) ?: throw e
            }
        }

        var bitmap = decoded.bitmap
        if (
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            options.bitmapConfig == Bitmap.Config.HARDWARE &&
            !ImageUtil.isHardwareThresholdExceeded(bitmap)
        ) {
            val hwBitmap = bitmap.copy(Bitmap.Config.HARDWARE, false)
            if (hwBitmap != null) {
                bitmap.recycle()
                bitmap = hwBitmap
            }
        }

        return DecodeResult(
            image = bitmap.asImage(),
            isSampled = decoded.sampleSize > 1,
        )
    }

    private fun decodeWithLibrary(source: BufferedSource): Decoded {
        return ImageDecoder.open(source.peek().inputStream()).use { decoder ->
            val content = if (options.cropBorders && !decoder.isHdr) findContent(decoder) else null
            val srcWidth = content?.width() ?: decoder.width
            val srcHeight = content?.height() ?: decoder.height
            val sampleSize = sampleSize(srcWidth, srcHeight)
            Decoded(decoder.decodeToBitmap(content, sampleSize), sampleSize)
        }
    }

    // Formats Android decodes itself still open if the library rejects a damaged file.
    private fun decodeWithSystem(source: BufferedSource): Decoded? {
        when (ImageUtil.findImageType { source.peek().inputStream() }) {
            ImageUtil.ImageType.JPEG, ImageUtil.ImageType.PNG, ImageUtil.ImageType.WEBP, ImageUtil.ImageType.GIF -> Unit
            else -> return null
        }
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeStream(source.peek().inputStream(), null, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        val sampleSize = sampleSize(bounds.outWidth, bounds.outHeight)
        val bitmap = BitmapFactory.decodeStream(
            source.peek().inputStream(),
            null,
            BitmapFactory.Options().apply { inSampleSize = sampleSize },
        ) ?: return null
        return Decoded(bitmap, sampleSize)
    }

    private fun sampleSize(srcWidth: Int, srcHeight: Int): Int {
        return DecodeUtils.calculateInSampleSize(
            srcWidth = srcWidth,
            srcHeight = srcHeight,
            dstWidth = options.size.widthPx(options.scale) { srcWidth },
            dstHeight = options.size.heightPx(options.scale) { srcHeight },
            scale = options.scale,
        )
    }

    /**
     * Finds the page's content without its borders on a shrunk copy, the same way the reader's
     * subsampling view does, or null if there is nothing to crop.
     */
    private fun findContent(decoder: ImageDecoder): Rect? {
        val sample = ceil(sqrt(decoder.width.toDouble() * decoder.height / BORDER_PIXELS)).toInt().coerceAtLeast(1)
        val (borders, width, height) = decoder.decode(null, sample).use { frame ->
            Triple(CropBorders.findCropBorders(frame.toByteArray(), frame.width, frame.height), frame.width, frame.height)
        }
        if (borders.size < 4) return null
        val (left, top, w, h) = borders
        if (w <= 0 || h <= 0 || left < 0 || top < 0 || left + w > width || top + h > height) return null
        // One sampled pixel wider each way, so gaps between samples never cut content.
        val slack = if (sample > 1) 1 else 0
        val rect = Rect(
            ((left - slack).coerceAtLeast(0).toLong() * sample).toInt(),
            ((top - slack).coerceAtLeast(0).toLong() * sample).toInt(),
            ((left + w + slack).toLong() * sample).coerceAtMost(decoder.width.toLong()).toInt(),
            ((top + h + slack).toLong() * sample).coerceAtMost(decoder.height.toLong()).toInt(),
        )
        return rect.takeUnless { it.isEmpty || (it.width() == decoder.width && it.height() == decoder.height) }
    }

    private class Decoded(val bitmap: Bitmap, val sampleSize: Int)

    class Factory : Decoder.Factory {

        override fun create(result: SourceFetchResult, options: Options, imageLoader: ImageLoader): Decoder? {
            if (isApplicable(result.source.source()) ||
                options.customDecoder
            ) {
                return TachiyomiImageDecoder(result.source, options)
            }
            return null
        }

        private fun isApplicable(source: BufferedSource): Boolean {
            val type = source.peek().inputStream().use {
                ImageUtil.findImageType(it)
            }
            return when (type) {
                ImageUtil.ImageType.AVIF, ImageUtil.ImageType.JXL, ImageUtil.ImageType.HEIF -> true
                else -> false
            }
        }

        override fun equals(other: Any?) = other is Factory

        override fun hashCode() = javaClass.hashCode()
    }
}

// Border detection runs on a copy shrunk to about this many pixels (16 MB of RGBA).
private const val BORDER_PIXELS = 4_000_000.0
