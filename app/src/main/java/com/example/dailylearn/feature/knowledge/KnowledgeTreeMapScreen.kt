package com.example.dailylearn.feature.knowledge

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.dailylearn.R
import kotlin.math.roundToInt

private const val MAP_WIDTH = 1500f
private const val NODE_WIDTH = 180f
private const val NODE_HEIGHT = 80f
private const val MAX_Y = 100_000f

private data class MapPoint(val x: Float, val y: Float)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun KnowledgeTreeMapScreen(model: KnowledgeTreeViewModel, onBack: () -> Unit) {
    val state by model.state.collectAsStateWithLifecycle()
    var selectedId by rememberSaveable { mutableStateOf<String?>(null) }
    val points = remember(state.topics) {
        val result = mutableMapOf<String, MapPoint>()
        var row = 0
        fun place(parent: String?, depth: Int) {
            state.topics.filter { it.parentId == parent }.forEach { topic ->
                result[topic.id] = MapPoint(topic.mapX ?: (20f + depth * 220f).coerceAtMost(MAP_WIDTH - NODE_WIDTH),
                    topic.mapY ?: (20f + row++ * 110f))
                if (topic.mapY != null) row++
                place(topic.id, depth + 1)
            }
        }
        place(null, 0)
        result
    }
    val selected = state.topics.firstOrNull { it.id == selectedId }
    val selectedPoint = selected?.let { points[it.id] }
    val height = maxOf(700f, (points.values.maxOfOrNull { it.y } ?: 0f) + NODE_HEIGHT + 80f)
    val connectorColor = MaterialTheme.colorScheme.outline
    val density = LocalDensity.current

    Scaffold(topBar = {
        TopAppBar(
            title = { Text(stringResource(R.string.tree_map_title)) },
            navigationIcon = { TextButton(onClick = onBack) { Text(stringResource(R.string.back)) } },
        )
    }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp)) {
            Text(stringResource(R.string.tree_map_hint), style = MaterialTheme.typography.bodyMedium)
            if (state.saveFailed) Text(stringResource(R.string.tree_save_error), color = MaterialTheme.colorScheme.error)
            if (selected != null && selectedPoint != null) {
                Text(stringResource(R.string.tree_map_selected, selected.title), style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf(
                        Triple(R.string.tree_map_left, -40f, 0f),
                        Triple(R.string.tree_map_right, 40f, 0f),
                        Triple(R.string.tree_map_up, 0f, -40f),
                        Triple(R.string.tree_map_down, 0f, 40f),
                    ).forEach { (label, dx, dy) ->
                        OutlinedButton(enabled = !state.saving, onClick = {
                            model.moveOnMap(selected, (selectedPoint.x + dx).coerceIn(0f, MAP_WIDTH - NODE_WIDTH),
                                (selectedPoint.y + dy).coerceIn(0f, MAX_Y))
                        }) { Text(stringResource(label)) }
                    }
                }
            }
            Box(
                Modifier.fillMaxSize()
                    .horizontalScroll(rememberScrollState())
                    .verticalScroll(rememberScrollState())
            ) {
                Box(Modifier.width(MAP_WIDTH.dp).height(height.dp)) {
                    Canvas(Modifier.matchParentSize()) {
                        state.topics.forEach { topic ->
                            val parent = topic.parentId?.let(points::get)
                            val child = points[topic.id]
                            if (parent != null && child != null) {
                                drawLine(connectorColor,
                                    Offset((parent.x + NODE_WIDTH) * density.density, (parent.y + NODE_HEIGHT / 2) * density.density),
                                    Offset(child.x * density.density, (child.y + NODE_HEIGHT / 2) * density.density),
                                    strokeWidth = 2.dp.toPx())
                            }
                        }
                    }
                    state.topics.forEach { topic ->
                        val point = points[topic.id] ?: return@forEach
                        var offset by remember(topic.id, point) { mutableStateOf(point) }
                        Surface(
                            onClick = { selectedId = topic.id },
                            enabled = !state.saving,
                            color = if (topic.completed) MaterialTheme.colorScheme.tertiaryContainer
                                else MaterialTheme.colorScheme.primaryContainer,
                            shape = MaterialTheme.shapes.medium,
                            modifier = Modifier
                                .absoluteOffset { IntOffset((offset.x * density.density).roundToInt(), (offset.y * density.density).roundToInt()) }
                                .size(NODE_WIDTH.dp, NODE_HEIGHT.dp)
                                .testTag("tree-map-node-${topic.id}")
                                .pointerInput(topic.id, point, state.saving) {
                                    if (!state.saving) detectDragGestures(
                                        onDragEnd = {
                                            selectedId = topic.id
                                            val destination = offset
                                            offset = point
                                            model.moveOnMap(topic, destination.x, destination.y)
                                        },
                                        onDragCancel = { offset = point },
                                    ) { change, drag ->
                                        change.consume()
                                        offset = MapPoint(
                                            (offset.x + drag.x / density.density).coerceIn(0f, MAP_WIDTH - NODE_WIDTH),
                                            (offset.y + drag.y / density.density).coerceIn(0f, MAX_Y),
                                        )
                                    }
                                },
                        ) {
                            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.Center) {
                                Text(topic.title, style = MaterialTheme.typography.titleSmall, maxLines = 2,
                                    overflow = TextOverflow.Ellipsis)
                                Text(stringResource(if (topic.completed) R.string.tree_completed else R.string.tree_not_completed),
                                    style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }
            }
        }
    }
}
