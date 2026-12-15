package com.example.dailylearn.feature.account.scan

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics

/**
 * Shows the rotated page and lets the user drag its four corners. The edited corners are reported when a drag
 * ends, so the page is reprocessed once per adjustment.
 */
@Composable
internal fun CornerEditor(
    image: Bitmap,
    corners: PageCorners,
    description: String,
    onCornersChanged: (PageCorners) -> Unit,
    modifier: Modifier = Modifier,
) {
    var draft by remember(image, corners) { mutableStateOf(corners) }
    var activeCorner by remember { mutableIntStateOf(-1) }
    val latestDraft by rememberUpdatedState(draft)
    val accent = Color(0xFF1E88E5)
    Box(
        modifier
            .fillMaxWidth()
            .aspectRatio(image.width.toFloat() / image.height)
            .semantics { contentDescription = description }
    ) {
        Image(image.asImageBitmap(), contentDescription = null, contentScale = ContentScale.FillBounds,
            modifier = Modifier.fillMaxSize())
        Canvas(
            Modifier
                .fillMaxSize()
                .pointerInput(image) {
                    detectDragGestures(
                        onDragStart = { start ->
                            val points = latestDraft.points.map { Offset(it.x * size.width, it.y * size.height) }
                            val nearest = points.indices.minBy { (points[it] - start).getDistance() }
                            activeCorner = if ((points[nearest] - start).getDistance() < 72f * density) nearest else -1
                        },
                        onDragEnd = {
                            if (activeCorner >= 0 && latestDraft.isValid) onCornersChanged(latestDraft)
                            if (!latestDraft.isValid) draft = corners
                            activeCorner = -1
                        },
                        onDragCancel = {
                            draft = corners
                            activeCorner = -1
                        },
                    ) { change, _ ->
                        if (activeCorner < 0) return@detectDragGestures
                        change.consume()
                        draft = latestDraft.with(
                            activeCorner,
                            NormalizedPoint(change.position.x / size.width, change.position.y / size.height),
                        )
                    }
                }
        ) {
            val points = draft.points.map { Offset(it.x * size.width, it.y * size.height) }
            val outline = Path().apply {
                moveTo(points[0].x, points[0].y)
                points.drop(1).forEach { lineTo(it.x, it.y) }
                close()
            }
            drawPath(outline, if (draft.isValid) accent else Color.Red, style = Stroke(width = 3f * density))
            points.forEachIndexed { index, point ->
                drawCircle(Color.White, radius = 14f * density, center = point)
                drawCircle(if (index == activeCorner) Color.Red else accent, radius = 10f * density, center = point)
            }
        }
    }
}
