package app.hopcrumb.data

import app.hopcrumb.core.domain.model.FocusSession
import app.hopcrumb.core.domain.model.FocusSessionId
import app.hopcrumb.core.domain.model.FocusSessionState
import app.hopcrumb.core.domain.model.StepId
import app.hopcrumb.core.domain.model.StepOutcome
import app.hopcrumb.core.domain.model.StepRun
import app.hopcrumb.core.domain.model.StepSource
import app.hopcrumb.core.domain.model.StepStatus
import app.hopcrumb.core.domain.model.TaskId
import app.hopcrumb.core.domain.model.TimingSample
import app.hopcrumb.data.repository.RoomTimingRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals

/** The `step_run ⨝ step` sample query (docs/plans/TIME_BLINDNESS.md D1, §4.2) against real SQLite. */
class TimingQueryTest {
    private val t = TestDb()
    private val timing = RoomTimingRepository(t.db)

    @AfterTest
    fun tearDown() = t.close()

    private fun run(step: String, start: Long, active: Int, outcome: StepOutcome?) =
        StepRun(StepId(step), start, if (outcome == null) null else start + active * 1000L, 600, active, outcome)

    private suspend fun session(id: String, vararg runs: StepRun) = t.sessions.upsert(
        FocusSession(
            FocusSessionId(id), TaskId("t1"), FocusSessionState.ENDED, 0L, 99_000_000L, null, null, null, runs.toList(),
        ),
    )

    @Test
    fun oneSamplePerDoneStep_withRunsSummed_newestFirst() = runTest {
        t.tasks.upsertTask(task("t1"))
        listOf(
            step("a", "t1", 0, StepStatus.DONE, estimateMin = 10),
            step("b", "t1", 1, StepStatus.DONE, estimateMin = 5),
            step("c", "t1", 2, StepStatus.SKIPPED, estimateMin = 5), // skipped: not a sample
            step("d", "t1", 3, StepStatus.DONE, estimateMin = null), // no guess: not a sample
            step("e", "t1", 4, StepStatus.DONE, estimateMin = 5), // ticked on T1, its only run was LEFT
        ).forEach { t.tasks.upsertStep(it) }

        session("s1", run("a", 1_000, 300, StepOutcome.LEFT), run("e", 2_000, 100, StepOutcome.LEFT))
        session(
            "s2",
            run("a", 1_000_000, 420, StepOutcome.DONE), // a: 300 + 420 s over two sessions
            run("b", 2_000_000, 200, StepOutcome.DONE),
            run("c", 3_000_000, 50, StepOutcome.SKIPPED),
            run("d", 4_000_000, 90, StepOutcome.DONE),
        )

        assertEquals(
            listOf(
                TimingSample(StepSource.TEMPLATE, 5, 200, 2_200_000),
                TimingSample(StepSource.TEMPLATE, 10, 720, 1_420_000),
            ),
            timing.observeSamples(since = 0).first(),
        )
        assertEquals(1, timing.observeSamples(since = 1_500_000).first().size)
    }
}
