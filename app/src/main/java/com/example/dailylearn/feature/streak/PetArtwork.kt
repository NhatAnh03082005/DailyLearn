package com.example.dailylearn.feature.streak

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.example.dailylearn.R

@Composable
internal fun DailyLearnPetArt(
    stage: PetStage,
    isLitToday: Boolean,
    contentDesc: String,
    modifier: Modifier = Modifier,
) {
    val drawableRes = when (stage) {
        PetStage.EGG -> R.drawable.pet_flame_egg
        PetStage.HATCHLING -> R.drawable.pet_flame_hatchling
        PetStage.ADULT -> R.drawable.pet_flame_adult
    }
    val border = if (isLitToday) {
        BorderStroke(2.5.dp, Color(0xFFF59E0B))
    } else {
        BorderStroke(2.dp, MaterialTheme.colorScheme.outlineVariant)
    }
    val unlitFilter = remember {
        ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0.32f) })
    }
    Surface(
        modifier = modifier.size(100.dp),
        shape = CircleShape,
        border = border,
        color = Color(0xFFEAF3F7),
    ) {
        Image(
            painter = painterResource(drawableRes),
            contentDescription = contentDesc,
            contentScale = ContentScale.Crop,
            alpha = if (isLitToday) 1f else 0.88f,
            colorFilter = if (isLitToday) null else unlitFilter,
            modifier = Modifier.fillMaxSize(),
        )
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
