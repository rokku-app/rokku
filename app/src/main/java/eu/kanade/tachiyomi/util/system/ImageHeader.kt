package eu.kanade.tachiyomi.util.system

import eu.kanade.tachiyomi.util.system.ImageUtil.ImageType
import java.io.InputStream

/**
 * Finds an image's format from its first [SIZE] bytes, by the same signatures the previous native
 * decoder checked, so detection doesn't depend on the decoder library.
 */
internal object ImageHeader {

    const val SIZE = 32

    data class Info(val type: ImageType, val isAnimated: Boolean)

    fun read(stream: InputStream): ByteArray? {
        val bytes = ByteArray(SIZE)
        val length = if (stream.markSupported()) {
            stream.mark(SIZE)
            stream.read(bytes, 0, SIZE).also { stream.reset() }
        } else {
            stream.read(bytes, 0, SIZE)
        }
        return bytes.takeIf { length != -1 }
    }

    fun parse(bytes: ByteArray): Info? {
        if (bytes.size < SIZE) return null
        val b = IntArray(SIZE) { bytes[it].toInt() and 0xFF }
        return when {
            b[0] == 0xFF && b[1] == 0xD8 && b[2] == 0xFF -> Info(ImageType.JPEG, false)
            b[0] == 0x89 && b.ascii(1, "PNG") -> Info(ImageType.PNG, false)
            b.ascii(0, "RIFF") -> Info(ImageType.WEBP, isAnimatedWebp(b))
            b.ascii(0, "GIF8") -> Info(ImageType.GIF, true)
            isJxl(b) -> Info(ImageType.JXL, false)
            else -> ftypType(b)?.let { Info(it, false) }
        }
    }

    // An extended (VP8X) header carries the animation flag in bit 1 of its first byte.
    private fun isAnimatedWebp(b: IntArray): Boolean {
        return b.ascii(8, "WEBP") && b.ascii(12, "VP8X") && b[20] and 0x02 != 0
    }

    private fun isJxl(b: IntArray): Boolean {
        val container = b[0] == 0 && b[1] == 0 && b[2] == 0 && b[3] == 0x0C && b.ascii(4, "JXL ") &&
            b[8] == 0x0D && b[9] == 0x0A && b[10] == 0x87 && b[11] == 0x0A
        val codestream = b[0] == 0xFF && b[1] == 0x0A
        return container || codestream
    }

    private fun ftypType(b: IntArray): ImageType? {
        if (!b.ascii(4, "ftyp")) return null
        val boxSize = (b[0].toLong() shl 24) or (b[1].toLong() shl 16) or (b[2].toLong() shl 8) or b[3].toLong()
        val end = minOf(boxSize, SIZE.toLong()).toInt()
        var offset = 8
        while (offset + 4 <= end) {
            if (b[offset] == 'h'.code && b[offset + 1] == 'e'.code &&
                (b[offset + 2] == 'i'.code || b[offset + 2] == 'v'.code)
            ) {
                return ImageType.HEIF
            }
            if (b.ascii(offset, "avi")) return ImageType.AVIF
            offset += 4
        }
        return null
    }

    private fun IntArray.ascii(offset: Int, text: String): Boolean {
        return text.indices.all { this[offset + it] == text[it].code }
    }
}
