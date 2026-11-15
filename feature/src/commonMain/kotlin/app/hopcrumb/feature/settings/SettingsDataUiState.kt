package app.hopcrumb.feature.settings

import androidx.compose.runtime.Immutable

/** S5 Your data (AC-F11-4..6). */
@Immutable
data class SettingsDataUiState(
    val exportJson: ExportStatus = ExportStatus.IDLE,
    val exportMarkdown: ExportStatus = ExportStatus.IDLE,
    val import: ImportStatus = ImportStatus.Idle,
    /** Bytes used by tasks (the database); null while measuring. */
    val tasksStorageBytes: Long? = null,
    /** Bytes used by the downloaded helper; null when not on this phone. */
    val modelStorageBytes: Long? = null,
    /** "Your numbers" (LocalStats); null while loading. */
    val numbers: YourNumbers? = null,
    /** Shows "Copied." after [SettingsDataEvent.CopySummary]. */
    val summaryCopied: Boolean = false,
    val deleteStep: DeleteAllStep = DeleteAllStep.NONE,
    val deleting: Boolean = false,
)

enum class ExportStatus { IDLE, EXPORTING, DONE, PROBLEM }

/** "Import from a file" (restores a JSON export; adds only). */
@Immutable
sealed interface ImportStatus {
    data object Idle : ImportStatus
    data object Importing : ImportStatus
    data class Done(val tasks: Int, val brainDumps: Int, val templates: Int) : ImportStatus
    data object NothingNew : ImportStatus
    data object NotAnExport : ImportStatus
    data object NewerVersion : ImportStatus
    data object TooLarge : ImportStatus
    data object Problem : ImportStatus
}

/** "Delete all my data" needs two confirmations (AC-F11-5; the only confirmation dialog in the app). */
enum class DeleteAllStep { NONE, CONFIRM_FIRST, CONFIRM_SECOND }

/** On-device counters from `LocalStats`, shown to the user; never sent. */
@Immutable
data class YourNumbers(
    val tasksCreated: Int,
    val tasksCompleted: Int,
    val stepsCompleted: Int,
    val focusSessions: Int,
    val fallbacksToTemplate: Int,
    val makeSmallerUses: Int,
    val stuckUses: Int,
)

sealed interface SettingsDataEvent {
    data object Back : SettingsDataEvent

    /** Opens the system file picker (no storage permission). */
    data object ExportJson : SettingsDataEvent
    data object ExportMarkdown : SettingsDataEvent

    /** Opens the system file picker to read a JSON export back in (no storage permission). */
    data object Import : SettingsDataEvent

    /** The ViewModel builds the plain-text summary and puts it on the clipboard only. */
    data object CopySummary : SettingsDataEvent
    data object DeleteAll : SettingsDataEvent
    data object ConfirmDeleteFirst : SettingsDataEvent

    /** Second confirmation: wipe and return to O1. */
    data object ConfirmDeleteSecond : SettingsDataEvent
    data object CancelDelete : SettingsDataEvent
}
