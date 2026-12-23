package com.example.dailylearn.feature.streak

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

@Composable
internal fun DailyLearnPetArt(
    stage: PetStage,
    isLitToday: Boolean,
    contentDesc: String,
    modifier: Modifier = Modifier,
) {
    val glowColor = if (isLitToday) Color(0xFFFFD89B) else Color(0xFFD6D3F5)
    val glowCenter = if (isLitToday) Color(0xFFFFB26B) else Color(0xFF9F96E8)
    Canvas(modifier.size(88.dp).semantics { contentDescription = contentDesc }) {
        withTransform({ scale(size.width / 88f, size.height / 88f, Offset.Zero) }) {
            // Soft halo behind the mascot.
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(glowCenter.copy(alpha = 0.55f), glowColor.copy(alpha = 0.12f)),
                    center = Offset(44f, 44f),
                    radius = 40f,
                ),
                radius = 40f,
                center = Offset(44f, 44f),
            )

            // Warm woven nest base.
            drawOval(
                color = Color(0xFF6B5344),
                topLeft = Offset(16f, 62f),
                size = Size(56f, 18f),
            )
            drawOval(
                color = Color(0xFF8C6E58),
                topLeft = Offset(20f, 60f),
                size = Size(48f, 12f),
            )

            when (stage) {
                PetStage.EGG -> {
                    drawOval(
                        color = Color(0xFFF7F5FF),
                        topLeft = Offset(25f, 18f),
                        size = Size(38f, 48f),
                    )
                    drawOval(
                        color = Color(0xFF4338A4),
                        topLeft = Offset(25f, 18f),
                        size = Size(38f, 48f),
                        style = Stroke(width = 2.5f),
                    )
                    // Lavender & mint spots on the egg shell.
                    drawCircle(Color(0xFFB3A6FF), radius = 5f, center = Offset(37f, 34f))
                    drawCircle(Color(0xFF7FD1B9), radius = 4f, center = Offset(51f, 44f))
                    drawCircle(Color(0xFFDBD3FB), radius = 3f, center = Offset(39f, 52f))
                }
                PetStage.HATCHLING -> {
                    // Little sprout leaf on head.
                    drawLine(Color(0xFF1B6B54), Offset(44f, 22f), Offset(44f, 12f), strokeWidth = 3f, cap = StrokeCap.Round)
                    drawOval(Color(0xFF48B591), Offset(33f, 10f), Size(12f, 7f))
                    drawOval(Color(0xFF7FD1B9), Offset(44f, 10f), Size(12f, 7f))
                    // Round chick body.
                    drawOval(Color(0xFFECE9FF), Offset(22f, 22f), Size(44f, 42f))
                    drawOval(Color(0xFF4338A4), Offset(22f, 22f), Size(44f, 42f), style = Stroke(2.2f))
                    // Cheeks and expressive eyes.
                    drawCircle(Color(0xFFFFB2BC), radius = 4f, center = Offset(30f, 44f))
                    drawCircle(Color(0xFFFFB2BC), radius = 4f, center = Offset(58f, 44f))
                    drawCircle(Color(0xFF1C2440), radius = 3.6f, center = Offset(36f, 38f))
                    drawCircle(Color(0xFF1C2440), radius = 3.6f, center = Offset(52f, 38f))
                    drawCircle(Color.White, radius = 1.2f, center = Offset(37.2f, 36.8f))
                    drawCircle(Color.White, radius = 1.2f, center = Offset(53.2f, 36.8f))
                    // Small smile beak.
                    drawPath(Path().apply {
                        moveTo(41f, 42f)
                        lineTo(47f, 42f)
                        lineTo(44f, 47f)
                        close()
                    }, Color(0xFFF59E0B))
                }
                PetStage.ADULT -> {
                    // Scholar crest wings & body.
                    drawOval(Color(0xFF4338A4), Offset(12f, 34f), Size(18f, 24f))
                    drawOval(Color(0xFF4338A4), Offset(58f, 34f), Size(18f, 24f))
                    drawOval(Color(0xFFECE9FF), Offset(19f, 18f), Size(50f, 48f))
                    drawOval(Color(0xFF4338A4), Offset(19f, 18f), Size(50f, 48f), style = Stroke(2.4f))
                    // Golden scholar star crown.
                    drawPath(Path().apply {
                        moveTo(32f, 21f)
                        lineTo(36f, 11f)
                        lineTo(44f, 17f)
                        lineTo(52f, 11f)
                        lineTo(56f, 21f)
                        close()
                    }, Color(0xFFF59E0B))
                    // Mint scholar scarf.
                    drawRoundRect(Color(0xFF1B6B54), Offset(24f, 48f), Size(40f, 8f), CornerRadius(4f))
                    drawRoundRect(Color(0xFF7FD1B9), Offset(49f, 52f), Size(7f, 13f), CornerRadius(3f))
                    // Confident eyes and smile.
                    drawCircle(Color(0xFF1C2440), radius = 3.8f, center = Offset(35f, 35f))
                    drawCircle(Color(0xFF1C2440), radius = 3.8f, center = Offset(53f, 35f))
                    drawCircle(Color.White, radius = 1.3f, center = Offset(36.2f, 33.8f))
                    drawCircle(Color.White, radius = 1.3f, center = Offset(54.2f, 33.8f))
                    drawPath(Path().apply {
                        moveTo(41f, 39f)
                        lineTo(47f, 39f)
                        lineTo(44f, 44.5f)
                        close()
                    }, Color(0xFFF59E0B))
                }
            }
        }
    }
}

@Composable
internal fun StreakFlameBadge(
    isLitToday: Boolean,
    label: String,
    modifier: Modifier = Modifier,
) {
    val container = if (isLitToday) Color(0xFFFFF0D9) else MaterialTheme.colorScheme.surfaceContainerHigh
    val content = if (isLitToday) Color(0xFF9A3412) else MaterialTheme.colorScheme.onSurfaceVariant
    val flameFill = if (isLitToday) Color(0xFFEA580C) else MaterialTheme.colorScheme.outline
    Surface(
        modifier = modifier,
        color = container,
        contentColor = content,
        shape = MaterialTheme.shapes.small,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Canvas(Modifier.size(16.dp)) {
                withTransform({ scale(size.width / 24f, size.height / 24f, Offset.Zero) }) {
                    val path = Path().apply {
                        moveTo(12f, 2f)
                        cubicTo(16.5f, 6.5f, 19.5f, 10f, 19.5f, 14f)
                        cubicTo(19.5f, 18.2f, 16.2f, 21.5f, 12f, 21.5f)
                        cubicTo(7.8f, 21.5f, 4.5f, 18.2f, 4.5f, 14f)
                        cubicTo(4.5f, 11f, 6.2f, 8.5f, 8f, 6.8f)
                        cubicTo(8.3f, 8.8f, 9.5f, 10f, 10.4f, 10.4f)
                        cubicTo(10.1f, 7.2f, 11f, 4.6f, 12f, 2f)
                        close()
                    }
                    if (isLitToday) {
                        drawPath(path, flameFill)
                        drawCircle(Color(0xFFFDE047), radius = 3.5f, center = Offset(12f, 16f))
                    } else {
                        drawPath(path, flameFill, style = Stroke(2f))
                    }
                }
            }
            Text(label, style = MaterialTheme.typography.labelMedium)
        }
    }
}
