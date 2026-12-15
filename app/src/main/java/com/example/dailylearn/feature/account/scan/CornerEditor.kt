package com.example.dailylearn.feature.account.scan

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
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
    val latestOnCornersChanged by rememberUpdatedState(onCornersChanged)
    val accent = Color(0xFF1E88E5)
    Box(
        // Without a height limit from the caller this fills the width; with one, the page keeps its shape.
        modifier.aspectRatio(image.width.toFloat() / image.height)
            .semantics { contentDescription = description }
    ) {
        Image(image.asImageBitmap(), contentDescription = null, contentScale = ContentScale.FillBounds,
            modifier = Modifier.fillMaxSize())
        Canvas(
            Modifier
                .fillMaxSize()
                // Restarted with the corners so the gesture always edits the draft that is on screen.
                .pointerInput(image, corners) {
                    // Only a touch that starts on a handle edits the page; other drags scroll the screen.
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val points = draft.points.map { Offset(it.x * size.width, it.y * size.height) }
                        val nearest = points.indices.minBy { (points[it] - down.position).getDistance() }
                        if ((points[nearest] - down.position).getDistance() > HANDLE_TOUCH_RADIUS_DP * density) {
                            return@awaitEachGesture
                        }
                        down.consume()
                        activeCorner = nearest
                        val completed = drag(down.id) { change ->
                            change.consume()
                            draft = draft.with(
                                nearest,
                                NormalizedPoint(
                                    (change.position.x / size.width).coerceIn(0f, 1f),
                                    (change.position.y / size.height).coerceIn(0f, 1f),
                                ),
                            )
                        }
                        if (completed && draft.isValid) latestOnCornersChanged(draft) else draft = corners
                        activeCorner = -1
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

private const val HANDLE_TOUCH_RADIUS_DP = 36f
