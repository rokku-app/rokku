package eu.kanade.tachiyomi.util

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorSpace
import java.io.IOException
import java.io.InputStream
import ca.mpreg.imagedecoder.ImageDecoder as NativeImageDecoder

/**
 * Lets extensions decode images with the app's own decoder, for formats Android can't decode on every
 * version (AVIF, JPEG XL, HEIF).
 */
@Suppress("UNUSED")
object ImageDecoder {

    /**
     * Decodes an image, or the first frame of an animated one. Blocking.
     *
     * @since tachiyomix 1.7
     * @param stream the encoded image, read to the end. The caller closes it.
     * @return a new sRGB [Bitmap.Config.ARGB_8888] bitmap, recycled by the caller.
     * @throws IOException if the image can't be decoded.
     */
    fun decode(stream: InputStream): Bitmap = try {
        NativeImageDecoder.open(stream).use { it.decodeToBitmap(null, 1) }.toSrgb()
    } catch (e: IOException) {
        throw e
    } catch (e: Exception) {
        throw IOException(e)
    }

    private fun Bitmap.toSrgb(): Bitmap {
        val srgb = ColorSpace.get(ColorSpace.Named.SRGB)
        if (config == Bitmap.Config.ARGB_8888 && colorSpace == srgb) return this
        return try {
            Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888, true, srgb)
                .also { Canvas(it).drawBitmap(this, 0f, 0f, null) }
        } finally {
            recycle()
        }
    }
}
