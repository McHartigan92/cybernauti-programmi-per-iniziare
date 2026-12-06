package com.kimera.craft.formats.image

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Rect
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
@org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
class ImageOpsTest {
    private fun sample(w: Int = 400, h: Int = 200): Bitmap =
        Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.RED)
            for (x in 0 until w / 2) for (y in 0 until h) setPixel(x, y, Color.BLUE)
        }

    @Test fun rotateSwapsSides() {
        val r = ImageOps.rotate(sample(), 90)
        assertEquals(200, r.width); assertEquals(400, r.height)
    }

    @Test fun flipMirrorsHorizontally() {
        val f = ImageOps.flip(sample())
        assertEquals(Color.RED, f.getPixel(10, 10))
        assertEquals(Color.BLUE, f.getPixel(390, 10))
    }

    @Test fun cropKeepsRegionAndClampsToImage() {
        val c = ImageOps.crop(sample(), Rect(150, 50, 250, 150))
        assertEquals(100, c.width); assertEquals(100, c.height)
        assertEquals(Color.BLUE, c.getPixel(10, 10))
        assertEquals(Color.RED, c.getPixel(90, 10))
        val clamped = ImageOps.crop(sample(), Rect(350, 150, 900, 900))
        assertEquals(50, clamped.width); assertEquals(50, clamped.height)
    }

    @Test fun resizeKeepsAspect() {
        val r = ImageOps.resize(sample(), 100)
        assertEquals(100, r.width); assertEquals(50, r.height)
    }

    @Test fun encodesEveryFormatAndJpgFlattensTransparency() {
        val transparent = Bitmap.createBitmap(40, 40, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.TRANSPARENT) }
        val png = ImageOps.encode(transparent, ImageType.PNG)
        assertTrue(BitmapFactory.decodeByteArray(png, 0, png.size).hasAlpha())
        val jpg = ImageOps.encode(transparent, ImageType.JPG, 90)
        assertEquals(0xFF.toByte(), jpg[0]); assertEquals(0xD8.toByte(), jpg[1]) // intestazione JPEG
        val white = ImageOps.onWhite(transparent)
        assertFalse(Color.alpha(white.getPixel(5, 5)) < 255)
        assertEquals(Color.WHITE, white.getPixel(5, 5))
        val webp = ImageOps.encode(sample(), ImageType.WEBP, 80)
        assertEquals("RIFF", String(webp.copyOfRange(0, 4)))
    }

    @Test fun typeFromNameOrMime() {
        assertEquals(ImageType.PNG, ImageOps.typeOf("a.PNG", null))
        assertEquals(ImageType.WEBP, ImageOps.typeOf("a", "image/webp"))
        assertEquals(ImageType.JPG, ImageOps.typeOf("foto.jpeg", "image/jpeg"))
    }
}
