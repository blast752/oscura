package com.oscura.app.data.processing

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Rect
import androidx.exifinterface.media.ExifInterface
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import kotlin.math.max
import kotlin.math.roundToInt

/** Bitmap decoding, irreversible black-box painting, and encoding shared by the image and PDF paths. */
object Bitmaps {

    private const val PREVIEW_MAX_DIM = 1400
    private const val REDACTION_PAD_FRACTION = 0.08f
    private const val JPEG_QUALITY = 92

    /** Decodes [file] honouring EXIF orientation, downsampled to [maxDim], as a mutable ARGB bitmap. */
    fun decodeUpright(file: File, maxDim: Int = 3000): Bitmap {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)

        val options = BitmapFactory.Options().apply {
            inSampleSize = sampleSizeFor(bounds.outWidth, bounds.outHeight, maxDim)
            inPreferredConfig = Bitmap.Config.ARGB_8888
            inMutable = true
        }
        val decoded = BitmapFactory.decodeFile(file.absolutePath, options)
            ?: throw IOException("Unable to decode image: ${file.name}")

        val orientation = ExifInterface(file.absolutePath)
            .getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
        val upright = applyOrientation(decoded, orientation)
        return if (upright.isMutable) upright else upright.copy(Bitmap.Config.ARGB_8888, true)
    }

    /** Paints opaque black rectangles over [rects], padded slightly so no glyph edge survives. */
    fun drawRedactions(bitmap: Bitmap, rects: List<Rect>) {
        if (rects.isEmpty()) return
        val canvas = Canvas(bitmap)
        val paint = Paint().apply {
            color = Color.BLACK
            style = Paint.Style.FILL
            isAntiAlias = false
        }
        for (r in rects) {
            val padX = max(2, (r.width() * REDACTION_PAD_FRACTION).roundToInt())
            val padY = max(2, (r.height() * REDACTION_PAD_FRACTION).roundToInt())
            canvas.drawRect(
                (r.left - padX).toFloat(),
                (r.top - padY).toFloat(),
                (r.right + padX).toFloat(),
                (r.bottom + padY).toFloat(),
                paint,
            )
        }
    }

    /** Encodes to PNG when the target is `.png`, otherwise JPEG. */
    fun encode(bitmap: Bitmap, file: File) {
        val format = if (file.extension.equals("png", ignoreCase = true)) {
            Bitmap.CompressFormat.PNG
        } else {
            Bitmap.CompressFormat.JPEG
        }
        FileOutputStream(file).use { bitmap.compress(format, JPEG_QUALITY, it) }
    }

    /** A downscaled, immutable copy suitable for on-screen preview (or a thumbnail). */
    fun preview(bitmap: Bitmap, maxDim: Int = PREVIEW_MAX_DIM): Bitmap {
        val largest = max(bitmap.width, bitmap.height)
        if (largest <= maxDim) return bitmap.copy(Bitmap.Config.ARGB_8888, false)
        val scale = maxDim.toFloat() / largest
        return Bitmap.createScaledBitmap(
            bitmap,
            (bitmap.width * scale).roundToInt().coerceAtLeast(1),
            (bitmap.height * scale).roundToInt().coerceAtLeast(1),
            true,
        )
    }

    private fun sampleSizeFor(width: Int, height: Int, maxDim: Int): Int {
        var sample = 1
        var w = width
        var h = height
        while (w / 2 >= maxDim || h / 2 >= maxDim) {
            w /= 2
            h /= 2
            sample *= 2
        }
        return sample
    }

    private fun applyOrientation(bitmap: Bitmap, orientation: Int): Bitmap {
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> { matrix.postRotate(90f); matrix.postScale(-1f, 1f) }
            ExifInterface.ORIENTATION_TRANSVERSE -> { matrix.postRotate(270f); matrix.postScale(-1f, 1f) }
            else -> return bitmap
        }
        val rotated = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        if (rotated != bitmap) bitmap.recycle()
        return rotated
    }
}
