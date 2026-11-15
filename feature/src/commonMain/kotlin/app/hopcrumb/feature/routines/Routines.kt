package app.hopcrumb.feature.routines

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.hopcrumb.core.designsystem.component.CardDivider
import app.hopcrumb.core.designsystem.component.HopcrumbTopBar
import app.hopcrumb.core.designsystem.component.NavigationRow
import app.hopcrumb.core.designsystem.component.Paragraph
import app.hopcrumb.core.designsystem.component.ScreenScaffold
import app.hopcrumb.core.designsystem.component.SecondaryButton
import app.hopcrumb.core.designsystem.component.SectionHeader
import app.hopcrumb.core.designsystem.component.TertiaryButton
import app.hopcrumb.core.designsystem.resources.Res
import app.hopcrumb.core.designsystem.resources.routines_add
import app.hopcrumb.core.designsystem.resources.routines_added
import app.hopcrumb.core.designsystem.resources.routines_none
import app.hopcrumb.core.designsystem.resources.routines_starters
import app.hopcrumb.core.designsystem.resources.routines_starters_sub
import app.hopcrumb.core.designsystem.resources.routines_steps
import app.hopcrumb.core.designsystem.resources.routines_stop
import app.hopcrumb.core.designsystem.resources.routines_title
import app.hopcrumb.core.designsystem.resources.routines_yours
import app.hopcrumb.core.designsystem.theme.Spacing
import app.hopcrumb.core.domain.logic.FinishTimeCalculator
import app.hopcrumb.core.domain.logic.StarterRoutines
import app.hopcrumb.core.domain.model.RoutineId
import app.hopcrumb.core.domain.model.TaskId
import app.hopcrumb.core.domain.port.LocalTimeCalculator
import app.hopcrumb.core.domain.port.RoutineRepository
import app.hopcrumb.core.domain.port.TaskRepository
import app.hopcrumb.core.domain.usecase.AddStarterRoutine
import app.hopcrumb.core.domain.usecase.StopRoutine
import app.hopcrumb.feature.navigation.NavAction
import app.hopcrumb.feature.navigation.NavEffects
import app.hopcrumb.feature.navigation.TaskDetail
import app.hopcrumb.feature.settings.SettingsCard
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

@Immutable
data class RoutineItem(
    val id: RoutineId,
    val title: String,
    val days: Int,
    val everyWeeks: Int,
    /** Reminder time, formatted for the phone's 12/24-hour setting; null without one. */
    val clock: String?,
    val stepCount: Int,
    /** The newest occurrence, opened on tap (its menu edits the routine); null before the first one. */
    val latestTaskId: TaskId?,
)

@Immutable
data class StarterItem(val id: String, val title: String, val days: Int, val stepCount: Int)

/** R1 Routines (docs/plans/ROUTINES.md R6): the user's routines and the free starters not added yet. */
@Immutable
data class RoutinesUiState(
    val routines: List<RoutineItem> = emptyList(),
    val starters: List<StarterItem> = emptyList(),
    val loading: Boolean = true,
    /** "Added. It shows on Home on the days it repeats." after adding a starter on this visit. */
    val justAdded: Boolean = false,
)

sealed interface RoutinesEvent {
    data object Back : RoutinesEvent
    data class Open(val id: RoutineId) : RoutinesEvent
    data class AddStarter(val id: String) : RoutinesEvent
    data class Stop(val id: RoutineId) : RoutinesEvent
}

class RoutinesViewModel(
    routines: RoutineRepository,
    tasks: TaskRepository,
    private val addStarter: AddStarterRoutine,
    private val stopRoutine: StopRoutine,
    private val localTime: LocalTimeCalculator,
) : ViewModel() {
    private val nav = NavEffects()
    val navigation: Flow<NavAction> = nav.actions
    private val added = MutableStateFlow(false)

    val uiState: StateFlow<RoutinesUiState> = combine(routines.observeActive(), tasks.observeTasks(), added) { rs, ts, justAdded ->
        RoutinesUiState(
            routines = rs.map { r ->
                RoutineItem(
                    id = r.id, title = r.title, days = r.rule.days, everyWeeks = r.rule.everyWeeks,
                    clock = r.reminderMinute?.let { FinishTimeCalculator.clockText(it, localTime.is24HourClock()) },
                    stepCount = r.steps.size,
                    latestTaskId = ts.filter { it.routineId == r.id }.maxByOrNull { it.occurrenceDay ?: Long.MIN_VALUE }?.id,
                )
            },
            starters = StarterRoutines.all.filter { s -> rs.none { it.title.equals(s.title, ignoreCase = true) } }
                .map { StarterItem(it.id, it.title, it.days, it.steps.size) },
            loading = false,
            justAdded = justAdded,
        )
    }.stateIn(viewModelScope, SharingStarted.Eagerly, RoutinesUiState())

    fun onEvent(event: RoutinesEvent) {
        when (event) {
            RoutinesEvent.Back -> nav.send(NavAction.Back)
            is RoutinesEvent.Open -> uiState.value.routines.firstOrNull { it.id == event.id }?.latestTaskId?.let {
                nav.send(NavAction.Push(TaskDetail(it.value)))
            }
            is RoutinesEvent.AddStarter -> viewModelScope.launch {
                val starter = StarterRoutines.all.firstOrNull { it.id == event.id } ?: return@launch
                addStarter(starter)
                added.value = true
            }
            is RoutinesEvent.Stop -> viewModelScope.launch { stopRoutine(event.id) }
        }
    }
}

/**
 * Tags: `routines_screen`, `routines_row_<i>`, `routines_stop_<i>`, `routines_starter_<id>`, `routines_add_<id>`,
 * `routines_added`.
 */
@Composable
fun RoutinesScreen(state: RoutinesUiState, onEvent: (RoutinesEvent) -> Unit, modifier: Modifier = Modifier) {
    ScreenScaffold(
        tag = "routines_screen",
        modifier = modifier,
        topBar = { HopcrumbTopBar(title = stringResource(Res.string.routines_title), onBack = { onEvent(RoutinesEvent.Back) }, tagPrefix = "routines") },
    ) {
        Column(
            modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = Spacing.xl),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            SectionHeader(stringResource(Res.string.routines_yours))
            if (state.routines.isEmpty() && !state.loading) {
                Paragraph(stringResource(Res.string.routines_none), muted = true, modifier = Modifier.padding(horizontal = Spacing.screenGutter))
            } else if (state.routines.isNotEmpty()) {
                SettingsCard {
                    state.routines.forEachIndexed { i, r ->
                        if (i > 0) CardDivider()
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            NavigationRow(
                                title = r.title,
                                subtitle = routineSummary(r.days, r.everyWeeks, r.clock) + " · " +
                                    stringResource(Res.string.routines_steps, r.stepCount.toString()),
                                onClick = { onEvent(RoutinesEvent.Open(r.id)) },
                                showChevron = false,
                                modifier = Modifier.weight(1f).testTag("routines_row_$i"),
                            )
                            TertiaryButton(
                                text = stringResource(Res.string.routines_stop),
                                onClick = { onEvent(RoutinesEvent.Stop(r.id)) },
                                modifier = Modifier.padding(end = Spacing.sm).testTag("routines_stop_$i"),
                            )
                        }
                    }
                }
            }
            if (state.justAdded) {
                Paragraph(stringResource(Res.string.routines_added), modifier = Modifier.padding(horizontal = Spacing.screenGutter).testTag("routines_added"))
            }
            if (state.starters.isNotEmpty()) {
                SectionHeader(stringResource(Res.string.routines_starters), modifier = Modifier.padding(top = Spacing.sm))
                Paragraph(stringResource(Res.string.routines_starters_sub), muted = true, modifier = Modifier.padding(horizontal = Spacing.screenGutter))
                SettingsCard {
                    state.starters.forEachIndexed { i, s ->
                        if (i > 0) CardDivider()
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.lg, vertical = Spacing.sm).testTag("routines_starter_${s.id}"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(s.title, style = MaterialTheme.typography.titleMedium)
                                Text(
                                    routineSummary(s.days, 1) + " · " + stringResource(Res.string.routines_steps, s.stepCount.toString()),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            SecondaryButton(
                                text = stringResource(Res.string.routines_add),
                                onClick = { onEvent(RoutinesEvent.AddStarter(s.id)) },
                                modifier = Modifier.testTag("routines_add_${s.id}"),
                            )
                        }
                    }
                }
            }
        }
    }
}
