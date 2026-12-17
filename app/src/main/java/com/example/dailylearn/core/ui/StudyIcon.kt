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
    BACK, NEXT, TODAY, BOOK, CARDS, SEARCH, SPARK, TREE, PLAN, SAVED, PROFILE, CHECK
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
            }
        }
    }
}
