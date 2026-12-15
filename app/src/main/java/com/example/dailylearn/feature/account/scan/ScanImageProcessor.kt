package com.example.dailylearn.feature.account.scan

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.media.ExifInterface
import io.reactivex.rxjava3.core.Single
import io.reactivex.rxjava3.schedulers.Schedulers
import java.io.File

/**
 * F05 image pipeline on RxJava's computation scheduler: rotate, crop and straighten with the chosen corners,
 * then optionally enhance contrast. Every intermediate bitmap is recycled before the stream completes.
 */
internal class ScanImageProcessor(private val maxDimension: Int = 2_400) {

    /** Rotated, uncropped image used by the corner editor. */
    fun preview(source: File, rotationDegrees: Int, previewDimension: Int = 1_200): Single<Bitmap> =
        Single.fromCallable {
            val decoded = decode(source, previewDimension)
            rotate(decoded, rotationDegrees)
        }.subscribeOn(Schedulers.computation())

    fun process(page: ScanPage, output: File): Single<File> = Single.fromCallable {
        val decoded = decode(File(page.sourcePath), maxDimension)
        val rotated = rotate(decoded, page.rotationDegrees)
        val straightened = try {
            straighten(rotated, page.corners)
        } finally {
            if (!rotated.isRecycled) rotated.recycle()
        }
        val finished = try {
            if (page.enhanceContrast) enhance(straightened) else straightened
        } finally {
            if (page.enhanceContrast && !straightened.isRecycled) straightened.recycle()
        }
        try {
            output.parentFile?.mkdirs()
            output.outputStream().use { finished.compress(Bitmap.CompressFormat.JPEG, 90, it) }
            output
        } finally {
            finished.recycle()
        }
    }.subscribeOn(Schedulers.computation())

    private fun decode(source: File, limit: Int): Bitmap {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(source.path, bounds)
        require(bounds.outWidth > 0 && bounds.outHeight > 0) { "Unsupported image" }
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= limit) sample *= 2
        val bitmap = requireNotNull(
            BitmapFactory.decodeFile(source.path, BitmapFactory.Options().apply { inSampleSize = sample })
        ) { "Unsupported image" }
        // Camera apps store the sensor orientation in EXIF instead of rotating the pixels.
        val exifRotation = runCatching {
            when (ExifInterface(source.path).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90
                ExifInterface.ORIENTATION_ROTATE_180 -> 180
                ExifInterface.ORIENTATION_ROTATE_270 -> 270
                else -> 0
            }
        }.getOrDefault(0)
        return rotate(bitmap, exifRotation)
    }

    private fun rotate(bitmap: Bitmap, degrees: Int): Bitmap {
        if (degrees % 360 == 0) return bitmap
        val matrix = Matrix().apply { postRotate(degrees.toFloat()) }
        val rotated = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        if (rotated !== bitmap) bitmap.recycle()
        return rotated
    }

    private fun straighten(bitmap: Bitmap, corners: PageCorners): Bitmap {
        val safeCorners = if (corners.isValid) corners else PageCorners.FULL
        if (safeCorners == PageCorners.FULL) return bitmap.copy(Bitmap.Config.ARGB_8888, false)
        val (width, height) = ScanEdits.correctedSize(safeCorners, bitmap.width, bitmap.height)
        val src = safeCorners.points.flatMap { listOf(it.x * bitmap.width, it.y * bitmap.height) }.toFloatArray()
        val dst = floatArrayOf(0f, 0f, width.toFloat(), 0f, width.toFloat(), height.toFloat(), 0f, height.toFloat())
        val matrix = Matrix().apply { check(setPolyToPoly(src, 0, dst, 0, 4)) { "Invalid corners" } }
        val output = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        Canvas(output).apply {
            drawColor(Color.WHITE)
            drawBitmap(bitmap, matrix, Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG))
        }
        return output
    }

    private fun enhance(bitmap: Bitmap): Bitmap {
        val output = Bitmap.createBitmap(bitmap.width, bitmap.height, Bitmap.Config.ARGB_8888)
        val paint = Paint().apply { colorFilter = ColorMatrixColorFilter(ColorMatrix(ScanEdits.contrastMatrix())) }
        Canvas(output).drawBitmap(bitmap, 0f, 0f, paint)
        return output
    }
}
