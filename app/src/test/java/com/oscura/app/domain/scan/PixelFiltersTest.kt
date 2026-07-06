package com.oscura.app.domain.scan

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PixelFiltersTest {

    private val width = 128
    private val height = 96

    /** Left half in shadow (120), right half lit (220), sparse dark "text" strokes. */
    private fun page(): IntArray = IntArray(width * height) { i ->
        val x = i % width
        val y = i / width
        val ink = x % 16 < 2 && y % 16 < 2
        val value = when {
            ink -> 30
            x < width / 2 -> 120
            else -> 220
        }
        (0xFF shl 24) or (value shl 16) or (value shl 8) or value
    }

    private fun red(pixel: Int) = (pixel ushr 16) and 0xFF
    private fun green(pixel: Int) = (pixel ushr 8) and 0xFF
    private fun blue(pixel: Int) = pixel and 0xFF
    private fun argb(r: Int, g: Int, b: Int) = (0xFF shl 24) or (r shl 16) or (g shl 8) or b

    @Test
    fun `document filter whitens paper on both sides of a shadow`() {
        val pixels = page()
        PixelFilters.apply(ScanFilter.DOCUMENT, pixels, width, height)

        val shadowPaper = red(pixels[40 * width + 20])
        val litPaper = red(pixels[40 * width + 100])
        assertTrue("shadow paper: $shadowPaper", shadowPaper >= 215)
        assertTrue("lit paper: $litPaper", litPaper >= 215)
        // The two halves end up within a small band: the shadow is gone.
        assertTrue(kotlin.math.abs(shadowPaper - litPaper) <= 25)
    }

    @Test
    fun `document filter keeps ink dark`() {
        val pixels = page()
        PixelFilters.apply(ScanFilter.DOCUMENT, pixels, width, height)
        val ink = red(pixels[16 * width + 16])
        assertTrue("ink: $ink", ink <= 110)
    }

    /** Warm indoor light: yellowish paper must come out as neutral white. */
    @Test
    fun `document filter neutralises a colour cast`() {
        val pixels = IntArray(width * height) { i ->
            val x = i % width
            val y = i / width
            if (x % 16 < 2 && y % 16 < 2) argb(35, 32, 25) else argb(232, 224, 178)
        }
        PixelFilters.apply(ScanFilter.DOCUMENT, pixels, width, height)

        val paper = pixels[40 * width + 20]
        assertTrue("paper red: ${red(paper)}", red(paper) >= 240)
        assertTrue("paper green: ${green(paper)}", green(paper) >= 240)
        assertTrue("paper blue: ${blue(paper)}", blue(paper) >= 240)
        // The yellow cast is gone: channels land together.
        assertTrue(kotlin.math.abs(red(paper) - blue(paper)) <= 8)
    }

    /** A blown specular highlight on grey paper: both must land on the same white. */
    @Test
    fun `document filter melts glare into the paper`() {
        val pixels = IntArray(width * height) { i ->
            val x = i % width
            val value = if (x >= width / 2) 254 else 205
            argb(value, value, value)
        }
        PixelFilters.apply(ScanFilter.DOCUMENT, pixels, width, height)

        val paperCore = red(pixels[40 * width + 20])
        val glareCore = red(pixels[40 * width + 110])
        assertTrue("paper: $paperCore", paperCore >= 245)
        assertTrue("glare: $glareCore", glareCore >= 245)
        assertTrue(kotlin.math.abs(paperCore - glareCore) <= 10)
    }

    @Test
    fun `mono filter separates paper and ink almost binarily`() {
        val pixels = page()
        PixelFilters.apply(ScanFilter.MONO, pixels, width, height)
        assertTrue(red(pixels[40 * width + 20]) >= 245)
        assertTrue(red(pixels[16 * width + 16]) <= 10)
    }

    @Test
    fun `original filter is a no-op`() {
        val pixels = page()
        val reference = pixels.copyOf()
        PixelFilters.apply(ScanFilter.ORIGINAL, pixels, width, height)
        assertArrayEquals(reference, pixels)
    }
}
