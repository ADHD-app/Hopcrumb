package app.hopcrumb.core.domain.port

import app.hopcrumb.core.domain.model.EpochMs
import app.hopcrumb.core.domain.usecase.ExportSnapshot

// Small service ports used by the use cases. The implementing module is in brackets.

/**
 * [:data RoomTransactionRunner] Runs [inTransaction]'s block in one database write transaction: every repository call
 * inside it joins the transaction (nested calls become savepoints) and commits or rolls back together. Use cases wrap
 * "row change + `StatsRepository.increment`" in it; repositories never count by themselves. Keep platform side
 * effects (notification scheduling, timer surfaces) and Flow collection outside the block.
 *
 * Not a `fun interface`: Kotlin does not allow a generic single abstract method.
 */
interface TransactionRunner {
    suspend fun <R> inTransaction(block: suspend () -> R): R
}

/**
 * [:data DataExporter] Writes the export files (plan §5.5, AC-F11-4) into the export cache directory and returns the
 * absolute file path, which the caller hands to the system file picker or share sheet. Same-day exports replace the
 * file.
 */
interface ExportWriter {
    /** "Export everything (JSON)". */
    suspend fun writeJson(snapshot: ExportSnapshot): String

    /** "Export as text (Markdown)". */
    suspend fun writeMarkdown(snapshot: ExportSnapshot): String
}

/**
 * [:data DataImporter] Reads a JSON export (plan §5.5) back in. Import only adds: a brain dump or task whose id is
 * already on this phone is skipped, and a user template is skipped when one with the same name exists, so importing
 * the same file twice changes nothing. Nothing on the phone is replaced or deleted. Every older `schemaVersion` is
 * accepted (plan §5.4); a newer one is refused. Focus history and reminders are not in the export, so they are not
 * restored.
 */
interface ImportReader {
    suspend fun import(json: String): ImportResult
}

sealed interface ImportResult {
    /** Counts of records added; all zero when everything in the file was already here. */
    data class Imported(val tasks: Int, val brainDumps: Int, val templates: Int) : ImportResult {
        val nothingNew: Boolean get() = tasks == 0 && brainDumps == 0 && templates == 0
    }

    /** Not JSON, or JSON that is not a Hopcrumb export. */
    data object NotAnExport : ImportResult

    /** Written by a newer version of the app (its `schemaVersion` is higher than this build knows). */
    data object NewerVersion : ImportResult
}

/** [:platform] New random ids (UUID strings) for every entity. */
fun interface IdGenerator {
    fun newId(): String
}

/**
 * [:ai:core SafetyChecker] The fixed self-harm phrase check of plan §6.5.7, run before any split, template match or
 * model call. The result is never stored, logged or exported (AC-F13-6).
 */
fun interface SafetyCheck {
    fun check(text: String): SafetyResult
}

/**
 * @property flagged true when at least one phrase matched; the UI shows the X1 support card once per dump.
 * @property safeText the text with every matched sentence removed (the input unchanged when not flagged). Only this
 * text is given to the splitter or the model. Blank when nothing is left ("Saved. Nothing to turn into tasks right now.").
 */
data class SafetyResult(val flagged: Boolean, val safeText: String) {
    companion object {
        fun clear(text: String): SafetyResult = SafetyResult(flagged = false, safeText = text)
    }
}

/**
 * [:ai:core RuleSplitter] The NONE-tier rule splitter of AC-F3-4: titles in dump order, trimmed, without empties or
 * exact duplicates, each at most 120 characters. Used for "Cancel" on the review loading state, as the fallback when
 * the AI split yields nothing, and for "Split into separate tasks" (AC-F3-11).
 */
fun interface DumpSplitter {
    fun split(text: String): List<String>
}

/**
 * [:platform, kotlinx-datetime] Local-time maths in the device's current time zone (plan §8.1). Kept out of the domain
 * so it stays free of kotlinx-datetime.
 */
interface LocalTimeCalculator {
    /** Minutes since local midnight of [at], 0..1439. */
    fun minuteOfDay(at: EpochMs): Int

    /**
     * The instant of local time [minuteOfDay] on the local date of [at] plus [dayOffset] days. On a DST gap the
     * implementation returns the first valid instant after the gap.
     */
    fun atMinuteOfDay(at: EpochMs, minuteOfDay: Int, dayOffset: Int = 0): EpochMs

    /** Local midnight of the date of [at]. */
    fun startOfDay(at: EpochMs): EpochMs = atMinuteOfDay(at, 0)

    /** The phone's clock setting, for "done around 16:35" vs "4:35 PM" (docs/plans/TIME_BLINDNESS.md D7). */
    fun is24HourClock(): Boolean = true

    /**
     * The local date of [at] as days since 1970-01-01 (docs/plans/ROUTINES.md R2). Derived from [minuteOfDay], so every
     * implementation agrees with it: the UTC offset is the difference between local and UTC minute of day, folded into
     * the real range of offsets (−12 h … +14 h).
     */
    fun epochDay(at: EpochMs): Long {
        val utcMinute = (at.mod(DAY_MS) / MINUTE_MS).toInt()
        var offset = minuteOfDay(at) - utcMinute
        if (offset > 14 * 60) offset -= 24 * 60
        if (offset < -12 * 60) offset += 24 * 60
        return (at + offset * MINUTE_MS).floorDiv(DAY_MS)
    }

    private companion object {
        const val MINUTE_MS = 60_000L
        const val DAY_MS = 86_400_000L
    }
}
