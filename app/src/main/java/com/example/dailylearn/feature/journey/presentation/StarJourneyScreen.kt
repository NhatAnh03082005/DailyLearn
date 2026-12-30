package com.example.dailylearn.feature.journey.presentation

import androidx.annotation.StringRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.dailylearn.R
import com.example.dailylearn.core.ui.FeatureScreen
import com.example.dailylearn.core.ui.StudyPanel
import com.example.dailylearn.feature.journey.domain.StarJourney
import com.example.dailylearn.feature.journey.domain.StarJourneyProgress
import kotlinx.coroutines.launch

@Composable
internal fun StarJourneyScreen(model: StarJourneyViewModel, onBack: () -> Unit, onPractice: () -> Unit) {
    val state by model.state.collectAsStateWithLifecycle()
    val loadingLabel = stringResource(R.string.journey_loading)
    FeatureScreen(stringResource(R.string.star_title), onBack) {
        Text(stringResource(R.string.star_heading), style = MaterialTheme.typography.headlineMedium,
            modifier = Modifier.semantics { heading() })
        Text(stringResource(R.string.star_intro), style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        when {
            state.loading -> CircularProgressIndicator(Modifier.semantics {
                contentDescription = loadingLabel
            })
            state.failed -> StudyPanel {
                Text(stringResource(R.string.journey_error), color = MaterialTheme.colorScheme.error)
                OutlinedButton(onClick = model::retry) { Text(stringResource(R.string.journey_retry)) }
            }
            else -> StarJourneyContent(state.progress, onPractice)
        }
    }
}

@Composable
private fun StarJourneyContent(progress: StarJourneyProgress, onPractice: () -> Unit) {
    // A previously viewed stop may no longer belong to the active profile.
    var requestedScene by rememberSaveable { mutableIntStateOf(-1) }
    val sceneRequester = remember { BringIntoViewRequester() }
    val scope = rememberCoroutineScope()
    val latest = progress.unlockedMilestones.lastOrNull() ?: 0
    val scene = requestedScene.takeIf { it in progress.unlockedMilestones } ?: latest
    JourneyScene(scene, Modifier.bringIntoViewRequester(sceneRequester))
    ProgressCard(progress, onPractice)
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(stringResource(R.string.star_map_title), style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.semantics { heading() })
        Text(stringResource(R.string.star_map_subtitle), style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    Column {
        StarJourney.milestones.forEachIndexed { index, milestone ->
            if (index > 0) {
                val line = MaterialTheme.colorScheme.outlineVariant
                Canvas(Modifier.padding(start = 35.dp).size(width = 2.dp, height = 16.dp)) {
                    drawLine(line, Offset(size.width / 2, 0f), Offset(size.width / 2, size.height), strokeWidth = 2.dp.toPx())
                }
            }
            val unlocked = milestone in progress.unlockedMilestones
            MilestoneRow(milestone, unlocked, scene == milestone) {
                requestedScene = milestone
                scope.launch { sceneRequester.bringIntoView() }
            }
        }
    }
    Text(stringResource(R.string.star_keep_forever), style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun JourneyScene(scene: Int, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val sceneColor = when (scene) {
        3 -> colors.secondaryContainer
        7 -> colors.tertiaryContainer
        14 -> colors.primaryContainer
        else -> colors.surfaceVariant
    }
    Surface(modifier = modifier, shape = MaterialTheme.shapes.extraLarge, color = sceneColor) {
        Column(Modifier.fillMaxWidth()) {
            Box(Modifier.fillMaxWidth().height(230.dp).background(
                Brush.verticalGradient(listOf(sceneColor, colors.surface.copy(alpha = .48f))))) {
                SceneSky(scene, colors.primary, colors.tertiary, Modifier.fillMaxSize())
                Image(painterResource(R.drawable.journey_pet),
                    contentDescription = stringResource(R.string.star_pet_description),
                    modifier = Modifier.align(Alignment.BottomCenter).size(220.dp))
                Surface(Modifier.align(Alignment.TopStart).padding(16.dp), shape = MaterialTheme.shapes.large,
                    color = colors.surface.copy(alpha = .82f)) {
                    Text(stringResource(R.string.star_companion), Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        color = colors.onSurface, style = MaterialTheme.typography.labelMedium)
                }
            }
            Column(Modifier.padding(start = 20.dp, end = 20.dp, bottom = 20.dp, top = 6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(stringResource(sceneTitle(scene)), style = MaterialTheme.typography.titleLarge,
                    color = colors.onSurface)
                Text(stringResource(sceneDescription(scene)), style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun SceneSky(scene: Int, primary: Color, accent: Color, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        listOf(Offset(.13f, .28f), Offset(.82f, .24f), Offset(.72f, .48f), Offset(.23f, .58f)).forEachIndexed { index, point ->
            val center = Offset(point.x * w, point.y * h)
            val radius = if (index == 1) 5.dp.toPx() else 3.dp.toPx()
            drawCircle(if (scene >= 1) accent else primary, radius, center, alpha = .65f)
        }
        if (scene >= 3) {
            drawCircle(accent, 26.dp.toPx(), Offset(w * .80f, h * .26f), alpha = .25f)
            drawCircle(accent, 17.dp.toPx(), Offset(w * .80f, h * .26f), alpha = .50f)
            // A small garden grows beside the companion from the second stop.
            listOf(.09f, .17f, .25f).forEachIndexed { index, x ->
                val base = Offset(w * x, h * .94f)
                val tip = Offset(w * x, h * (.76f - index * .03f))
                drawLine(primary, base, tip, strokeWidth = 2.dp.toPx(), alpha = .35f)
                drawCircle(accent, 5.dp.toPx(), tip, alpha = .55f)
                drawCircle(primary, 3.dp.toPx(), Offset(tip.x + 6.dp.toPx(), tip.y + 10.dp.toPx()), alpha = .4f)
            }
        }
        if (scene >= 7) {
            drawCircle(primary, 25.dp.toPx(), Offset(w * .18f, h * .73f), alpha = .13f)
            drawCircle(primary, 20.dp.toPx(), Offset(w * .25f, h * .73f), alpha = .13f)
            drawCircle(primary, 18.dp.toPx(), Offset(w * .12f, h * .75f), alpha = .13f)
        }
        if (scene >= 14) {
            val roof = Path().apply {
                moveTo(w * .75f, h * .79f); lineTo(w * .87f, h * .65f)
                lineTo(w * .97f, h * .79f); close()
            }
            drawPath(roof, accent, alpha = .4f)
            drawRect(accent, Offset(w * .79f, h * .79f), androidx.compose.ui.geometry.Size(w * .15f, h * .12f), alpha = .23f)
            val stars = listOf(Offset(w * .61f, h * .18f), Offset(w * .72f, h * .12f), Offset(w * .83f, h * .19f))
            stars.zipWithNext().forEach { (a, b) -> drawLine(primary, a, b, strokeWidth = 1.dp.toPx(), alpha = .4f) }
            stars.forEach { drawCircle(primary, 3.dp.toPx(), it, alpha = .7f) }
        }
    }
}

@Composable
private fun ProgressCard(progress: StarJourneyProgress, onPractice: () -> Unit) {
    StudyPanel {
        Text(stringResource(R.string.star_progress_label), style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary)
        Text(pluralStringResource(R.plurals.star_count, progress.stars, progress.stars),
            style = MaterialTheme.typography.titleLarge)
        val target = progress.nextMilestone
        if (target != null) {
            LinearProgressIndicator(progress = { (progress.stars.toFloat() / target).coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth())
            Text(pluralStringResource(R.plurals.star_remaining, progress.starsToNext, progress.starsToNext),
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            Text(stringResource(R.string.star_all_unlocked), style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (progress.stars == 0) Button(onClick = onPractice) { Text(stringResource(R.string.star_start_action)) }
    }
}

@Composable
private fun MilestoneRow(milestone: Int, unlocked: Boolean, selected: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(onClick = onClick, enabled = unlocked, modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = if (selected) colors.primaryContainer else colors.surfaceVariant.copy(alpha = .5f)) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Surface(shape = CircleShape, color = if (unlocked) colors.primary else colors.surfaceVariant) {
                Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                    Text(if (unlocked) "✦" else milestone.toString(),
                        color = if (unlocked) colors.onPrimary else colors.onSurfaceVariant,
                        style = MaterialTheme.typography.titleLarge)
                }
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(stringResource(sceneTitle(milestone)), style = MaterialTheme.typography.titleSmall,
                    color = colors.onSurface)
                Text(pluralStringResource(R.plurals.star_milestone, milestone, milestone), style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant)
            }
            Text(stringResource(if (selected) R.string.star_current else if (unlocked) R.string.star_unlocked else R.string.star_locked),
                style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
        }
    }
}

@StringRes private fun sceneTitle(scene: Int): Int = when (scene) {
    1 -> R.string.star_scene_1
    3 -> R.string.star_scene_3
    7 -> R.string.star_scene_7
    14 -> R.string.star_scene_14
    else -> R.string.star_scene_start
}

@StringRes private fun sceneDescription(scene: Int): Int = when (scene) {
    1 -> R.string.star_scene_1_desc
    3 -> R.string.star_scene_3_desc
    7 -> R.string.star_scene_7_desc
    14 -> R.string.star_scene_14_desc
    else -> R.string.star_scene_start_desc
}
