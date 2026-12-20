package eu.kanade.tachiyomi.util.system

import eu.kanade.tachiyomi.util.system.ImageUtil.ImageType
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class ImageHeaderTest {

    private fun header(hex: String): ByteArray {
        val padded = hex.padEnd(ImageHeader.SIZE * 2, '0')
        return ByteArray(ImageHeader.SIZE) { padded.substring(it * 2, it * 2 + 2).toInt(16).toByte() }
    }

    private fun parse(hex: String) = ImageHeader.parse(header(hex))

    @Test
    fun `detects jpeg`() {
        assertEquals(ImageHeader.Info(ImageType.JPEG, false), parse("ffd8ffe000104a46494600010100000100010000ffdb004300030202"))
    }

    @Test
    fun `detects png`() {
        assertEquals(ImageHeader.Info(ImageType.PNG, false), parse("89504e470d0a1a0a0000000d49484452000000c80000012c0103"))
    }

    @Test
    fun `detects still webp`() {
        assertEquals(ImageHeader.Info(ImageType.WEBP, false), parse("524946463a01000057454250565038202e0100001015009d012ac8"))
    }

    @Test
    fun `detects animated webp from its extended header`() {
        assertEquals(ImageHeader.Info(ImageType.WEBP, true), parse("52494646b802000057454250565038580a00000002000000c700002b01"))
    }

    @Test
    fun `extended webp without the animation flag is still`() {
        assertEquals(ImageHeader.Info(ImageType.WEBP, false), parse("52494646b802000057454250565038580a00000010000000c700002b01"))
    }

    @Test
    fun `detects gif as animated`() {
        assertEquals(ImageHeader.Info(ImageType.GIF, true), parse("474946383961c8002c01f0000000000000ffff21ff0b4e45545343"))
    }

    @Test
    fun `detects avif from its ftyp brand`() {
        assertEquals(ImageHeader.Info(ImageType.AVIF, false), parse("00000020667479706176696600000000617669666d6966316d696166"))
    }

    @Test
    fun `detects heif from a compatible brand`() {
        assertEquals(ImageHeader.Info(ImageType.HEIF, false), parse("000000186674797068656963000000006d69663168656963"))
        assertEquals(ImageHeader.Info(ImageType.HEIF, false), parse("00000018667479706d69663100000000686576630000000000"))
    }

    @Test
    fun `ignores brands past the ftyp box`() {
        assertNull(parse("00000010667479706d6966310000000061766966"))
    }

    @Test
    fun `detects jxl codestream and container`() {
        assertEquals(ImageHeader.Info(ImageType.JXL, false), parse("ff0a58098e0d0015880200d0c160ccc2d810"))
        assertEquals(ImageHeader.Info(ImageType.JXL, false), parse("0000000c4a584c200d0a870a"))
    }

    @Test
    fun `unknown or short data has no type`() {
        assertNull(parse("3c3f786d6c2076657273696f6e3d"))
        assertNull(ImageHeader.parse(ByteArray(8)))
    }

    @Test
    fun `reading keeps a markable stream at its start`() {
        val stream = header("ffd8ffe0").inputStream()
        ImageHeader.read(stream)
        assertEquals(0xFF, stream.read())
    }
}
