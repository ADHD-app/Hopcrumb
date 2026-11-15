package app.hopcrumb.feature.navigation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.hopcrumb.core.common.Log
import app.hopcrumb.core.domain.model.ThemeMode
import app.hopcrumb.core.domain.port.AiStatusRepository
import app.hopcrumb.core.domain.port.SettingsRepository
import app.hopcrumb.core.domain.usecase.PlanDailyCheckIn
import app.hopcrumb.core.domain.usecase.ReconcileReminders
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * Root state of `App()`: the first screen (O1 until `Settings.onboardingCompleted`, else H1; AC-F1-1) and the theme
 * applied app-wide (AC-F11-2). Runs the app-open housekeeping once: tier resolution, reminder reconciliation and the
 * daily check-in plan (plan §6.3.4, §8.1).
 */
class AppViewModel(
    private val settings: SettingsRepository,
    private val aiStatus: AiStatusRepository,
    private val reconcileReminders: ReconcileReminders,
    private val planDailyCheckIn: PlanDailyCheckIn,
    /** Routines (docs/plans/ROUTINES.md R2, R5): today's occurrences and the next reminders, on every app open. */
    private val spawnDueOccurrences: app.hopcrumb.core.domain.usecase.SpawnDueOccurrences? = null,
    private val planRoutineReminders: app.hopcrumb.core.domain.usecase.PlanRoutineReminders? = null,
) : ViewModel() {
    private val start = MutableStateFlow<Screen?>(null)

    /** Null until settings are read; the stack is created once this is known. */
    val startKey: StateFlow<Screen?> = start.asStateFlow()

    val themeMode: StateFlow<ThemeMode> = settings.settings.map { it.themeMode }.distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.Eagerly, ThemeMode.SYSTEM)

    init {
        viewModelScope.launch {
            start.value = if (settings.settings.first().onboardingCompleted) Home else Welcome
        }
        viewModelScope.launch { housekeeping("ai refresh") { aiStatus.refresh() } }
        viewModelScope.launch { housekeeping("reconcile reminders") { reconcileReminders() } }
        viewModelScope.launch { housekeeping("daily check-in") { planDailyCheckIn() } }
        viewModelScope.launch {
            housekeeping("routines") {
                spawnDueOccurrences?.invoke()
                planRoutineReminders?.invoke()
            }
        }
    }

    private suspend fun housekeeping(what: String, block: suspend () -> Unit) {
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.tag("App").w(e) { "App open: $what failed" }
        }
    }
}
