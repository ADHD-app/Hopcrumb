package app.hopcrumb.feature.review

import androidx.compose.runtime.Immutable

/**
 * One proposed task title on D2. [key] is stable for the life of the screen (rows are not saved until
 * "Save n tasks"), so text fields keep their cursor across recompositions.
 */
@Immutable
data class ReviewRow(val key: Long, val title: String)

/** What the undo bar is for (5 s, AC-F3-5). */
enum class ReviewUndoKind { TASK_REMOVED }

@Immutable
data class ReviewUndo(val id: Long, val kind: ReviewUndoKind)

/** D2 Review tasks (F3). */
@Immutable
data class ReviewUiState(
    val rows: List<ReviewRow> = emptyList(),
    /** Titles are still arriving (prompt D streaming or the split running): skeleton rows + "Sorting your dump…" + Cancel. */
    val streaming: Boolean = false,
    /** Nothing detected: "I couldn't find separate tasks. Here's your text as one task." (the one row is in [rows]). */
    val nothingDetected: Boolean = false,
    /** Row whose field takes focus (after "Add a task" or a split). */
    val focusRowKey: Long? = null,
    val undo: ReviewUndo? = null,
) {
    /** Rows that will be saved (blank rows are ignored). */
    val saveCount: Int get() = rows.count { it.title.isNotBlank() }
}

sealed interface ReviewEvent {
    /** Inline edit of a row. */
    data class TitleChanged(val key: Long, val title: String) : ReviewEvent

    /** Split the row at [cursor] (index into the title): text after the cursor becomes a new row below. */
    data class Split(val key: Long, val cursor: Int) : ReviewEvent

    /** Merge the row with the row below. */
    data class MergeWithNext(val key: Long) : ReviewEvent

    /** Delete the row (Undo 5 s). */
    data class Delete(val key: Long) : ReviewEvent

    /** "Add a task": a new empty row at the end. */
    data object AddTask : ReviewEvent

    /** Undo bar action. */
    data class Undo(val undoId: Long) : ReviewEvent

    /** Undo bar timed out or was dismissed. */
    data class UndoDismissed(val undoId: Long) : ReviewEvent

    /** Cancel while streaming: keep the rows so far / show the rule-splitter result. */
    data object CancelStreaming : ReviewEvent

    /** [Save n tasks]. */
    data object Save : ReviewEvent

    /** Back → D1 with the text kept. */
    data object Back : ReviewEvent
}
