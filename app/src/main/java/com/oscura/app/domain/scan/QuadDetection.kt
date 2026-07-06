package com.oscura.app.domain.scan

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Finds the document quadrilateral in a page photo, operating on a small grayscale
 * raster (the *analysis* image, ≲400 px). The classic pipeline, tuned for paper:
 *
 *  1. box blur, then Sobel gradients;
 *  2. an adaptive magnitude threshold keeps the strongest ~8% of pixels as edges;
 *  3. a **gradient-guided Hough transform** votes each edge pixel only near its own
 *     gradient direction, giving clean line peaks at a fraction of the cost;
 *  4. the strongest lines split into two roughly perpendicular families; every
 *     side-pair combination is intersected, validated (convex, plausible area and
 *     proportions) and scored by vote mass × covered area.
 *
 * Returns `null` when nothing convincing is found — callers fall back to
 * [Quad.inset], and the user can always adjust the corners by hand.
 */
object QuadDetection {

    private const val THETA_BINS = 180
    private const val RHO_STEP = 2f
    private const val GRADIENT_WINDOW_DEG = 5
    private const val EDGE_FRACTION = 0.08f
    private const val MIN_EDGE_MAGNITUDE = 60
    private const val MAX_PEAKS = 14
    private const val FAMILY_SPREAD_DEG = 30
    private const val MIN_AREA = 0.18f
    private const val MAX_SIDE_RATIO = 3.5f

    fun detect(luma: IntArray, width: Int, height: Int): Quad? {
        if (width < 32 || height < 32 || luma.size < width * height) return null

        val blurred = boxBlur(luma, width, height)
        val gx = IntArray(width * height)
        val gy = IntArray(width * height)
        sobel(blurred, width, height, gx, gy)

        val threshold = edgeThreshold(gx, gy, width, height)
        val peaks = houghPeaks(gx, gy, width, height, threshold) ?: return null
        return bestQuad(peaks, width, height)
    }

    // ---- Edges ------------------------------------------------------------------

    private fun boxBlur(src: IntArray, width: Int, height: Int): IntArray {
        val out = IntArray(width * height)
        for (y in 0 until height) {
            val y0 = (y - 1).coerceAtLeast(0) * width
            val y1 = y * width
            val y2 = (y + 1).coerceAtMost(height - 1) * width
            for (x in 0 until width) {
                val x0 = (x - 1).coerceAtLeast(0)
                val x2 = (x + 1).coerceAtMost(width - 1)
                out[y1 + x] = (
                    src[y0 + x0] + src[y0 + x] + src[y0 + x2] +
                        src[y1 + x0] + src[y1 + x] + src[y1 + x2] +
                        src[y2 + x0] + src[y2 + x] + src[y2 + x2]
                    ) / 9
            }
        }
        return out
    }

    private fun sobel(src: IntArray, width: Int, height: Int, gx: IntArray, gy: IntArray) {
        for (y in 1 until height - 1) {
            val up = (y - 1) * width
            val mid = y * width
            val down = (y + 1) * width
            for (x in 1 until width - 1) {
                val tl = src[up + x - 1]
                val tc = src[up + x]
                val tr = src[up + x + 1]
                val ml = src[mid + x - 1]
                val mr = src[mid + x + 1]
                val bl = src[down + x - 1]
                val bc = src[down + x]
                val br = src[down + x + 1]
                gx[mid + x] = (tr + 2 * mr + br) - (tl + 2 * ml + bl)
                gy[mid + x] = (bl + 2 * bc + br) - (tl + 2 * tc + tr)
            }
        }
    }

    /** Magnitude above which a pixel counts as an edge: keeps the top [EDGE_FRACTION]. */
    private fun edgeThreshold(gx: IntArray, gy: IntArray, width: Int, height: Int): Int {
        val histogram = IntArray(2048)
        for (i in 0 until width * height) {
            val mag = (abs(gx[i]) + abs(gy[i])).coerceAtMost(2047)
            histogram[mag]++
        }
        val target = (width * height * EDGE_FRACTION).toInt()
        var seen = 0
        for (mag in 2047 downTo 1) {
            seen += histogram[mag]
            if (seen >= target) return mag.coerceAtLeast(MIN_EDGE_MAGNITUDE)
        }
        return MIN_EDGE_MAGNITUDE
    }

    // ---- Hough ---------------------------------------------------------------------

    private class Line(val theta: Int, val rho: Float, val votes: Int)

    private fun houghPeaks(
        gx: IntArray,
        gy: IntArray,
        width: Int,
        height: Int,
        threshold: Int,
    ): List<Line>? {
        val diagonal = hypot(width.toFloat(), height.toFloat())
        val rhoBins = (2 * diagonal / RHO_STEP).toInt() + 2
        val accumulator = IntArray(THETA_BINS * rhoBins)
        val cosTable = FloatArray(THETA_BINS) { cos(Math.toRadians(it.toDouble())).toFloat() }
        val sinTable = FloatArray(THETA_BINS) { sin(Math.toRadians(it.toDouble())).toFloat() }

        for (y in 1 until height - 1) {
            val row = y * width
            for (x in 1 until width - 1) {
                val i = row + x
                val magnitude = abs(gx[i]) + abs(gy[i])
                if (magnitude < threshold) continue
                // The line's normal is the gradient direction: vote only around it.
                val gradientDeg = Math.toDegrees(atan2(gy[i].toDouble(), gx[i].toDouble())).roundToInt()
                val weight = 1 + magnitude / 256
                for (offset in -GRADIENT_WINDOW_DEG..GRADIENT_WINDOW_DEG) {
                    val theta = ((gradientDeg + offset) % THETA_BINS + THETA_BINS) % THETA_BINS
                    val rho = x * cosTable[theta] + y * sinTable[theta]
                    val rhoIndex = ((rho + diagonal) / RHO_STEP).toInt().coerceIn(0, rhoBins - 1)
                    accumulator[theta * rhoBins + rhoIndex] += weight
                }
            }
        }

        val minVotes = (min(width, height) * 0.25f).toInt().coerceAtLeast(12)
        val candidates = ArrayList<Line>()
        for (theta in 0 until THETA_BINS) {
            for (rhoIndex in 0 until rhoBins) {
                val votes = accumulator[theta * rhoBins + rhoIndex]
                if (votes >= minVotes) {
                    candidates += Line(theta, rhoIndex * RHO_STEP - diagonal, votes)
                }
            }
        }
        if (candidates.isEmpty()) return null

        // Non-maximum suppression in (theta, rho) space.
        candidates.sortByDescending { it.votes }
        val peaks = ArrayList<Line>(MAX_PEAKS)
        for (candidate in candidates) {
            if (peaks.size == MAX_PEAKS) break
            val duplicate = peaks.any { kept ->
                angularDistance(kept.theta, candidate.theta) <= 8 && abs(kept.rho - candidate.rho) <= 12f
            }
            if (!duplicate) peaks += candidate
        }
        return peaks
    }

    private fun angularDistance(a: Int, b: Int): Int {
        val d = abs(a - b) % THETA_BINS
        return min(d, THETA_BINS - d)
    }

    // ---- Quad assembly -----------------------------------------------------------------

    private fun bestQuad(peaks: List<Line>, width: Int, height: Int): Quad? {
        val reference = peaks.first().theta
        val familyA = peaks.filter { angularDistance(it.theta, reference) <= FAMILY_SPREAD_DEG }
        val familyB = peaks.filter { angularDistance(it.theta, (reference + 90) % THETA_BINS) <= FAMILY_SPREAD_DEG }
        if (familyA.size < 2 || familyB.size < 2) return null

        var best: Quad? = null
        var bestScore = 0f
        for (i in familyA.indices) for (j in i + 1 until familyA.size) {
            for (k in familyB.indices) for (l in k + 1 until familyB.size) {
                val quad = quadFrom(familyA[i], familyA[j], familyB[k], familyB[l], width, height)
                    ?: continue
                val votes = familyA[i].votes + familyA[j].votes + familyB[k].votes + familyB[l].votes
                val score = votes * (0.4f + quad.area())
                if (score > bestScore) {
                    bestScore = score
                    best = quad
                }
            }
        }
        return best
    }

    /** Intersects two side pairs and validates the result as a document shape. */
    private fun quadFrom(a1: Line, a2: Line, b1: Line, b2: Line, width: Int, height: Int): Quad? {
        val corners = FloatArray(8)
        val pairs = arrayOf(a1 to b1, a1 to b2, a2 to b2, a2 to b1)
        for ((index, pair) in pairs.withIndex()) {
            val point = intersect(pair.first, pair.second) ?: return null
            val x = point.first
            val y = point.second
            if (x < -0.2f * width || x > 1.2f * width || y < -0.2f * height || y > 1.2f * height) return null
            corners[index * 2] = x / width
            corners[index * 2 + 1] = y / height
        }
        val quad = Quad.of(corners)
        if (!quad.isConvex()) return null
        if (quad.area() < MIN_AREA) return null

        val top = sideLength(quad, 0, 1)
        val bottom = sideLength(quad, 3, 2)
        val left = sideLength(quad, 0, 3)
        val right = sideLength(quad, 1, 2)
        if (!ratioOk(top, bottom) || !ratioOk(left, right)) return null
        if (min(min(top, bottom), min(left, right)) < 0.12f) return null
        return quad
    }

    private fun intersect(a: Line, b: Line): Pair<Float, Float>? {
        val t1 = Math.toRadians(a.theta.toDouble())
        val t2 = Math.toRadians(b.theta.toDouble())
        val determinant = sin(t2 - t1)
        if (abs(determinant) < 1e-4) return null
        val x = (a.rho * sin(t2) - b.rho * sin(t1)) / determinant
        val y = (b.rho * cos(t1) - a.rho * cos(t2)) / determinant
        return x.toFloat() to y.toFloat()
    }

    private fun sideLength(quad: Quad, from: Int, to: Int): Float =
        hypot(quad.x(to) - quad.x(from), quad.y(to) - quad.y(from))

    private fun ratioOk(a: Float, b: Float): Boolean {
        val hi = maxOf(a, b)
        val lo = minOf(a, b).coerceAtLeast(1e-4f)
        return hi / lo <= MAX_SIDE_RATIO
    }
}
