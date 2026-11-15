package app.hopcrumb.feature

import kotlin.test.assertIs
import app.hopcrumb.core.domain.model.StepId
import app.hopcrumb.core.domain.usecase.FocusRemoteAction
import app.hopcrumb.core.testing.FakeFocusTimerSurface
import app.hopcrumb.core.domain.model.StepSource
import app.hopcrumb.core.domain.model.StepStatus
import app.hopcrumb.core.domain.model.TaskId
import app.hopcrumb.core.domain.model.TaskStatus
import app.hopcrumb.core.testing.Fixtures
import app.hopcrumb.feature.braindump.BrainDumpEvent
import app.hopcrumb.feature.done.DoneMomentEvent
import app.hopcrumb.feature.focus.FocusEvent
import app.hopcrumb.feature.home.HomeEvent
import app.hopcrumb.feature.home.HomeSnackbar
import app.hopcrumb.feature.navigation.BrainDump
import app.hopcrumb.feature.navigation.DoneMoment
import app.hopcrumb.feature.navigation.Focus
import app.hopcrumb.feature.navigation.Home
import app.hopcrumb.feature.navigation.NavAction
import app.hopcrumb.feature.navigation.ReviewTasks
import app.hopcrumb.feature.navigation.TaskDetail
import app.hopcrumb.feature.navigation.Welcome
import app.hopcrumb.feature.onboarding.WelcomeEvent
import app.hopcrumb.feature.review.ReviewEvent
import app.hopcrumb.feature.settings.ImportStatus
import app.hopcrumb.feature.settings.SettingsDataEvent
import app.hopcrumb.platform.ImportPick
import app.hopcrumb.core.domain.port.ImportResult
import app.hopcrumb.feature.task.TaskDetailEvent
import app.hopcrumb.feature.task.TaskDetailMode
import app.hopcrumb.feature.testing.ViewModelHarness
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The NONE-tier core loop through the ViewModels, over the in-memory fakes of `:core:testing`. */
@OptIn(ExperimentalCoroutinesApi::class)
class CoreLoopViewModelTest {
    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    private fun loopTest(block: suspend TestScope.(ViewModelHarness) -> Unit) = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        // Recorders and the app scope resume immediately (background tasks never block advanceUntilIdle).
        block(ViewModelHarness(CoroutineScope(backgroundScope.coroutineContext + UnconfinedTestDispatcher(testScheduler))))
    }

    @Test
    fun dumpThenReviewThenSaveLandsOnHomeWithTheNewTasks() = loopTest { h ->
        val dump = h.brainDump()
        advanceUntilIdle()
        dump.onEvent(BrainDumpEvent.TextChanged("Call mom\nDo laundry\nPay rent"))
        dump.onEvent(BrainDumpEvent.SortItOut)
        advanceUntilIdle()

        val review = h.navigation.last() as NavAction.Push
        val key = review.key as ReviewTasks
        assertNotNull(key.dumpId)

        val vm = h.review(key)
        advanceUntilIdle()
        assertEquals(listOf("Call mom", "Do laundry", "Pay rent"), vm.uiState.value.rows.map { it.title })

        vm.onEvent(ReviewEvent.Delete(vm.uiState.value.rows[1].key))
        vm.onEvent(ReviewEvent.Undo(vm.uiState.value.undo!!.id))
        vm.onEvent(ReviewEvent.Save)
        advanceUntilIdle()

        assertEquals(NavAction.PopToHome, h.navigation.last())
        val saved = h.domain.tasks.observeTasks().first()
        assertEquals(setOf("Call mom", "Do laundry", "Pay rent"), saved.map { it.title }.toSet())
        assertTrue(saved.all { it.status == TaskStatus.INBOX && it.brainDumpId?.value == key.dumpId })

        val home = h.home()
        advanceUntilIdle()
        assertEquals(listOf("Call mom", "Do laundry", "Pay rent"), home.uiState.value.toBreakDown.map { it.title })
        assertTrue(!home.uiState.value.hasUnfinishedDump, "the processed dump is no longer a draft")
    }

    @Test
    fun oneLineDumpTakesTheFastPathToTaskDetailWithBreakdownStarting() = loopTest { h ->
        val dump = h.brainDump()
        dump.onEvent(BrainDumpEvent.TextChanged("Clean my room"))
        dump.onEvent(BrainDumpEvent.SortItOut)
        advanceUntilIdle()

        val action = h.navigation.single() as NavAction.ReplaceTop
        val key = action.key as TaskDetail
        assertTrue(key.autoBreakdown)
        assertEquals("Clean my room", h.domain.tasks.getTask(TaskId(key.taskId))?.title)
        // Flushing after submit must not resurrect the processed text as a new draft.
        dump.flush()
        advanceUntilIdle()
        assertNull(h.domain.dumps.getDraft())
    }

    @Test
    fun safetyMatchOpensTheSupportCardFirstAndStillSortsTheRest() = loopTest { h ->
        val dump = h.brainDump()
        dump.onEvent(BrainDumpEvent.TextChanged("I want to die.\nWash the dishes"))
        dump.onEvent(BrainDumpEvent.SortItOut)
        advanceUntilIdle()
        assertNotNull(h.support.request.value)
        assertTrue(h.navigation.isNotEmpty())
    }

    @Test
    fun draftIsSavedAfterTheDebounceAndRestoredInANewScreen() = loopTest { h ->
        val first = h.brainDump()
        advanceUntilIdle()
        first.onEvent(BrainDumpEvent.TextChanged("buy milk, call the bank"))
        advanceTimeBy(100)
        runCurrent()
        assertNull(h.domain.dumps.getDraft(), "not saved before 300 ms")
        advanceTimeBy(250)
        runCurrent()
        assertEquals("buy milk, call the bank", h.domain.dumps.getDraft()?.rawText)

        first.onEvent(BrainDumpEvent.TextChanged("buy milk, call the bank, renew passport"))
        first.flush() // the screen stopped before the debounce fired
        advanceUntilIdle()
        assertEquals("buy milk, call the bank, renew passport", h.domain.dumps.getDraft()?.rawText)

        val restored = h.brainDump()
        advanceUntilIdle()
        assertEquals("buy milk, call the bank, renew passport", restored.uiState.value.text)
        assertTrue(!restored.uiState.value.showTryExample)

        val home = h.home()
        advanceUntilIdle()
        assertTrue(home.uiState.value.hasUnfinishedDump)
    }

    @Test
    fun taskThenTemplateThenFocusThroughEveryStepEndsOnTheDoneMoment() = loopTest { h ->
        h.domain.db.seed(Fixtures.task(id = "t1", title = "Clean my room", status = TaskStatus.INBOX))
        val task = h.taskDetail(TaskDetail("t1"))
        advanceUntilIdle()
        assertEquals(TaskDetailMode.NO_STEPS, task.uiState.value.mode)
        assertEquals("Tidy a room", task.uiState.value.templateSuggestion?.name)

        task.onEvent(TaskDetailEvent.UseSuggestedTemplate)
        advanceUntilIdle()
        val withSteps = task.uiState.value
        assertEquals(TaskDetailMode.HAS_STEPS, withSteps.mode)
        assertEquals(2, withSteps.steps.size)
        assertEquals(StepSource.TEMPLATE, withSteps.source)
        assertEquals("Tidy a room", withSteps.templateName)

        task.onEvent(TaskDetailEvent.Start)
        assertEquals(NavAction.Push(Focus("t1")), h.navigation.last())

        val focus = h.focus(Focus("t1"))
        advanceUntilIdle()
        assertEquals(1, focus.uiState.value.stepNumber)
        assertEquals("Grab one trash bag", focus.uiState.value.stepText)
        assertEquals(2 * 60, focus.uiState.value.totalSeconds, "1 minute estimate clamps to 2")
        assertTrue(focus.uiState.value.running)

        focus.onEvent(FocusEvent.Done)
        advanceUntilIdle()
        assertTrue(focus.uiState.value.acknowledging)
        focus.onEvent(FocusEvent.DoneAcknowledged)
        advanceUntilIdle()
        assertEquals(2, focus.uiState.value.stepNumber)
        assertEquals(5 * 60, focus.uiState.value.totalSeconds)

        focus.onEvent(FocusEvent.Done)
        focus.onEvent(FocusEvent.DoneAcknowledged)
        advanceUntilIdle()
        assertEquals(NavAction.ResetTo(listOf(Home, DoneMoment("t1"))), h.navigation.last())
        assertEquals(TaskStatus.DONE, h.domain.tasks.getTask(TaskId("t1"))?.status)
        assertTrue("haptic:stepDone" in h.caps.calls)

        val done = h.doneMoment(DoneMoment("t1"))
        advanceUntilIdle()
        assertEquals("Clean my room", done.uiState.value.taskTitle)
        assertEquals(2, done.uiState.value.stepsDone)
        done.onEvent(DoneMomentEvent.BackToList)
        assertEquals(NavAction.PopToHome, h.navigation.last())

        val home = h.home()
        advanceUntilIdle()
        assertEquals(1, home.uiState.value.doneTodayCount)
    }

    @Test
    fun focusReopensOnTheSameStepWithTheRightTimeAfterProcessDeath() = loopTest { h ->
        h.domain.db.seed(
            Fixtures.task(id = "t1", title = "Write essay", status = TaskStatus.READY),
            listOf(Fixtures.step(id = "s1", taskId = "t1", position = 0, text = "Open the doc", estimateMin = 10)),
        )
        h.focus(Focus("t1"))
        advanceUntilIdle()
        h.domain.clock.advanceSeconds(90)

        val reopened = h.focus(Focus("t1"))
        advanceUntilIdle()
        assertEquals("Open the doc", reopened.uiState.value.stepText)
        assertEquals(10 * 60 - 90, reopened.uiState.value.remainingSeconds)
    }

    @Test
    fun focusFeedsTheLockScreenSurface_startInFront_showInBackground_hideOnReturn() = loopTest { h ->
        h.domain.db.seed(
            Fixtures.task(id = "t1", title = "Laundry", status = TaskStatus.READY),
            listOf(Fixtures.step(id = "s1", taskId = "t1", position = 0, text = "Carry the hamper")),
        )
        val surface = h.domain.timerSurface
        h.focus(Focus("t1"))
        advanceUntilIdle()
        val start = surface.events.filterIsInstance<FakeFocusTimerSurface.Event.Start>().last().state
        assertEquals("Carry the hamper", start.stepText)
        assertEquals("s1", start.stepId)

        h.domain.foreground.set(false)
        advanceUntilIdle()
        assertIs<FakeFocusTimerSurface.Event.Show>(surface.events.last())

        h.domain.foreground.set(true)
        advanceUntilIdle()
        assertEquals(FakeFocusTimerSurface.Event.Hide, surface.events.last())
    }

    @Test
    fun aTaskFinishedFromTheLockScreen_showsTheDoneMomentOnReturn() = loopTest { h ->
        h.domain.db.seed(
            Fixtures.task(id = "t1", title = "Laundry", status = TaskStatus.READY),
            listOf(Fixtures.step(id = "s1", taskId = "t1", position = 0, text = "Carry the hamper")),
        )
        h.focus(Focus("t1"))
        advanceUntilIdle()
        h.domain.foreground.set(false)
        advanceUntilIdle()

        h.domain.focusRemoteControl(TaskId("t1"), StepId("s1"), FocusRemoteAction.DONE)
        h.domain.foreground.set(true)
        advanceUntilIdle()

        assertEquals(NavAction.ResetTo(listOf(Home, DoneMoment("t1"))), h.navigation.last())
    }

    @Test
    fun endForNowPausesTheSessionAndTellsTaskDetailHowManyStepsAreDone() = loopTest { h ->
        h.domain.db.seed(
            Fixtures.task(id = "t1", title = "Laundry", status = TaskStatus.READY),
            listOf(
                Fixtures.step(id = "s1", taskId = "t1", position = 0, text = "Carry the hamper"),
                Fixtures.step(id = "s2", taskId = "t1", position = 1, text = "Load the washer"),
            ),
        )
        val task = h.taskDetail(TaskDetail("t1"))
        val focus = h.focus(Focus("t1"))
        advanceUntilIdle()
        focus.onEvent(FocusEvent.Done)
        focus.onEvent(FocusEvent.DoneAcknowledged)
        focus.onEvent(FocusEvent.EndForNow)
        advanceUntilIdle()
        assertEquals(NavAction.Back, h.navigation.last())
        assertEquals(1, task.uiState.value.snackbar?.count)
        assertTrue(task.uiState.value.hasProgress)
        assertEquals(StepStatus.DONE, h.domain.db.stepsOf(TaskId("t1")).first().status)
    }

    @Test
    fun markDoneFromHomeShowsTheSnackbarAndUndoReopens() = loopTest { h ->
        h.domain.db.seed(
            Fixtures.task(id = "t1", title = "Pay rent", status = TaskStatus.READY),
            listOf(Fixtures.step(id = "s1", taskId = "t1", position = 0, text = "Log in")),
        )
        val home = h.home()
        advanceUntilIdle()
        home.onEvent(HomeEvent.MarkDone(TaskId("t1")))
        advanceUntilIdle()
        val snackbar = home.uiState.value.snackbar as HomeSnackbar.TaskDone
        assertEquals("Pay rent", snackbar.taskTitle)
        home.onEvent(HomeEvent.SnackbarUndo(snackbar.id))
        advanceUntilIdle()
        assertTrue(h.domain.tasks.getTask(TaskId("t1"))?.status != TaskStatus.DONE)
    }

    @Test
    fun deleteAllDataNeedsTwoConfirmationsAndReturnsToWelcome() = loopTest { h ->
        h.domain.settings.update { it.copy(onboardingCompleted = true) }
        h.domain.db.seed(Fixtures.task(id = "t1", title = "Something"))
        val data = h.settingsData()
        data.onEvent(SettingsDataEvent.DeleteAll)
        data.onEvent(SettingsDataEvent.ConfirmDeleteFirst)
        advanceUntilIdle()
        assertTrue(h.domain.tasks.observeTasks().first().isNotEmpty(), "nothing is deleted before the second confirmation")
        data.onEvent(SettingsDataEvent.ConfirmDeleteSecond)
        advanceUntilIdle()

        assertEquals(NavAction.ResetTo(listOf(Welcome)), h.navigation.last())
        assertTrue(h.domain.tasks.observeTasks().first().isEmpty())
        val app = h.app()
        advanceUntilIdle()
        assertEquals(Welcome, app.startKey.value, "onboarding gate starts at O1 again")
    }

    @Test
    fun importReadsThePickedFileAndReportsTheOutcome() = loopTest { h ->
        val data = h.settingsData()
        h.caps.nextPick = ImportPick.Picked("{\"schemaVersion\": 1}")
        h.domain.importReader.result = ImportResult.Imported(tasks = 2, brainDumps = 1, templates = 0)
        data.onEvent(SettingsDataEvent.Import)
        advanceUntilIdle()
        assertEquals(ImportStatus.Done(2, 1, 0), data.uiState.value.import)
        assertEquals(listOf("{\"schemaVersion\": 1}"), h.domain.importReader.imported)

        h.domain.importReader.result = ImportResult.Imported(0, 0, 0)
        data.onEvent(SettingsDataEvent.Import)
        advanceUntilIdle()
        assertEquals(ImportStatus.NothingNew, data.uiState.value.import)

        h.domain.importReader.result = ImportResult.NewerVersion
        data.onEvent(SettingsDataEvent.Import)
        advanceUntilIdle()
        assertEquals(ImportStatus.NewerVersion, data.uiState.value.import)

        h.caps.nextPick = ImportPick.TooLarge
        data.onEvent(SettingsDataEvent.Import)
        advanceUntilIdle()
        assertEquals(ImportStatus.TooLarge, data.uiState.value.import)

        h.caps.nextPick = ImportPick.Cancelled
        data.onEvent(SettingsDataEvent.Import)
        advanceUntilIdle()
        assertEquals(ImportStatus.Idle, data.uiState.value.import)
        assertEquals(3, h.domain.importReader.imported.size, "nothing is imported when no file was read")
    }

    @Test
    fun onboardingGateStartsAtWelcomeAndSkipEndsOnBrainDumpAboveHome() = loopTest { h ->
        val app = h.app()
        advanceUntilIdle()
        assertEquals(Welcome, app.startKey.value)

        val welcome = h.welcome()
        advanceUntilIdle()
        welcome.onEvent(WelcomeEvent.Skip)
        advanceUntilIdle()
        assertEquals(NavAction.ResetTo(listOf(Home, BrainDump)), h.navigation.last())
        assertTrue(h.domain.settings.settings.first().onboardingCompleted)
        assertEquals(Home, h.app().also { advanceUntilIdle() }.startKey.value)
    }
}
