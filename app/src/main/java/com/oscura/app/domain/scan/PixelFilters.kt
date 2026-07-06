package com.oscura.app.domain.scan

import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToInt

/** The scan looks the user can choose from. */
enum class ScanFilter {
    /** Perspective correction only. */
    ORIGINAL,

    /** Professional scan look: white paper, cast and glare removal, crisp text. The default. */
    DOCUMENT,

    /** High-contrast soft black & white, for text-only pages. */
    MONO,
}

/**
 * Pixel-level page enhancement, shared by the on-screen preview and the final output.
 * Operates in place on ARGB pixels; pure JVM, verified by unit tests.
 *
 * [ScanFilter.DOCUMENT] runs the full [DocumentLook] pipeline — robust per-channel
 * background estimation (which removes shadows, glare and colour casts in one step),
 * text sharpening and a tone curve that lands paper on pure white.
 * [ScanFilter.MONO] keeps its original luminance pipeline with a soft ink threshold.
 */
object PixelFilters {

    /** Applies [filter] to [pixels] (ARGB, row-major `width` × `height`) in place. */
    fun apply(filter: ScanFilter, pixels: IntArray, width: Int, height: Int) {
        when (filter) {
            ScanFilter.ORIGINAL -> Unit
            ScanFilter.DOCUMENT -> DocumentLook.apply(pixels, width, height)
            ScanFilter.MONO -> MonoLook.apply(pixels, width, height)
        }
    }

    /** Perceptual luminance (0..255) of an ARGB pixel — the one grayscale used app-wide. */
    fun luminance(pixel: Int): Int =
        luminance((pixel ushr 16) and 0xFF, (pixel ushr 8) and 0xFF, pixel and 0xFF)

    internal fun luminance(r: Int, g: Int, b: Int): Int = (r * 77 + g * 150 + b * 29) shr 8

    /** Mean 3×3 blur of a cell grid, clamped at the borders. Shared by both looks. */
    internal fun blurCellGrid(grid: FloatArray, gw: Int, gh: Int): FloatArray {
        val out = FloatArray(gw * gh)
        for (y in 0 until gh) {
            for (x in 0 until gw) {
                var sum = 0f
                var n = 0
                for (dy in -1..1) {
                    val yy = y + dy
                    if (yy < 0 || yy >= gh) continue
                    for (dx in -1..1) {
                        val xx = x + dx
                        if (xx < 0 || xx >= gw) continue
                        sum += grid[yy * gw + xx]
                        n++
                    }
                }
                out[y * gw + x] = sum / n
            }
        }
        return out
    }
}

/**
 * The professional colour scan. Four linear passes:
 *
 * 1. **Paper estimation** — per 24 px cell, a 16-bin luminance histogram with
 *    per-bin RGB sums; the background is the mean of the brightest bins covering
 *    ~35% of the cell, so ink and print never drag the estimate down. Estimating
 *    per channel makes the next step an automatic white balance.
 * 2. **Normalisation** — every pixel is scaled by `target / background(channel)`,
 *    bilinearly sampled from the (twice-blurred) gain grid. Shadows flatten, glare
 *    melts into the paper, colour casts disappear. Gains are clamped so deep
 *    shadows do not explode into noise and photos are not destroyed.
 * 3. **Sharpening** — an unsharp mask on the luminance plane (separable box blur,
 *    O(n)) with a small dead zone that leaves sensor noise on blank paper alone.
 * 4. **Tone** — a LUT built from the page itself: black point at a low percentile,
 *    a gamma that weights ink strokes, a soft shoulder easing paper into pure
 *    white (no hard clip edge), then a light saturation lift for stamps and inks.
 */
private object DocumentLook {

    private const val CELL = 24
    private const val BINS = 16
    private const val TARGET_WHITE = 245f

    /** The brightest share of each cell assumed to be paper. */
    private const val BACKGROUND_FRACTION = 0.35f
    private const val MIN_GAIN = 0.75f
    private const val MAX_GAIN = 3.2f

    private const val BLACK_PERCENTILE = 0.004f
    private const val BLACK_CAP = 70
    private const val WHITE_KNEE = 235
    private const val TEXT_GAMMA = 1.12f
    private const val SHOULDER_START = 0.86f

    private const val BLUR_RADIUS = 2
    private const val SHARPEN_NUMERATOR = 184 // ≈ 0.72 in 8.8 fixed point
    private const val SHARPEN_DEADZONE = 2
    private const val SATURATION_NUMERATOR = 287 // ≈ 1.12 in 8.8 fixed point

    fun apply(pixels: IntArray, width: Int, height: Int) {
        val gw = (width + CELL - 1) / CELL
        val gh = (height + CELL - 1) / CELL

        val gains = backgroundGains(pixels, width, height, gw, gh)
        val luma = ByteArray(width * height)
        val histogram = IntArray(256)
        normalize(pixels, width, height, gw, gh, gains, luma, histogram)

        val blurred = boxBlur(luma, width, height)
        val lut = toneLut(blackPoint(histogram, width * height))
        finish(pixels, luma, blurred, lut)
    }

    // ---- 1. Paper estimation -------------------------------------------------------

    /** Per-channel gain grids (R, G, B), blurred twice and clamped, ready to sample. */
    private fun backgroundGains(pixels: IntArray, width: Int, height: Int, gw: Int, gh: Int): Array<FloatArray> {
        val cells = gw * gh
        val counts = IntArray(cells * BINS)
        val redSums = IntArray(cells * BINS)
        val greenSums = IntArray(cells * BINS)
        val blueSums = IntArray(cells * BINS)

        for (y in 0 until height) {
            val row = y * width
            val cellRow = (y / CELL) * gw
            for (x in 0 until width) {
                val pixel = pixels[row + x]
                val r = (pixel ushr 16) and 0xFF
                val g = (pixel ushr 8) and 0xFF
                val b = pixel and 0xFF
                val slot = (cellRow + x / CELL) * BINS + (PixelFilters.luminance(r, g, b) ushr 4)
                counts[slot]++
                redSums[slot] += r
                greenSums[slot] += g
                blueSums[slot] += b
            }
        }

        val backgrounds = Array(3) { FloatArray(cells) }
        for (cell in 0 until cells) {
            val base = cell * BINS
            var total = 0
            for (bin in 0 until BINS) total += counts[base + bin]
            val needed = (total * BACKGROUND_FRACTION).toInt().coerceAtLeast(1)

            var got = 0
            var r = 0
            var g = 0
            var b = 0
            for (bin in BINS - 1 downTo 0) {
                val count = counts[base + bin]
                if (count == 0) continue
                got += count
                r += redSums[base + bin]
                g += greenSums[base + bin]
                b += blueSums[base + bin]
                if (got >= needed) break
            }
            val n = got.coerceAtLeast(1)
            backgrounds[0][cell] = r.toFloat() / n
            backgrounds[1][cell] = g.toFloat() / n
            backgrounds[2][cell] = b.toFloat() / n
        }

        return Array(3) { channel ->
            var grid = PixelFilters.blurCellGrid(backgrounds[channel], gw, gh)
            grid = PixelFilters.blurCellGrid(grid, gw, gh)
            FloatArray(cells) { cell ->
                (TARGET_WHITE / grid[cell].coerceAtLeast(1f)).coerceIn(MIN_GAIN, MAX_GAIN)
            }
        }
    }

    // ---- 2. Normalisation ----------------------------------------------------------

    private fun normalize(
        pixels: IntArray,
        width: Int,
        height: Int,
        gw: Int,
        gh: Int,
        gains: Array<FloatArray>,
        luma: ByteArray,
        histogram: IntArray,
    ) {
        // Per-axis bilinear tables: computed once, not per pixel.
        val xLow = IntArray(width)
        val xHigh = IntArray(width)
        val xFrac = FloatArray(width)
        fillAxis(xLow, xHigh, xFrac, gw)
        val yLow = IntArray(height)
        val yHigh = IntArray(height)
        val yFrac = FloatArray(height)
        fillAxis(yLow, yHigh, yFrac, gh)

        val gainR = gains[0]
        val gainG = gains[1]
        val gainB = gains[2]

        for (y in 0 until height) {
            val row = y * width
            val rowLow = yLow[y] * gw
            val rowHigh = yHigh[y] * gw
            val fy = yFrac[y]
            for (x in 0 until width) {
                val w11 = xFrac[x] * fy
                val w10 = xFrac[x] - w11
                val w01 = fy - w11
                val w00 = 1f - xFrac[x] - fy + w11
                val i00 = rowLow + xLow[x]
                val i10 = rowLow + xHigh[x]
                val i01 = rowHigh + xLow[x]
                val i11 = rowHigh + xHigh[x]

                val pixel = pixels[row + x]
                val r = clamp255(
                    (((pixel ushr 16) and 0xFF) *
                        (gainR[i00] * w00 + gainR[i10] * w10 + gainR[i01] * w01 + gainR[i11] * w11)).toInt(),
                )
                val g = clamp255(
                    (((pixel ushr 8) and 0xFF) *
                        (gainG[i00] * w00 + gainG[i10] * w10 + gainG[i01] * w01 + gainG[i11] * w11)).toInt(),
                )
                val b = clamp255(
                    ((pixel and 0xFF) *
                        (gainB[i00] * w00 + gainB[i10] * w10 + gainB[i01] * w01 + gainB[i11] * w11)).toInt(),
                )

                pixels[row + x] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
                val lum = PixelFilters.luminance(r, g, b)
                luma[row + x] = lum.toByte()
                histogram[lum]++
            }
        }
    }

    private fun fillAxis(low: IntArray, high: IntArray, frac: FloatArray, gridDimension: Int) {
        for (i in low.indices) {
            val coordinate = ((i + 0.5f) / CELL - 0.5f).coerceIn(0f, gridDimension - 1f)
            val cell = coordinate.toInt()
            low[i] = cell
            high[i] = (cell + 1).coerceAtMost(gridDimension - 1)
            frac[i] = coordinate - cell
        }
    }

    // ---- 3. Sharpening -------------------------------------------------------------

    /** Separable box blur of the luminance plane, radius [BLUR_RADIUS], edge-clamped. */
    private fun boxBlur(luma: ByteArray, width: Int, height: Int): ByteArray {
        val radius = BLUR_RADIUS
        val horizontal = ByteArray(luma.size)

        for (y in 0 until height) {
            val row = y * width
            var sum = 0
            var window = 0
            for (x in 0 until radius.coerceAtMost(width)) {
                sum += luma[row + x].toInt() and 0xFF
                window++
            }
            for (x in 0 until width) {
                val entering = x + radius
                if (entering < width) {
                    sum += luma[row + entering].toInt() and 0xFF
                    window++
                }
                horizontal[row + x] = (sum / window).toByte()
                val leaving = x - radius
                if (leaving >= 0) {
                    sum -= luma[row + leaving].toInt() and 0xFF
                    window--
                }
            }
        }

        val out = ByteArray(luma.size)
        val columnSums = IntArray(width)
        var window = 0
        for (y in 0 until radius.coerceAtMost(height)) {
            val row = y * width
            for (x in 0 until width) columnSums[x] += horizontal[row + x].toInt() and 0xFF
            window++
        }
        for (y in 0 until height) {
            val entering = y + radius
            if (entering < height) {
                val row = entering * width
                for (x in 0 until width) columnSums[x] += horizontal[row + x].toInt() and 0xFF
                window++
            }
            val row = y * width
            for (x in 0 until width) out[row + x] = (columnSums[x] / window).toByte()
            val leaving = y - radius
            if (leaving >= 0) {
                val leavingRow = leaving * width
                for (x in 0 until width) columnSums[x] -= horizontal[leavingRow + x].toInt() and 0xFF
                window--
            }
        }
        return out
    }

    // ---- 4. Tone -------------------------------------------------------------------

    /** The darkest value covering [BLACK_PERCENTILE] of the page, capped for safety. */
    private fun blackPoint(histogram: IntArray, totalPixels: Int): Int {
        val needed = (totalPixels * BLACK_PERCENTILE).toInt().coerceAtLeast(1)
        var cumulative = 0
        for (v in 0..255) {
            cumulative += histogram[v]
            if (cumulative >= needed) return v.coerceAtMost(BLACK_CAP)
        }
        return 0
    }

    /**
     * Stretch from [black] to [WHITE_KNEE], gamma-weighted toward ink, with a soft
     * shoulder so near-white values glide into pure white instead of clipping.
     */
    private fun toneLut(black: Int): IntArray {
        val range = (WHITE_KNEE - black).coerceAtLeast(1)
        return IntArray(256) { v ->
            val t = ((v - black).toFloat() / range).coerceIn(0f, 1f)
            var shaped = t.pow(TEXT_GAMMA)
            if (shaped >= SHOULDER_START) {
                val x = (shaped - SHOULDER_START) / (1f - SHOULDER_START)
                shaped = SHOULDER_START + (1f - SHOULDER_START) * (x * (2f - x))
            }
            (shaped * 255f).roundToInt().coerceIn(0, 255)
        }
    }

    private fun finish(pixels: IntArray, luma: ByteArray, blurred: ByteArray, lut: IntArray) {
        for (i in pixels.indices) {
            val pixel = pixels[i]
            var r = (pixel ushr 16) and 0xFF
            var g = (pixel ushr 8) and 0xFF
            var b = pixel and 0xFF

            val detail = (luma[i].toInt() and 0xFF) - (blurred[i].toInt() and 0xFF)
            if (abs(detail) > SHARPEN_DEADZONE) {
                val boost = (detail * SHARPEN_NUMERATOR) shr 8
                r = clamp255(r + boost)
                g = clamp255(g + boost)
                b = clamp255(b + boost)
            }

            r = lut[r]
            g = lut[g]
            b = lut[b]

            val base = PixelFilters.luminance(r, g, b)
            r = clamp255(base + (((r - base) * SATURATION_NUMERATOR) shr 8))
            g = clamp255(base + (((g - base) * SATURATION_NUMERATOR) shr 8))
            b = clamp255(base + (((b - base) * SATURATION_NUMERATOR) shr 8))

            pixels[i] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
        }
    }

    private fun clamp255(v: Int): Int = if (v < 0) 0 else if (v > 255) 255 else v
}

/**
 * The original black & white look, unchanged: mean-luminance background on a 32 px
 * grid, luminance gain, gentle contrast stretch and a smoothstep ink threshold.
 */
private object MonoLook {

    private const val CELL = 32
    private const val TARGET_WHITE = 240f
    private const val MIN_BACKGROUND = 40f
    private const val MAX_GAIN = 3f

    fun apply(pixels: IntArray, width: Int, height: Int) {
        val background = backgroundGrid(pixels, width, height)
        val gw = gridSize(width)
        val gh = gridSize(height)
        val contrast = contrastCurve()

        for (y in 0 until height) {
            val row = y * width
            val gy = gridCoordinate(y, gh)
            for (x in 0 until width) {
                val pixel = pixels[row + x]
                val gain = gainAt(background, gw, gh, gridCoordinate(x, gw), gy)
                val r = (pixel ushr 16) and 0xFF
                val g = (pixel ushr 8) and 0xFF
                val b = pixel and 0xFF
                val luma = contrast[(PixelFilters.luminance(r, g, b) * gain).toInt().coerceIn(0, 255)]
                val v = softThreshold(luma)
                pixels[row + x] = (0xFF shl 24) or (v shl 16) or (v shl 8) or v
            }
        }
    }

    private fun gridSize(dimension: Int): Int = (dimension + CELL - 1) / CELL

    /** Mean luminance per cell, box-blurred once: absorbs strokes, keeps shadow edges. */
    private fun backgroundGrid(pixels: IntArray, width: Int, height: Int): FloatArray {
        val gw = gridSize(width)
        val gh = gridSize(height)
        val sums = FloatArray(gw * gh)
        val counts = IntArray(gw * gh)

        for (y in 0 until height) {
            val row = y * width
            val cellRow = (y / CELL) * gw
            for (x in 0 until width) {
                val pixel = pixels[row + x]
                val cell = cellRow + x / CELL
                sums[cell] += PixelFilters.luminance(
                    (pixel ushr 16) and 0xFF,
                    (pixel ushr 8) and 0xFF,
                    pixel and 0xFF,
                ).toFloat()
                counts[cell]++
            }
        }
        val grid = FloatArray(gw * gh) { sums[it] / counts[it].coerceAtLeast(1) }
        return PixelFilters.blurCellGrid(grid, gw, gh)
    }

    /** Continuous grid coordinate of a pixel, for bilinear background sampling. */
    private fun gridCoordinate(pixel: Int, gridDimension: Int): Float =
        ((pixel + 0.5f) / CELL - 0.5f).coerceIn(0f, gridDimension - 1f)

    private fun gainAt(grid: FloatArray, gw: Int, gh: Int, gx: Float, gy: Float): Float {
        val x0 = gx.toInt()
        val y0 = gy.toInt()
        val x1 = (x0 + 1).coerceAtMost(gw - 1)
        val y1 = (y0 + 1).coerceAtMost(gh - 1)
        val fx = gx - x0
        val fy = gy - y0
        val top = grid[y0 * gw + x0] * (1 - fx) + grid[y0 * gw + x1] * fx
        val bottom = grid[y1 * gw + x0] * (1 - fx) + grid[y1 * gw + x1] * fx
        val background = (top * (1 - fy) + bottom * fy).coerceAtLeast(MIN_BACKGROUND)
        return (TARGET_WHITE / background).coerceIn(0.8f, MAX_GAIN)
    }

    /** Gentle stretch: lifts blacks off 12, saturates whites at 243. */
    private fun contrastCurve(): IntArray = IntArray(256) { v ->
        ((v - 12) * 255 / (243 - 12)).coerceIn(0, 255)
    }

    /** Smoothstep around the paper/ink boundary — near-binary but antialiased. */
    private fun softThreshold(luma: Int): Int {
        val t = ((luma - 145) / 70f).coerceIn(0f, 1f)
        val s = t * t * (3 - 2 * t)
        return (s * 255).toInt()
    }
}
