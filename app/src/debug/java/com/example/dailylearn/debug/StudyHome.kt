package com.example.dailylearn.debug

import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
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
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.dailylearn.R
import com.example.dailylearn.core.ui.FeatureScreen
import com.example.dailylearn.core.ui.StudyGlyph
import com.example.dailylearn.core.ui.StudyIcon
import com.example.dailylearn.core.ui.StudySection
import com.example.dailylearn.feature.journey.presentation.CalendarUiState

internal enum class StudyTab(val route: String, @get:StringRes val label: Int, val icon: StudyGlyph) {
    TODAY("home", R.string.nav_today, StudyGlyph.TODAY),
    FILES("account", R.string.nav_files, StudyGlyph.BOOK),
    PRACTICE("practice", R.string.nav_practice, StudyGlyph.CARDS),
    ASSISTANT("assistant", R.string.nav_assistant, StudyGlyph.SPARK),
}

private data class StudyDestination(
    val route: String,
    @param:StringRes val title: Int,
    @param:StringRes val description: Int,
    val icon: StudyGlyph,
)

private val search = StudyDestination("knowledge", R.string.feature_knowledge, R.string.home_search_description, StudyGlyph.SEARCH)
private val flashcards = StudyDestination("flashcard", R.string.feature_flashcard, R.string.home_cards_description, StudyGlyph.CARDS)
private val solve = StudyDestination("assessment", R.string.feature_assessment, R.string.home_solve_description, StudyGlyph.CHECK)
private val assistant = StudyDestination("assistant", R.string.feature_assistant, R.string.home_assistant_description, StudyGlyph.SPARK)
private val plan = StudyDestination("study-planner", R.string.planner_title, R.string.home_plan_description, StudyGlyph.PLAN)
private val tree = StudyDestination("knowledge-tree", R.string.tree_title, R.string.home_tree_description, StudyGlyph.TREE)
private val saved = StudyDestination("knowledge-collection", R.string.collection_title, R.string.home_saved_description, StudyGlyph.SAVED)
private val community = StudyDestination(
    COMMUNITY_SAMPLE_ROUTE, R.string.community_sample_title, R.string.community_sample_description, StudyGlyph.SEARCH,
)
private val communityBoard = StudyDestination(
    com.example.dailylearn.di.COMMUNITY_BOARD_ROUTE,
    R.string.community_entry, R.string.community_entry_description, StudyGlyph.SEARCH,
)
private val progress = StudyDestination("assistant/progress", R.string.assistant_progress_title, R.string.home_progress_description, StudyGlyph.PLAN)
private val studyCalendar = StudyDestination("journey/calendar", R.string.journey_calendar_title, R.string.journey_home_description, StudyGlyph.PLAN)
private val starJourney = StudyDestination("journey/stars", R.string.star_title, R.string.star_home_description, StudyGlyph.SPARK)
private val flameReminder = StudyDestination("journey/reminder", R.string.flame_title, R.string.flame_home_description, StudyGlyph.PLAN)
private val groupChat = StudyDestination("group-chat", R.string.groupchat_title, R.string.groupchat_home_description, StudyGlyph.PROFILE)

@Composable
internal fun StudyNavigation(active: StudyTab, open: (StudyTab) -> Unit) {
    NavigationBar(
        containerColor = MaterialTheme.colorScheme.surface,
        tonalElevation = 0.dp,
    ) {
        StudyTab.entries.forEach { tab ->
            NavigationBarItem(
                selected = tab == active,
                onClick = { open(tab) },
                icon = { StudyIcon(tab.icon) },
                label = { Text(stringResource(tab.label), maxLines = 1) },
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    selectedTextColor = MaterialTheme.colorScheme.primary,
                    indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                ),
            )
        }
    }
}

@Composable
internal fun StudyHome(account: AccountIntegration?, journey: CalendarUiState, open: (String) -> Unit) {
    FeatureScreen(stringResource(R.string.app_name)) {
        val session = account?.ready?.session
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    if (session == null) stringResource(R.string.home_question)
                    else stringResource(R.string.home_greeting, session.displayName),
                    style = MaterialTheme.typography.headlineMedium,
                )
                Text(
                    session?.workspaceName ?: stringResource(R.string.fixture_mode),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            if (session != null) {
                val label = stringResource(R.string.library_profile)
                Surface(color = MaterialTheme.colorScheme.primaryContainer, shape = CircleShape) {
                    IconButton(
                        onClick = { open("account/profile") },
                        modifier = Modifier.semantics { contentDescription = label },
                    ) {
                        StudyIcon(StudyGlyph.PROFILE, tint = MaterialTheme.colorScheme.onPrimaryContainer)
                    }
                }
            }
        }
        if (account?.ready?.isOffline == true) {
            Text(stringResource(R.string.home_offline), color = MaterialTheme.colorScheme.error)
        }
        JourneyToday(journey) { open("journey/calendar") }
        DestinationRow(starJourney, open)
        StartStudying { open(StudyTab.FILES.route) }
        StudySection(stringResource(R.string.home_study_section))
        DestinationGrid(listOf(search, flashcards, solve, assistant), open)
        DestinationRow(if (account == null) community else communityBoard, open)
        StudySection(stringResource(R.string.home_organize_section))
        if (account != null) DestinationRow(groupChat, open)
        listOf(flameReminder, studyCalendar, plan, tree, saved).forEach { DestinationRow(it, open) }
    }
}

@Composable
private fun JourneyToday(state: CalendarUiState, onOpen: () -> Unit) {
    Surface(onClick = onOpen, modifier = Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.primaryContainer) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surface) {
                Box(Modifier.size(44.dp), contentAlignment = Alignment.Center) {
                    StudyIcon(StudyGlyph.SPARK, tint = MaterialTheme.colorScheme.primary)
                }
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                when {
                    state.loading -> Text(stringResource(R.string.journey_loading), style = MaterialTheme.typography.bodyMedium)
                    state.failed -> Text(stringResource(R.string.journey_error), style = MaterialTheme.typography.bodyMedium)
                    else -> {
                        Text(stringResource(if (state.status.learnedToday) R.string.journey_today_lit else R.string.journey_today_unlit),
                            style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onPrimaryContainer)
                        Text(pluralStringResource(R.plurals.journey_streak, state.status.currentStreak, state.status.currentStreak),
                            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onPrimaryContainer)
                    }
                }
            }
            StudyIcon(StudyGlyph.NEXT, tint = MaterialTheme.colorScheme.onPrimaryContainer)
        }
    }
}

@Composable
internal fun StudyPractice(onBack: () -> Unit, open: (String) -> Unit) {
    FeatureScreen(stringResource(R.string.practice_title), onBack) {
        StudySection(
            stringResource(R.string.practice_heading),
            stringResource(R.string.practice_description),
        )
        listOf(
            StudyDestination("training/decks", R.string.practice_decks, R.string.practice_deck_hint, StudyGlyph.CARDS),
            StudyDestination("training/exams", R.string.practice_exams, R.string.practice_exam_hint, StudyGlyph.CHECK),
            StudyDestination("training/history", R.string.practice_history, R.string.practice_history_hint, StudyGlyph.SAVED),
            solve, progress,
        ).forEach { DestinationRow(it, open) }
    }
}

@Composable
private fun StartStudying(onOpenLibrary: () -> Unit) {
    val softWhite = Color(0xFFF3EFFC)
    Surface(shape = MaterialTheme.shapes.extraLarge, color = Color(0xFF332665), contentColor = softWhite) {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val showArt = maxWidth >= 310.dp && LocalDensity.current.fontScale <= 1.25f
            val artWidth = 108.dp
            Box(Modifier.fillMaxWidth().padding(20.dp)) {
                if (showArt) {
                    NotebookArt(Modifier.align(Alignment.TopEnd).size(artWidth, 106.dp))
                }
                Column(
                    modifier = Modifier.fillMaxWidth().padding(end = if (showArt) artWidth else 0.dp),
                    verticalArrangement = Arrangement.spacedBy(9.dp),
                ) {
                    Text(
                        stringResource(R.string.home_start_title),
                        style = MaterialTheme.typography.headlineSmall,
                    )
                    Text(
                        stringResource(R.string.home_start_description),
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color(0xFFDCD5F6),
                    )
                    Button(
                        onClick = onOpenLibrary,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFFBEEBDA), contentColor = Color(0xFF173C31),
                        ),
                    ) { Text(stringResource(R.string.feature_account)) }
                }
            }
        }
    }
}

@Composable
private fun NotebookArt(modifier: Modifier) {
    Canvas(modifier) {
        withTransform({ scale(size.width / 108f, size.height / 106f, Offset.Zero) }) {
            drawCircle(
                brush = Brush.radialGradient(
                    listOf(Color(0xFF8069CF), Color(0xFF524096)),
                    center = Offset(54f, 53f), radius = 47f,
                ),
                radius = 47f,
                center = Offset(55f, 53f),
            )
            rotate(-13f, Offset(61f, 54f)) {
                drawRoundRect(Color(0xFF23194D), Offset(35f, 27f), Size(50f, 65f), CornerRadius(9f))
                drawRoundRect(Color(0xFFBEEBDA), Offset(29f, 22f), Size(50f, 64f), CornerRadius(8f))
                drawRoundRect(Color(0xFFF7FBFF), Offset(35f, 22f), Size(44f, 64f), CornerRadius(7f))
                drawRoundRect(Color(0xFFDBD3FB), Offset(45f, 39f), Size(22f, 5f), CornerRadius(2f))
                drawLine(Color(0xFF948AB9), Offset(45f, 54f), Offset(68f, 54f), 2f)
                drawLine(Color(0xFF948AB9), Offset(45f, 61f), Offset(62f, 61f), 2f)
                drawPath(Path().apply {
                    moveTo(61f, 22f)
                    lineTo(70f, 22f)
                    lineTo(70f, 36f)
                    lineTo(65.5f, 33f)
                    lineTo(61f, 36f)
                    close()
                }, Color(0xFF69BFA5))
            }
            drawCircle(Color(0xFFE3DAFF), 3f, Offset(93f, 24f))
            drawCircle(Color(0xFFC3F5E3), 2.5f, Offset(14f, 72f))
        }
    }
}

@Composable
private fun DestinationGrid(destinations: List<StudyDestination>, open: (String) -> Unit) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val compact = maxWidth < 290.dp || LocalDensity.current.fontScale > 1.25f
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (compact) {
                destinations.forEach { DestinationRow(it, open) }
            } else {
                destinations.chunked(2).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        row.forEach { destination ->
                            DestinationCard(destination, open, Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DestinationCard(destination: StudyDestination, open: (String) -> Unit, modifier: Modifier) {
    Surface(
        onClick = { open(destination.route) },
        modifier = modifier,
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            FeatureMark(destination.icon)
            Text(stringResource(destination.title), style = MaterialTheme.typography.titleSmall)
            Text(
                stringResource(destination.description),
                minLines = 2,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun DestinationRow(destination: StudyDestination, open: (String) -> Unit) {
    Surface(
        onClick = { open(destination.route) },
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Row(
            Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            FeatureMark(destination.icon)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(stringResource(destination.title), style = MaterialTheme.typography.titleSmall)
                Text(
                    stringResource(destination.description),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            StudyIcon(StudyGlyph.NEXT, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun FeatureMark(icon: StudyGlyph) {
    val cool = icon == StudyGlyph.BOOK || icon == StudyGlyph.CARDS || icon == StudyGlyph.TREE
    val colors = MaterialTheme.colorScheme
    Surface(
        color = if (cool) colors.tertiaryContainer else colors.primaryContainer,
        contentColor = if (cool) colors.onTertiaryContainer else colors.onPrimaryContainer,
        shape = MaterialTheme.shapes.small,
    ) {
        Box(Modifier.size(36.dp), contentAlignment = Alignment.Center) { StudyIcon(icon) }
    }
}
