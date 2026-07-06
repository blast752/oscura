package com.oscura.app.domain.scan

import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/**
 * The detector is exercised on synthetic photos: a bright "sheet" polygon on a dark
 * table. Corners must be recovered within a few pixels — the precision the corner
 * editor then only needs to fine-tune.
 */
class QuadDetectionTest {

    private val width = 400
    private val height = 300

    @Test
    fun `recovers a tilted document within tolerance`() {
        val expected = floatArrayOf(60f, 40f, 340f, 55f, 330f, 260f, 70f, 245f)
        val quad = QuadDetection.detect(synthesise(expected), width, height)
        assertNotNull("expected a quad", quad)
        assertCornersClose(expected, quad!!)
    }

    @Test
    fun `recovers an axis-aligned document`() {
        val expected = floatArrayOf(50f, 30f, 350f, 30f, 350f, 270f, 50f, 270f)
        val quad = QuadDetection.detect(synthesise(expected), width, height)
        assertNotNull(quad)
        assertCornersClose(expected, quad!!)
    }

    @Test
    fun `uniform image yields nothing`() {
        assertNull(QuadDetection.detect(IntArray(width * height) { 128 }, width, height))
    }

    @Test
    fun `noise without structure yields nothing`() {
        val random = java.util.Random(42)
        val noise = IntArray(width * height) { 100 + random.nextInt(12) }
        assertNull(QuadDetection.detect(noise, width, height))
    }

    // ---- Helpers ------------------------------------------------------------------

    /** Dark background, bright convex polygon given by [corners] (TL, TR, BR, BL). */
    private fun synthesise(corners: FloatArray): IntArray {
        val luma = IntArray(width * height) { 40 }
        for (y in 0 until height) {
            for (x in 0 until width) {
                if (inside(x + 0.5f, y + 0.5f, corners)) luma[y * width + x] = 215
            }
        }
        return luma
    }

    /** Ray-casting point-in-polygon for the 4-gon. */
    private fun inside(x: Float, y: Float, c: FloatArray): Boolean {
        var crossings = 0
        for (i in 0 until 4) {
            val j = (i + 1) % 4
            val x1 = c[i * 2]
            val y1 = c[i * 2 + 1]
            val x2 = c[j * 2]
            val y2 = c[j * 2 + 1]
            if ((y1 > y) != (y2 > y)) {
                val atX = x1 + (y - y1) / (y2 - y1) * (x2 - x1)
                if (x < atX) crossings++
            }
        }
        return crossings % 2 == 1
    }

    private fun assertCornersClose(expected: FloatArray, quad: Quad, tolerancePx: Float = 10f) {
        val actual = quad.toPixels(width.toFloat(), height.toFloat())
        for (i in 0 until 4) {
            val dx = abs(actual[i * 2] - expected[i * 2])
            val dy = abs(actual[i * 2 + 1] - expected[i * 2 + 1])
            assertTrue(
                "corner $i off by ($dx, $dy): expected " +
                    "(${expected[i * 2]}, ${expected[i * 2 + 1]}) got (${actual[i * 2]}, ${actual[i * 2 + 1]})",
                dx <= tolerancePx && dy <= tolerancePx,
            )
        }
    }
}
