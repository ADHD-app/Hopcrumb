package app.hopcrumb.core.domain.usecase

import app.hopcrumb.core.domain.ai.AiEvent
import app.hopcrumb.core.domain.ai.AiRequest
import app.hopcrumb.core.domain.logic.DumpRules
import app.hopcrumb.core.domain.logic.TaskRules
import app.hopcrumb.core.domain.model.AiAction
import app.hopcrumb.core.domain.model.AiTier
import app.hopcrumb.core.domain.model.BrainDump
import app.hopcrumb.core.domain.model.BrainDumpId
import app.hopcrumb.core.domain.model.BrainDumpStatus
import app.hopcrumb.core.domain.model.InputMethod
import app.hopcrumb.core.domain.model.SplitMethod
import app.hopcrumb.core.domain.model.Task
import app.hopcrumb.core.domain.model.TaskId
import app.hopcrumb.core.domain.model.TaskStatus
import app.hopcrumb.core.domain.port.BrainDumpRepository
import app.hopcrumb.core.domain.port.Clock
import app.hopcrumb.core.domain.port.DumpSplitter
import app.hopcrumb.core.domain.port.IdGenerator
import app.hopcrumb.core.domain.port.SafetyCheck
import app.hopcrumb.core.domain.port.SettingsRepository
import app.hopcrumb.core.domain.port.StatCounter
import app.hopcrumb.core.domain.port.StatsRepository
import app.hopcrumb.core.domain.port.StepWriter
import app.hopcrumb.core.domain.port.TaskRepository
import app.hopcrumb.core.domain.port.TransactionRunner
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.FlowCollector
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow

/** What "Sort it out" / "Save as one task" produced, in order. */
sealed interface DumpProgress {
    /** The safety check matched (plan §6.5.7): show X1 first. Emitted at most once per dump, before anything else. */
    data object SafetyFlagged : DumpProgress

    /** Fast path (AC-F3-1) or "Save as one task": the task exists; open T1 (with breakdown starting when [startBreakdown]). */
    data class SingleTaskCreated(val dumpId: BrainDumpId, val taskId: TaskId, val startBreakdown: Boolean) : DumpProgress

    /** A proposed title arrived (AC-F3-3, one by one). */
    data class TitleProposed(val title: String) : DumpProgress

    /** A failed AI attempt's titles must be removed from the screen. */
    data object Restarted : DumpProgress

    /**
     * Final proposal for D2 (Review). The dump stays DRAFT until [SaveReviewedTasks]. [nothingDetected] = "I couldn't
     * find separate tasks. Here's your text as one task."
     */
    data class Proposed(
        val dumpId: BrainDumpId,
        val titles: List<String>,
        val splitMethod: SplitMethod,
        val nothingDetected: Boolean,
    ) : DumpProgress

    /** Everything was removed by the safety check: "Saved. Nothing to turn into tasks right now." */
    data class NothingToSort(val dumpId: BrainDumpId) : DumpProgress
}

/**
 * "Sort it out" (F3) and "Save as one task" (AC-F2-4): safety check → fast path or split.
 *
 * 1. The dump is saved as typed (the raw text is never rewritten).
 * 2. [SafetyCheck] runs before anything else; only its `safeText` reaches the splitter or the model.
 * 3. Fast path (≤ 120 chars, one line, no markers, no ";", < 2 commas) or "Save as one task" → one INBOX task, dump
 *    PROCESSED with [SplitMethod.SINGLE].
 * 4. Otherwise the dump is split through [StepWriter] (`SPLIT_DUMP`; the tiered writer falls back to the rule splitter
 *    itself). If the writer fails or yields nothing, [DumpSplitter] is used.
 */
class ProcessDump(
    private val dumps: BrainDumpRepository,
    private val tasks: TaskRepository,
    private val settings: SettingsRepository,
    private val stats: StatsRepository,
    private val safety: SafetyCheck,
    private val splitter: DumpSplitter,
    private val stepWriter: StepWriter,
    private val tx: TransactionRunner,
    private val clock: Clock,
    private val ids: IdGenerator,
) {
    operator fun invoke(
        rawText: String,
        inputMethod: InputMethod = InputMethod.TYPED,
        asOneTask: Boolean = false,
    ): Flow<DumpProgress> = flow {
        val text = rawText.take(DumpRules.MAX_DUMP_CHARS)
        require(text.isNotBlank()) { "A dump needs text" }
        val dump = dumps.saveDraft(text, inputMethod, clock.nowMs())

        val safetyResult = safety.check(text)
        if (safetyResult.flagged) emit(DumpProgress.SafetyFlagged)
        val safeText = safetyResult.safeText.trim()

        if (safeText.isEmpty()) {
            markProcessed(dump, null)
            emit(DumpProgress.NothingToSort(dump.id))
            return@flow
        }

        if (asOneTask || DumpRules.isFastPath(safeText)) {
            val taskId = createSingleTask(dump, safeText)
            emit(DumpProgress.SingleTaskCreated(dump.id, taskId, startBreakdown = !asOneTask))
            return@flow
        }

        split(dump, safeText)
    }

    /**
     * Rule-splitter result for the same text after the safety check: "Cancel" on the review loading state and
     * "Split into separate tasks" (AC-F3-11).
     */
    fun ruleSplit(text: String): List<String> {
        val safeText = safety.check(text).safeText
        if (safeText.isBlank()) return emptyList()
        return cleanTitles(splitter.split(safeText))
    }

    private suspend fun FlowCollector<DumpProgress>.split(dump: BrainDump, safeText: String) {
        val titles = mutableListOf<String>()
        var method = SplitMethod.RULES
        var aiFinished = false
        val request = AiRequest(
            action = AiAction.SPLIT_DUMP, taskTitle = null, taskNotes = null, detail = null,
            stepText = null, prevStepText = null, nextStepText = null, dumpText = safeText,
        )
        stepWriter.run(request).collect { event ->
            when (event) {
                is AiEvent.TaskTitleReady -> {
                    val title = TaskRules.cleanTitle(event.title)
                    if (title.isNotEmpty() && title !in titles) {
                        titles += title
                        emit(DumpProgress.TitleProposed(title))
                    }
                }
                is AiEvent.Restarted -> {
                    titles.clear()
                    emit(DumpProgress.Restarted)
                }
                is AiEvent.Completed -> {
                    aiFinished = true
                    method = when {
                        event.fellBack -> SplitMethod.RULES
                        event.tier == AiTier.PLATFORM -> SplitMethod.AI_PLATFORM
                        event.tier == AiTier.LOCAL -> SplitMethod.AI_LOCAL
                        else -> SplitMethod.RULES
                    }
                }
                is AiEvent.Failed -> aiFinished = false
                else -> Unit
            }
        }
        if (!aiFinished || titles.isEmpty()) {
            if (titles.isNotEmpty()) emit(DumpProgress.Restarted)
            titles.clear()
            titles += cleanTitles(splitter.split(safeText))
            method = SplitMethod.RULES
        }
        val nothingDetected = titles.size <= 1
        if (titles.isEmpty()) titles += TaskRules.cleanTitle(safeText)
        emit(DumpProgress.Proposed(dump.id, titles.toList(), method, nothingDetected))
    }

    private suspend fun createSingleTask(dump: BrainDump, safeText: String): TaskId {
        val now = clock.nowMs()
        val detail = settings.settings.first().defaultDetail
        val task = Task(
            id = TaskId(ids.newId()), title = TaskRules.cleanTitle(safeText), notes = null, status = TaskStatus.INBOX,
            brainDumpId = dump.id, detailLevel = detail, templateId = null, createdAt = now, updatedAt = now,
            lastTouchedAt = now, completedAt = null, archivedAt = null,
        )
        tx.inTransaction {
            tasks.insertTasks(listOf(task))
            stats.increment(StatCounter.TASKS_CREATED)
            markProcessed(dump, SplitMethod.SINGLE)
        }
        return task.id
    }

    private suspend fun markProcessed(dump: BrainDump, method: SplitMethod?) {
        dumps.upsert(dump.copy(status = BrainDumpStatus.PROCESSED, splitMethod = method, processedAt = clock.nowMs()))
    }

    private fun cleanTitles(raw: List<String>): List<String> =
        raw.map(TaskRules::cleanTitle).filter { it.isNotEmpty() }.distinct()
}
