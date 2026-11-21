package app.hopcrumb.feature.review

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.hopcrumb.core.domain.logic.TaskRules
import app.hopcrumb.core.domain.logic.TaskRules.touched
import app.hopcrumb.core.domain.model.BrainDumpId
import app.hopcrumb.core.domain.model.SplitMethod
import app.hopcrumb.core.domain.model.TaskId
import app.hopcrumb.core.domain.port.BrainDumpRepository
import app.hopcrumb.core.domain.port.Clock
import app.hopcrumb.core.domain.port.TaskRepository
import app.hopcrumb.core.domain.usecase.ProcessDump
import app.hopcrumb.core.domain.usecase.SaveReviewedTasks
import app.hopcrumb.feature.navigation.NavAction
import app.hopcrumb.feature.navigation.NavEffects
import app.hopcrumb.feature.navigation.ReviewTasks
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * D2 Review tasks (F3). Proposed titles are the ones "Sort it out" produced ([ReviewTasks.proposed]: AI titles, or the
 * rule splitter's on NONE / fallback), else the rule splitter over the stored dump or over the task title for "Split
 * into separate tasks" (AC-F3-11); rows are edited, split, merged and deleted (Undo 5 s) in
 * memory and saved with [SaveReviewedTasks] (AC-F3-6..8), then the user lands on H1.
 */
class ReviewViewModel(
    private val key: ReviewTasks,
    private val dumps: BrainDumpRepository,
    private val tasks: TaskRepository,
    private val processDump: ProcessDump,
    private val saveReviewedTasks: SaveReviewedTasks,
    private val clock: Clock,
) : ViewModel() {
    private val state = MutableStateFlow(ReviewUiState(streaming = true))
    val uiState: StateFlow<ReviewUiState> = state.asStateFlow()
    private val nav = NavEffects()
    val navigation: Flow<NavAction> = nav.actions

    private var nextKey = 0L
    private var nextUndoId = 0L
    private var lastRemoved: Pair<Int, ReviewRow>? = null
    private var saving = false

    init {
        viewModelScope.launch { load() }
    }

    private suspend fun load() {
        val proposed = key.proposed?.map(TaskRules::cleanTitle)?.filter { it.isNotEmpty() }?.distinct().orEmpty()
        if (proposed.isNotEmpty()) {
            state.value = ReviewUiState(
                rows = proposed.map { ReviewRow(++nextKey, it) },
                streaming = false,
                nothingDetected = proposed.size <= 1,
            )
            return
        }
        val source = when {
            key.fromTaskId != null -> tasks.getTask(TaskId(key.fromTaskId))?.title
            key.dumpId != null -> dumps.get(BrainDumpId(key.dumpId))?.rawText
            else -> null
        }.orEmpty()
        val titles = processDump.ruleSplit(source).ifEmpty { listOfNotNull(TaskRules.cleanTitle(source).ifEmpty { null }) }
        state.value = ReviewUiState(
            rows = titles.map { ReviewRow(++nextKey, it) },
            streaming = false,
            nothingDetected = titles.size <= 1,
        )
    }

    fun onEvent(event: ReviewEvent) {
        when (event) {
            is ReviewEvent.TitleChanged -> updateRows { rows ->
                rows.map { if (it.key == event.key) it.copy(title = event.title.take(TaskRules.MAX_TITLE_CHARS)) else it }
            }
            is ReviewEvent.Split -> split(event.key, event.cursor)
            is ReviewEvent.MergeWithNext -> updateRows { rows ->
                val i = rows.indexOfFirst { it.key == event.key }
                if (i < 0 || i == rows.lastIndex) return@updateRows rows
                val merged = listOf(rows[i].title.trim(), rows[i + 1].title.trim()).filter { it.isNotEmpty() }.joinToString(" and ")
                rows.toMutableList().apply {
                    set(i, rows[i].copy(title = merged.take(TaskRules.MAX_TITLE_CHARS)))
                    removeAt(i + 1)
                }
            }
            is ReviewEvent.Delete -> {
                val rows = state.value.rows
                val i = rows.indexOfFirst { it.key == event.key }
                if (i < 0) return
                lastRemoved = i to rows[i]
                state.update {
                    it.copy(rows = rows - rows[i], undo = ReviewUndo(++nextUndoId, ReviewUndoKind.TASK_REMOVED))
                }
            }
            ReviewEvent.AddTask -> {
                val row = ReviewRow(++nextKey, "")
                state.update { it.copy(rows = it.rows + row, focusRowKey = row.key) }
            }
            is ReviewEvent.Undo -> {
                val removed = lastRemoved
                if (state.value.undo?.id != event.undoId || removed == null) return
                lastRemoved = null
                state.update {
                    val rows = it.rows.toMutableList().apply { add(removed.first.coerceAtMost(size), removed.second) }
                    it.copy(rows = rows, undo = null)
                }
            }
            is ReviewEvent.UndoDismissed -> state.update { if (it.undo?.id == event.undoId) it.copy(undo = null) else it }
            ReviewEvent.CancelStreaming -> state.update { it.copy(streaming = false) }
            ReviewEvent.Save -> save()
            ReviewEvent.Back -> nav.send(NavAction.Back)
        }
    }

    private fun split(rowKey: Long, cursor: Int) {
        val rows = state.value.rows
        val i = rows.indexOfFirst { it.key == rowKey }
        if (i < 0) return
        val title = rows[i].title
        val at = cursor.coerceIn(0, title.length)
        val before = title.substring(0, at).trim()
        val after = title.substring(at).trim()
        val newRow = ReviewRow(++nextKey, after)
        state.update {
            it.copy(
                rows = rows.toMutableList().apply {
                    set(i, rows[i].copy(title = before))
                    add(i + 1, newRow)
                },
                focusRowKey = newRow.key,
            )
        }
    }

    private fun save() {
        val titles = state.value.rows.map { it.title }.filter { it.isNotBlank() }
        if (titles.isEmpty() || saving) return
        saving = true
        viewModelScope.launch {
            val fromTask = key.fromTaskId?.let { tasks.getTask(TaskId(it)) }
            if (fromTask != null) {
                // AC-F3-11: the existing steps stay with the first task.
                val now = clock.nowMs()
                tasks.upsertTask(fromTask.copy(title = TaskRules.cleanTitle(titles.first())).touched(now))
                saveReviewedTasks(fromTask.brainDumpId, titles.drop(1), SplitMethod.RULES)
            } else {
                saveReviewedTasks(key.dumpId?.let(::BrainDumpId), titles, key.splitMethod ?: SplitMethod.RULES)
            }
            nav.send(NavAction.PopToHome)
        }
    }

    private inline fun updateRows(transform: (List<ReviewRow>) -> List<ReviewRow>) {
        state.update { it.copy(rows = transform(it.rows)) }
    }
}
