package com.oscura.app.domain.scan

import kotlin.math.atan2

/**
 * A convex quadrilateral in normalised page coordinates (`0..1` on both axes),
 * corners ordered top-left, top-right, bottom-right, bottom-left. Being
 * resolution-independent, the same quad addresses the low-resolution analysis
 * bitmap, the on-screen preview and the full-resolution page.
 */
class Quad private constructor(private val points: FloatArray) {

    init {
        require(points.size == 8) { "A quad has exactly 4 corners" }
    }

    fun x(corner: Int): Float = points[corner * 2]
    fun y(corner: Int): Float = points[corner * 2 + 1]

    /** Corner coordinates scaled to a `width` × `height` pixel space. */
    fun toPixels(width: Float, height: Float): FloatArray {
        val out = FloatArray(8)
        for (i in 0 until 4) {
            out[i * 2] = points[i * 2] * width
            out[i * 2 + 1] = points[i * 2 + 1] * height
        }
        return out
    }

    /** This quad with one [corner] moved to (`x`, `y`), clamped to the page. */
    fun withCorner(corner: Int, x: Float, y: Float): Quad {
        val moved = points.copyOf()
        moved[corner * 2] = x.coerceIn(0f, 1f)
        moved[corner * 2 + 1] = y.coerceIn(0f, 1f)
        return Quad(moved)
    }

    /**
     * The quad as seen after rotating the page 90° clockwise: (x, y) → (1−y, x),
     * with corners re-ordered so index 0 is the new top-left.
     */
    fun rotated90(): Quad {
        val rotated = FloatArray(8)
        for (i in 0 until 4) {
            rotated[i * 2] = 1f - points[i * 2 + 1]
            rotated[i * 2 + 1] = points[i * 2]
        }
        return of(rotated)
    }

    /** True when the corners form a convex, non-degenerate quadrilateral. */
    fun isConvex(): Boolean {
        var sign = 0
        for (i in 0 until 4) {
            val ax = x((i + 1) % 4) - x(i)
            val ay = y((i + 1) % 4) - y(i)
            val bx = x((i + 2) % 4) - x((i + 1) % 4)
            val by = y((i + 2) % 4) - y((i + 1) % 4)
            val cross = ax * by - ay * bx
            if (cross == 0f) return false
            val s = if (cross > 0f) 1 else -1
            if (sign == 0) sign = s else if (sign != s) return false
        }
        return true
    }

    /** Area of the quadrilateral (shoelace), in normalised units. */
    fun area(): Float {
        var sum = 0f
        for (i in 0 until 4) {
            val j = (i + 1) % 4
            sum += x(i) * y(j) - x(j) * y(i)
        }
        return kotlin.math.abs(sum) / 2f
    }

    override fun equals(other: Any?): Boolean =
        other is Quad && points.contentEquals(other.points)

    override fun hashCode(): Int = points.contentHashCode()

    override fun toString(): String =
        (0 until 4).joinToString(" ", prefix = "Quad[", postfix = "]") {
            "(%.3f,%.3f)".format(x(it), y(it))
        }

    companion object {
        /**
         * Builds a quad from 4 corners in any order, sorting them clockwise starting
         * from the top-left (smallest x+y). Input beyond `0..1` is clamped.
         */
        fun of(corners: FloatArray): Quad {
            require(corners.size == 8) { "Expected 8 floats (4 corners)" }
            var cx = 0f
            var cy = 0f
            for (i in 0 until 4) {
                cx += corners[i * 2]
                cy += corners[i * 2 + 1]
            }
            cx /= 4f
            cy /= 4f

            val order = (0 until 4).sortedBy {
                atan2(corners[it * 2 + 1] - cy, corners[it * 2] - cx)
            }
            val topLeft = order.indices.minBy {
                corners[order[it] * 2] + corners[order[it] * 2 + 1]
            }

            val out = FloatArray(8)
            for (i in 0 until 4) {
                val src = order[(topLeft + i) % 4]
                out[i * 2] = corners[src * 2].coerceIn(0f, 1f)
                out[i * 2 + 1] = corners[src * 2 + 1].coerceIn(0f, 1f)
            }
            return Quad(out)
        }

        /** The whole page minus a small [margin] — the fallback when detection is unsure. */
        fun inset(margin: Float = 0.04f): Quad = of(
            floatArrayOf(
                margin, margin,
                1f - margin, margin,
                1f - margin, 1f - margin,
                margin, 1f - margin,
            ),
        )
    }
}
