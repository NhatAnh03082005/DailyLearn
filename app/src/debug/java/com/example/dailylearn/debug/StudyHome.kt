package com.example.dailylearn.debug

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.dailylearn.R
import com.example.dailylearn.core.ui.FeatureScreen
import com.example.dailylearn.core.ui.StudyGlyph
import com.example.dailylearn.core.ui.StudyIcon
import com.example.dailylearn.core.ui.StudySection
import com.example.dailylearn.di.AccountIntegration
import com.example.dailylearn.di.DestinationGrid
import com.example.dailylearn.di.DestinationRow
import com.example.dailylearn.di.JourneyToday
import com.example.dailylearn.di.StartStudying
import com.example.dailylearn.di.StudyDestination
import com.example.dailylearn.feature.journey.presentation.CalendarUiState

internal enum class StudyTab(val route: String, @get:StringRes val label: Int, val icon: StudyGlyph) {
    TODAY("home", R.string.nav_today, StudyGlyph.TODAY),
    FILES("account", R.string.nav_files, StudyGlyph.BOOK),
    PRACTICE("practice", R.string.nav_practice, StudyGlyph.CARDS),
    ASSISTANT("assistant", R.string.nav_assistant, StudyGlyph.SPARK),
}

private val search = StudyDestination("knowledge", R.string.feature_knowledge, R.string.home_search_description, StudyGlyph.SEARCH)
private val flashcards = StudyDestination("flashcard", R.string.feature_flashcard, R.string.home_cards_description, StudyGlyph.CARDS)
private val solve = StudyDestination("assessment", R.string.feature_assessment, R.string.home_solve_description, StudyGlyph.CHECK)
private val assistant = StudyDestination("assistant", R.string.feature_assistant, R.string.home_assistant_description, StudyGlyph.SPARK)
private val plan = StudyDestination("study-planner", R.string.planner_title, R.string.home_plan_description, StudyGlyph.PLAN)
private val tree = StudyDestination("knowledge-tree", R.string.tree_title, R.string.home_tree_description, StudyGlyph.TREE)
private val saved = StudyDestination("knowledge-collection", R.string.collection_title, R.string.home_saved_description, StudyGlyph.SAVED)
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
        StudySection(stringResource(R.string.home_organize_section))
        if (account != null) DestinationRow(groupChat, open)
        listOf(flameReminder, studyCalendar, plan, tree, saved).forEach { DestinationRow(it, open) }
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
