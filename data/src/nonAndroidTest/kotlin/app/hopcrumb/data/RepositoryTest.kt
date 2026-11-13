package app.hopcrumb.data

import app.hopcrumb.core.domain.model.AiTier
import app.hopcrumb.core.domain.model.BrainDumpId
import app.hopcrumb.core.domain.model.BrainDumpStatus
import app.hopcrumb.core.domain.model.FocusEndReason
import app.hopcrumb.core.domain.model.FocusSession
import app.hopcrumb.core.domain.model.FocusSessionId
import app.hopcrumb.core.domain.model.FocusSessionState
import app.hopcrumb.core.domain.model.InputMethod
import app.hopcrumb.core.domain.model.Reminder
import app.hopcrumb.core.domain.model.ReminderId
import app.hopcrumb.core.domain.model.ReminderKind
import app.hopcrumb.core.domain.model.ReminderStatus
import app.hopcrumb.core.domain.model.StepId
import app.hopcrumb.core.domain.model.StepOutcome
import app.hopcrumb.core.domain.model.StepRun
import app.hopcrumb.core.domain.model.StepStatus
import app.hopcrumb.core.domain.model.TaskId
import app.hopcrumb.core.domain.model.TaskStatus
import app.hopcrumb.core.domain.model.TimerState
import app.hopcrumb.core.domain.port.StatCounter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RepositoryTest {
    private val t = TestDb()

    @AfterTest
    fun close() = t.close()

    // ── tasks ──

    @Test
    fun observeTasks_filtersByStatusAndOrdersByLastTouched() = runTest {
        t.tasks.upsertTask(task("a", TaskStatus.INBOX, touched = 1))
        t.tasks.upsertTask(task("b", TaskStatus.READY, touched = 2))
        t.tasks.upsertTask(task("c", TaskStatus.DONE, touched = 3))

        val open = t.tasks.observeTasks(setOf(TaskStatus.INBOX, TaskStatus.READY)).first()
        assertEquals(listOf("b", "a"), open.map { it.id.value })
        assertEquals(task("a", TaskStatus.INBOX, touched = 1), t.tasks.getTask(TaskId("a")))
        assertEquals(3, t.tasks.observeTasks().first().size)
    }

    @Test
    fun archiveThenBringBack_restoresPreviousStatus() = runTest {
        t.tasks.upsertTask(task("a", TaskStatus.IN_PROGRESS, touched = 1))
        t.tasks.archiveTask(TaskId("a"), at = 5)
        val archived = t.tasks.getTask(TaskId("a"))!!
        assertEquals(TaskStatus.ARCHIVED, archived.status)
        assertEquals(5, archived.archivedAt)

        // A plain upsert while archived keeps the remembered status.
        t.tasks.upsertTask(archived.copy(title = "Renamed"))
        t.tasks.bringBackTask(TaskId("a"), at = 6)
        val back = t.tasks.getTask(TaskId("a"))!!
        assertEquals(TaskStatus.IN_PROGRESS, back.status)
        assertNull(back.archivedAt)
        assertEquals(6, back.lastTouchedAt)
    }

    @Test
    fun deleteTask_cascadesToStepsSessionsRunsAndReminders() = runTest {
        t.tasks.upsertTask(task("a"))
        t.tasks.upsertTask(task("b"))
        t.tasks.replaceSteps(TaskId("a"), listOf(step("s1", "a", 0), step("s2", "a", 1)))
        t.tasks.replaceSteps(TaskId("b"), listOf(step("s3", "b", 0)))
        t.sessions.upsert(session("f1", "a", runs = listOf(run("s1"))))
        t.reminders.upsert(reminder("r1", "a"))
        t.reminders.upsert(reminder("r2", "b"))

        t.tasks.deleteTask(TaskId("a"))

        assertNull(t.tasks.getTask(TaskId("a")))
        assertTrue(t.tasks.getSteps(TaskId("a")).isEmpty())
        assertNull(t.sessions.get(FocusSessionId("f1")))
        assertEquals(0, t.db.focusSessionDao().get("f1")?.runs?.size ?: 0)
        assertNull(t.reminders.get(ReminderId("r1")))
        // The other task is untouched.
        assertEquals(1, t.tasks.getSteps(TaskId("b")).size)
        assertNotNull(t.reminders.get(ReminderId("r2")))
    }

    @Test
    fun replaceSteps_rewritesPositionsDenselyAndDropsMissingSteps() = runTest {
        t.tasks.upsertTask(task("a"))
        t.tasks.replaceSteps(TaskId("a"), listOf(step("s1", "a", 0), step("s2", "a", 1), step("s3", "a", 2), step("s4", "a", 3)))

        // Reorder: move s4 to the front with stale positions, drop s2.
        val current = t.tasks.getSteps(TaskId("a")).associateBy { it.id.value }
        t.tasks.replaceSteps(TaskId("a"), listOf(current.getValue("s4"), current.getValue("s1"), current.getValue("s3")))

        val after = t.tasks.getSteps(TaskId("a"))
        assertEquals(listOf("s4", "s1", "s3"), after.map { it.id.value })
        assertEquals(listOf(0, 1, 2), after.map { it.position })
        assertEquals(after, t.tasks.observeSteps(TaskId("a")).first())

        t.tasks.replaceSteps(TaskId("a"), emptyList())
        assertTrue(t.tasks.getSteps(TaskId("a")).isEmpty())
    }

    @Test
    fun deleteStep_keepsPositionsDense() = runTest {
        t.tasks.upsertTask(task("a"))
        t.tasks.replaceSteps(TaskId("a"), (0 until 5).map { step("s$it", "a", it) })

        t.tasks.deleteStep(StepId("s1"))
        t.tasks.deleteStep(StepId("s3"))

        val after = t.tasks.getSteps(TaskId("a"))
        assertEquals(listOf("s0", "s2", "s4"), after.map { it.id.value })
        assertEquals(listOf(0, 1, 2), after.map { it.position })
    }

    @Test
    fun stepRoundTrip_keepsEveryField() = runTest {
        t.tasks.upsertTask(task("a"))
        val s = step("s1", "a", 0).copy(
            estimateMin = null, editedByUser = true, parentStepId = StepId("old"), completedAt = 9, status = StepStatus.SKIPPED,
        )
        t.tasks.upsertStep(s)
        assertEquals(listOf(s), t.tasks.getSteps(TaskId("a")))
    }

    // ── counters ──

    @Test
    fun counters_incrementAndRecordBreakdowns() = runTest {
        t.stats.increment(StatCounter.TASKS_CREATED, by = 2)
        t.stats.increment(StatCounter.TASKS_COMPLETED)
        t.stats.increment(StatCounter.STEPS_COMPLETED, by = 3)
        t.stats.increment(StatCounter.FOCUS_SESSIONS)
        t.stats.increment(StatCounter.MAKE_SMALLER_USES)
        t.stats.increment(StatCounter.STUCK_USES, by = 2)
        t.stats.increment(StatCounter.STUCK_USES, by = 0)
        t.stats.recordBreakdown(AiTier.NONE, fellBackToTemplate = true)
        t.stats.recordBreakdown(AiTier.PLATFORM, fellBackToTemplate = false)
        t.clock.now = 9_999 // firstUseAt is fixed by the first write

        val s = t.stats.observe().first()
        assertEquals(2, s.tasksCreated)
        assertEquals(1, s.tasksCompleted)
        assertEquals(3, s.stepsCompleted)
        assertEquals(1, s.focusSessions)
        assertEquals(1, s.makeSmallerUses)
        assertEquals(2, s.stuckUses)
        assertEquals(mapOf(AiTier.PLATFORM to 1, AiTier.LOCAL to 0, AiTier.NONE to 1), s.breakdownsByTier)
        assertEquals(1, s.fallbacksToTemplate)
        assertEquals(1_000L, s.firstUseAt)
        assertEquals(s, t.stats.get())
    }

    @Test
    fun counters_inTransaction_rollBackAndCommitWithTheChangeTheyCount() = runTest {
        assertFailsWith<IllegalStateException> {
            t.tx.inTransaction {
                t.tasks.insertTasks(listOf(task("a"), task("b")))
                t.stats.increment(StatCounter.TASKS_CREATED, by = 2)
                error("boom")
            }
        }
        assertNull(t.tasks.getTask(TaskId("a")))
        assertEquals(0, t.stats.observe().first().tasksCreated)
        assertNull(t.db.localStatsDao().get())

        t.tx.inTransaction {
            t.tasks.upsertTask(task("c"))
            t.tasks.upsertStep(step("s1", "c", 0, StepStatus.DONE))
            t.stats.increment(StatCounter.TASKS_CREATED)
            t.stats.increment(StatCounter.STEPS_COMPLETED)
        }
        assertNotNull(t.tasks.getTask(TaskId("c")))
        assertEquals(1, t.stats.observe().first().tasksCreated)
        assertEquals(1, t.stats.observe().first().stepsCompleted)
    }

    @Test
    fun stats_beforeFirstWrite_areZeroWithFirstUseNow() = runTest {
        val s = t.stats.observe().first()
        assertEquals(0, s.tasksCreated)
        assertEquals(1_000L, s.firstUseAt)
    }

    // ── brain dumps ──

    @Test
    fun saveDraft_keepsASingleDraftRow() = runTest {
        val first = t.dumps.saveDraft("buy milk", InputMethod.TYPED, at = 10)
        val second = t.dumps.saveDraft("buy milk and eggs", InputMethod.VOICE, at = 20)

        assertEquals(first.id, second.id)
        assertEquals(10, second.createdAt)
        assertEquals(InputMethod.MIXED, second.inputMethod)
        assertEquals("buy milk and eggs", t.dumps.getDraft()?.rawText)
        assertEquals(1, t.dumps.observeAll().first().size)

        // A different DRAFT row written via upsert replaces the old draft.
        t.dumps.upsert(dump("other", BrainDumpStatus.DRAFT, at = 30))
        val all = t.dumps.observeAll().first()
        assertEquals(listOf("other"), all.map { it.id.value })
        assertEquals("other", t.dumps.observeDraft().first()?.id?.value)

        // Processing the draft leaves no draft.
        t.dumps.upsert(all.single().copy(status = BrainDumpStatus.PROCESSED))
        assertNull(t.dumps.getDraft())
        assertNotNull(t.dumps.saveDraft("new", InputMethod.TYPED, at = 40))
        assertEquals(2, t.dumps.observeAll().first().size)
    }

    @Test
    fun deleteDump_keepsItsTasksWithNullDumpId() = runTest {
        t.dumps.upsert(dump("d1"))
        t.tasks.insertTasks(listOf(task("a", dumpId = "d1"), task("b", dumpId = "d1")))

        t.dumps.delete(BrainDumpId("d1"))

        assertNull(t.dumps.get(BrainDumpId("d1")))
        val tasks = t.tasks.observeTasks().first()
        assertEquals(setOf("a", "b"), tasks.map { it.id.value }.toSet())
        assertTrue(tasks.all { it.brainDumpId == null })
    }

    // ── focus sessions ──

    @Test
    fun focusSession_roundTripsTimerAndStepRuns() = runTest {
        t.tasks.upsertTask(task("a"))
        val s = session(
            "f1", "a",
            timer = TimerState(plannedSec = 300, running = true, lastStartedAt = 50, accumulatedSec = 12),
            runs = listOf(run("s1", outcome = StepOutcome.DONE), run("s2")),
        )
        t.sessions.upsert(s)
        assertEquals(s, t.sessions.get(FocusSessionId("f1")))
        assertEquals(s, t.sessions.getActive(TaskId("a")))
        assertEquals(s, t.sessions.observeActive().first())
        assertEquals(s, t.sessions.observeActive(TaskId("a")).first())

        val ended = s.copy(
            state = FocusSessionState.ENDED, endedAt = 99, endReason = FocusEndReason.USER_ENDED, timer = null,
            stepRuns = s.stepRuns.take(1),
        )
        t.sessions.upsert(ended)
        assertEquals(ended, t.sessions.get(FocusSessionId("f1")))
        assertNull(t.sessions.getActive(TaskId("a")))
        assertNull(t.sessions.observeActive().first())
    }

    // ── reminders ──

    @Test
    fun reminders_activeNudgeScheduledListAndCancel() = runTest {
        t.tasks.upsertTask(task("a"))
        t.reminders.upsert(reminder("r1", "a", fireAt = 200))
        t.reminders.upsert(reminder("check", null, fireAt = 100, kind = ReminderKind.DAILY_CHECK_IN))

        assertEquals(listOf("check", "r1"), t.reminders.observeScheduled().first().map { it.id.value })
        assertEquals("r1", t.reminders.observeForTask(TaskId("a")).first()?.id?.value)

        t.reminders.updateStatus(ReminderId("r1"), ReminderStatus.FIRED)
        assertEquals(ReminderStatus.FIRED, t.reminders.observeForTask(TaskId("a")).first()?.status)
        assertEquals(listOf("check"), t.reminders.observeScheduled().first().map { it.id.value })

        t.reminders.cancelForTask(TaskId("a"))
        assertEquals(ReminderStatus.CANCELLED, t.reminders.get(ReminderId("r1"))?.status)
        assertNull(t.reminders.observeForTask(TaskId("a")).first())
        assertEquals(ReminderStatus.SCHEDULED, t.reminders.get(ReminderId("check"))?.status)

        t.reminders.delete(ReminderId("check"))
        assertNull(t.reminders.get(ReminderId("check")))
    }

    // ── helpers ──

    private fun session(
        id: String,
        taskId: String,
        timer: TimerState? = null,
        runs: List<StepRun> = emptyList(),
    ) = FocusSession(
        id = FocusSessionId(id), taskId = TaskId(taskId), state = FocusSessionState.RUNNING, startedAt = 10,
        endedAt = null, endReason = null, currentStepId = runs.lastOrNull()?.stepId, timer = timer, stepRuns = runs,
    )

    private fun run(stepId: String, outcome: StepOutcome? = null) = StepRun(
        stepId = StepId(stepId), startedAt = 10, endedAt = outcome?.let { 20 }, plannedSec = 120, activeSec = 30, outcome = outcome,
    )

    private fun reminder(id: String, taskId: String?, fireAt: Long = 100, kind: ReminderKind = ReminderKind.TASK_NUDGE) = Reminder(
        id = ReminderId(id), kind = kind, taskId = taskId?.let(::TaskId), fireAt = fireAt,
        status = ReminderStatus.SCHEDULED, snoozeCount = 0, createdAt = 1,
    )
}
