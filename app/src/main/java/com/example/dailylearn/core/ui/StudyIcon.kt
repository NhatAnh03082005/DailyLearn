package com.example.dailylearn.core.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.unit.dp

internal enum class StudyGlyph {
    BACK, NEXT, TODAY, BOOK, CARDS, SEARCH, SPARK, TREE, PLAN, SAVED, PROFILE, CHECK,
    COMMUNITY, FLAME, HEART, HEART_FILLED, COMMENT, SHARE, FLAG, SHUFFLE, MISTAKE,
}

@Composable
internal fun StudyIcon(
    glyph: StudyGlyph,
    modifier: Modifier = Modifier,
    tint: Color = LocalContentColor.current,
) {
    Canvas(modifier.size(22.dp)) {
        withTransform({ scale(size.width / 24f, size.height / 24f, Offset.Zero) }) {
            val stroke = Stroke(1.8f, cap = StrokeCap.Round, join = StrokeJoin.Round)
            fun line(x1: Float, y1: Float, x2: Float, y2: Float) =
                drawLine(tint, Offset(x1, y1), Offset(x2, y2), 1.8f, StrokeCap.Round)
            fun box(x: Float, y: Float, w: Float, h: Float, rounding: Float = 2f) =
                drawRoundRect(tint, Offset(x, y), Size(w, h), CornerRadius(rounding), style = stroke)

            when (glyph) {
                StudyGlyph.BACK -> {
                    line(15f, 5f, 8f, 12f)
                    line(8f, 12f, 15f, 19f)
                }
                StudyGlyph.NEXT -> {
                    line(9f, 5f, 16f, 12f)
                    line(16f, 12f, 9f, 19f)
                }
                StudyGlyph.TODAY -> {
                    box(3f, 3f, 7f, 7f)
                    box(14f, 3f, 7f, 7f)
                    box(3f, 14f, 7f, 7f)
                    box(14f, 14f, 7f, 7f)
                }
                StudyGlyph.BOOK -> {
                    drawPath(Path().apply {
                        moveTo(12f, 6f)
                        quadraticTo(8f, 3f, 3f, 5f)
                        lineTo(3f, 19f)
                        quadraticTo(8f, 17f, 12f, 20f)
                        quadraticTo(16f, 17f, 21f, 19f)
                        lineTo(21f, 5f)
                        quadraticTo(16f, 3f, 12f, 6f)
                        close()
                    }, tint, style = stroke)
                    line(12f, 6f, 12f, 19f)
                }
                StudyGlyph.CARDS -> {
                    box(3f, 8f, 16f, 12f, 3f)
                    line(8f, 4f, 19f, 4f)
                    line(21f, 6f, 21f, 15f)
                    line(7f, 13f, 15f, 13f)
                    line(7f, 16f, 12f, 16f)
                }
                StudyGlyph.SEARCH -> {
                    drawCircle(tint, radius = 6.5f, center = Offset(10f, 10f), style = stroke)
                    line(15f, 15f, 21f, 21f)
                }
                StudyGlyph.SPARK -> {
                    drawPath(Path().apply {
                        moveTo(12f, 3f)
                        lineTo(14.6f, 9.4f)
                        lineTo(21f, 12f)
                        lineTo(14.6f, 14.6f)
                        lineTo(12f, 21f)
                        lineTo(9.4f, 14.6f)
                        lineTo(3f, 12f)
                        lineTo(9.4f, 9.4f)
                        close()
                    }, tint, style = stroke)
                }
                StudyGlyph.TREE -> {
                    box(9f, 3f, 6f, 5f, 1f)
                    box(3f, 16f, 6f, 5f, 1f)
                    box(15f, 16f, 6f, 5f, 1f)
                    line(12f, 9f, 12f, 12f)
                    line(6f, 12f, 18f, 12f)
                    line(6f, 12f, 6f, 15f)
                    line(18f, 12f, 18f, 15f)
                }
                StudyGlyph.PLAN -> {
                    box(3f, 5f, 18f, 16f)
                    line(7f, 3f, 7f, 8f)
                    line(17f, 3f, 17f, 8f)
                    line(3f, 11f, 21f, 11f)
                    line(7f, 16f, 13f, 16f)
                }
                StudyGlyph.SAVED -> {
                    drawPath(Path().apply {
                        moveTo(6f, 4f)
                        lineTo(18f, 4f)
                        lineTo(18f, 21f)
                        lineTo(12f, 17f)
                        lineTo(6f, 21f)
                        close()
                    }, tint, style = stroke)
                }
                StudyGlyph.PROFILE -> {
                    drawCircle(tint, radius = 3.5f, center = Offset(12f, 7f), style = stroke)
                    drawPath(Path().apply {
                        moveTo(4f, 21f)
                        cubicTo(4f, 12f, 20f, 12f, 20f, 21f)
                    }, tint, style = stroke)
                }
                StudyGlyph.CHECK -> {
                    box(3f, 3f, 18f, 18f, 4f)
                    line(7f, 12f, 10f, 15f)
                    line(10f, 15f, 17f, 8f)
                }
                StudyGlyph.COMMUNITY -> {
                    drawCircle(tint, radius = 3f, center = Offset(9f, 8f), style = stroke)
                    drawCircle(tint, radius = 2.4f, center = Offset(16.5f, 9f), style = stroke)
                    drawPath(Path().apply {
                        moveTo(3f, 20f)
                        cubicTo(3f, 13.5f, 15f, 13.5f, 15f, 20f)
                    }, tint, style = stroke)
                    drawPath(Path().apply {
                        moveTo(15.5f, 14.5f)
                        cubicTo(18.5f, 14.5f, 21f, 16.5f, 21f, 20f)
                    }, tint, style = stroke)
                }
                StudyGlyph.FLAME -> {
                    drawPath(Path().apply {
                        moveTo(12f, 2.5f)
                        cubicTo(16f, 6.5f, 19f, 10f, 19f, 14f)
                        cubicTo(19f, 18f, 16f, 21f, 12f, 21f)
                        cubicTo(8f, 21f, 5f, 18f, 5f, 14f)
                        cubicTo(5f, 11.2f, 6.7f, 8.7f, 8.2f, 7.2f)
                        cubicTo(8.5f, 9f, 9.6f, 10.2f, 10.5f, 10.5f)
                        cubicTo(10.2f, 7.6f, 11f, 5f, 12f, 2.5f)
                        close()
                    }, tint, style = stroke)
                }
                StudyGlyph.HEART -> {
                    drawPath(Path().apply {
                        moveTo(12f, 20f)
                        cubicTo(6f, 16f, 3f, 12.5f, 3f, 8.8f)
                        cubicTo(3f, 6f, 5.2f, 4f, 7.8f, 4f)
                        cubicTo(9.6f, 4f, 11.2f, 5f, 12f, 6.6f)
                        cubicTo(12.8f, 5f, 14.4f, 4f, 16.2f, 4f)
                        cubicTo(18.8f, 4f, 21f, 6f, 21f, 8.8f)
                        cubicTo(21f, 12.5f, 18f, 16f, 12f, 20f)
                        close()
                    }, tint, style = stroke)
                }
                StudyGlyph.HEART_FILLED -> {
                    drawPath(Path().apply {
                        moveTo(12f, 20f)
                        cubicTo(6f, 16f, 3f, 12.5f, 3f, 8.8f)
                        cubicTo(3f, 6f, 5.2f, 4f, 7.8f, 4f)
                        cubicTo(9.6f, 4f, 11.2f, 5f, 12f, 6.6f)
                        cubicTo(12.8f, 5f, 14.4f, 4f, 16.2f, 4f)
                        cubicTo(18.8f, 4f, 21f, 6f, 21f, 8.8f)
                        cubicTo(21f, 12.5f, 18f, 16f, 12f, 20f)
                        close()
                    }, tint)
                }
                StudyGlyph.COMMENT -> {
                    drawPath(Path().apply {
                        moveTo(4f, 5f)
                        lineTo(20f, 5f)
                        lineTo(20f, 15.5f)
                        lineTo(9.5f, 15.5f)
                        lineTo(5f, 19.5f)
                        lineTo(5f, 15.5f)
                        lineTo(4f, 15.5f)
                        close()
                    }, tint, style = stroke)
                    line(8f, 9f, 16f, 9f)
                    line(8f, 12f, 13.5f, 12f)
                }
                StudyGlyph.SHARE -> {
                    drawCircle(tint, radius = 2.4f, center = Offset(18f, 5.5f), style = stroke)
                    drawCircle(tint, radius = 2.4f, center = Offset(6f, 12f), style = stroke)
                    drawCircle(tint, radius = 2.4f, center = Offset(18f, 18.5f), style = stroke)
                    line(8.2f, 10.8f, 15.8f, 6.7f)
                    line(8.2f, 13.2f, 15.8f, 17.3f)
                }
                StudyGlyph.FLAG -> {
                    line(5f, 3f, 5f, 21f)
                    drawPath(Path().apply {
                        moveTo(5f, 4f)
                        lineTo(18f, 4f)
                        lineTo(15.5f, 8.5f)
                        lineTo(18f, 13f)
                        lineTo(5f, 13f)
                    }, tint, style = stroke)
                }
                StudyGlyph.SHUFFLE -> {
                    line(3f, 7f, 8f, 7f)
                    line(8f, 7f, 15f, 17f)
                    line(15f, 17f, 21f, 17f)
                    line(18.5f, 14.5f, 21f, 17f)
                    line(18.5f, 19.5f, 21f, 17f)
                    line(3f, 17f, 8f, 17f)
                    line(15f, 7f, 21f, 7f)
                    line(18.5f, 4.5f, 21f, 7f)
                    line(18.5f, 9.5f, 21f, 7f)
                }
                StudyGlyph.MISTAKE -> {
                    drawCircle(tint, radius = 9f, center = Offset(12f, 12f), style = stroke)
                    line(12f, 7.5f, 12f, 12.8f)
                    drawCircle(tint, radius = 1f, center = Offset(12f, 16.2f))
                }
            }
        }
    }
}
