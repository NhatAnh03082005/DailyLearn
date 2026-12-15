package com.example.dailylearn.feature.account.scan

import kotlin.math.abs

/** A point relative to the image, from (0, 0) at the top-left to (1, 1) at the bottom-right. */
internal data class NormalizedPoint(val x: Float, val y: Float) {
    fun clamped() = NormalizedPoint(x.coerceIn(0f, 1f), y.coerceIn(0f, 1f))
}

/** The four page corners chosen by the user. They define both the crop and the perspective correction. */
internal data class PageCorners(
    val topLeft: NormalizedPoint,
    val topRight: NormalizedPoint,
    val bottomRight: NormalizedPoint,
    val bottomLeft: NormalizedPoint,
) {
    val points: List<NormalizedPoint> get() = listOf(topLeft, topRight, bottomRight, bottomLeft)

    fun with(index: Int, point: NormalizedPoint): PageCorners {
        val p = point.clamped()
        return when (index) {
            0 -> copy(topLeft = p)
            1 -> copy(topRight = p)
            2 -> copy(bottomRight = p)
            else -> copy(bottomLeft = p)
        }
    }

    /** The quadrilateral must be convex, keep its corner order and cover a usable part of the image. */
    val isValid: Boolean
        get() {
            val corners = points
            var sign = 0
            for (i in corners.indices) {
                val a = corners[i]
                val b = corners[(i + 1) % 4]
                val c = corners[(i + 2) % 4]
                val cross = (b.x - a.x) * (c.y - b.y) - (b.y - a.y) * (c.x - b.x)
                if (abs(cross) < 1e-6f) return false
                val current = if (cross > 0) 1 else -1
                if (sign == 0) sign = current else if (sign != current) return false
            }
            return sign > 0 && area >= MIN_AREA
        }

    val area: Float
        get() {
            val corners = points
            var sum = 0f
            for (i in corners.indices) {
                val a = corners[i]
                val b = corners[(i + 1) % 4]
                sum += a.x * b.y - b.x * a.y
            }
            return abs(sum) / 2f
        }

    companion object {
        const val MIN_AREA = 0.05f
        val FULL = PageCorners(
            NormalizedPoint(0f, 0f), NormalizedPoint(1f, 0f), NormalizedPoint(1f, 1f), NormalizedPoint(0f, 1f)
        )
    }
}

internal enum class OcrStatus { PENDING, RUNNING, DONE, FAILED }

/** A recognised line with its box relative to the processed page image. */
internal data class OcrLine(val text: String, val left: Float, val top: Float, val right: Float, val bottom: Float)

internal data class OcrResult(val text: String, val lines: List<OcrLine>)

internal data class ScanPage(
    val pageId: String,
    val sourcePath: String,
    val rotationDegrees: Int = 0,
    val corners: PageCorners = PageCorners.FULL,
    val enhanceContrast: Boolean = false,
    val processedPath: String? = null,
    val processingVersion: Int = 0,
    val isProcessing: Boolean = false,
    val ocrStatus: OcrStatus = OcrStatus.PENDING,
    val ocrText: String = "",
    val ocrLines: List<OcrLine> = emptyList(),
    val isTextEdited: Boolean = false,
)

internal object ScanEdits {
    const val MAX_PAGES = 30
    const val CONTRAST_FACTOR = 1.6f

    fun rotate(degrees: Int, clockwise: Boolean): Int = Math.floorMod(degrees + if (clockwise) 90 else -90, 360)

    fun move(pages: List<ScanPage>, pageId: String, offset: Int): List<ScanPage> {
        val from = pages.indexOfFirst { it.pageId == pageId }
        if (from < 0) return pages
        val to = (from + offset).coerceIn(0, pages.lastIndex)
        if (to == from) return pages
        return pages.toMutableList().apply { add(to, removeAt(from)) }
    }

    /** Grayscale and stretch contrast around mid-grey, as a 4x5 Android ColorMatrix. */
    fun contrastMatrix(factor: Float = CONTRAST_FACTOR): FloatArray {
        val translate = 128f * (1f - factor)
        val r = 0.299f * factor
        val g = 0.587f * factor
        val b = 0.114f * factor
        return floatArrayOf(
            r, g, b, 0f, translate,
            r, g, b, 0f, translate,
            r, g, b, 0f, translate,
            0f, 0f, 0f, 1f, 0f,
        )
    }

    /** Output size for a perspective-corrected page: the average lengths of opposite edges, in pixels. */
    fun correctedSize(corners: PageCorners, width: Int, height: Int): Pair<Int, Int> {
        fun length(a: NormalizedPoint, b: NormalizedPoint): Float {
            val dx = (a.x - b.x) * width
            val dy = (a.y - b.y) * height
            return kotlin.math.sqrt(dx * dx + dy * dy)
        }
        val outWidth = (length(corners.topLeft, corners.topRight) + length(corners.bottomLeft, corners.bottomRight)) / 2f
        val outHeight = (length(corners.topLeft, corners.bottomLeft) + length(corners.topRight, corners.bottomRight)) / 2f
        return outWidth.toInt().coerceAtLeast(1) to outHeight.toInt().coerceAtLeast(1)
    }

    /** Document name used when the user leaves it empty. */
    fun defaultName(prefix: String, timestampLabel: String) = "$prefix $timestampLabel.pdf"
}
