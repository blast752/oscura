package com.oscura.app.domain.scan

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class QuadTest {

    @Test
    fun `corners are ordered clockwise from top-left regardless of input order`() {
        val quad = Quad.of(
            floatArrayOf(
                0.9f, 0.8f,   // BR
                0.1f, 0.1f,   // TL
                0.15f, 0.85f, // BL
                0.88f, 0.12f, // TR
            ),
        )
        assertEquals(0.1f, quad.x(0), 1e-6f)
        assertEquals(0.1f, quad.y(0), 1e-6f)
        assertEquals(0.88f, quad.x(1), 1e-6f)
        assertEquals(0.9f, quad.x(2), 1e-6f)
        assertEquals(0.15f, quad.x(3), 1e-6f)
    }

    @Test
    fun `rotating the page clockwise moves the old bottom-left into top-left`() {
        val quad = Quad.of(
            floatArrayOf(0.1f, 0.2f, 0.9f, 0.2f, 0.9f, 0.7f, 0.1f, 0.7f),
        )
        val rotated = quad.rotated90()
        // (x, y) -> (1 - y, x): old BL (0.1, 0.7) -> (0.3, 0.1), the new top-left.
        assertEquals(0.3f, rotated.x(0), 1e-5f)
        assertEquals(0.1f, rotated.y(0), 1e-5f)
        assertTrue(rotated.isConvex())
        assertEquals(quad.area(), rotated.area(), 1e-5f)
    }

    @Test
    fun `moving a corner clamps to the page and can break convexity`() {
        val quad = Quad.inset(0.1f)
        val clamped = quad.withCorner(0, -0.5f, 0.5f)
        assertEquals(0f, clamped.x(0), 1e-6f)

        // Dragging the top-left far past the opposite side makes the quad invalid.
        val crossed = quad.withCorner(0, 1f, 1f)
        assertFalse(crossed.isConvex())
    }

    @Test
    fun `inset quad has the expected area`() {
        assertEquals(0.64f, Quad.inset(0.1f).area(), 1e-5f)
        assertTrue(Quad.inset().isConvex())
    }
}
