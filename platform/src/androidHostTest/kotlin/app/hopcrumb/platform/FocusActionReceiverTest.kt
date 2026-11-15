package app.hopcrumb.platform

import android.content.Intent
import app.hopcrumb.core.domain.model.StepId
import app.hopcrumb.core.domain.model.StepStatus
import app.hopcrumb.core.domain.model.TaskId
import app.hopcrumb.core.domain.port.SettingsRepository
import app.hopcrumb.core.domain.usecase.FocusRemoteControl
import app.hopcrumb.core.testing.FakeDomain
import app.hopcrumb.core.testing.Fixtures
import app.hopcrumb.platform.notifications.AndroidFocusTimerSurface
import app.hopcrumb.platform.notifications.FocusActionReceiver
import app.hopcrumb.platform.notifications.NotificationIntents
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.GlobalContext
import org.koin.core.context.loadKoinModules
import org.koin.dsl.module
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The lock-screen buttons reach [FocusRemoteControl] with the right task, step and action. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class FocusActionReceiverTest {
    @get:Rule val rule = PlatformTestRule()

    private val d = FakeDomain()
    private val haptics = CountingHaptics()
    private val t = TaskId("t1")

    @Before
    fun wire() = runTest {
        loadKoinModules(
            module {
                single { d.focusRemoteControl }
                single<SettingsRepository> { d.settings }
                single<Haptics> { haptics }
            },
        )
        d.db.seed(Fixtures.task(), Fixtures.steps("t1", StepStatus.TODO, StepStatus.TODO))
        d.startOrResumeFocus(t)
    }

    private fun intent(action: String, stepId: String? = "t1-s0", taskId: String? = "t1") = Intent(action)
        .putExtra(NotificationIntents.EXTRA_TASK_ID, taskId)
        .putExtra("app.hopcrumb.extra.STEP_ID", stepId)
        .putExtra("app.hopcrumb.extra.SESSION_ID", "session-1")

    @Test
    fun done_completesTheStep_withOneHaptic() = runTest {
        FocusActionReceiver().handle(intent(NotificationIntents.ACTION_FOCUS_DONE))
        assertEquals(StepStatus.DONE, d.tasks.getSteps(t).first().status)
        assertEquals(StepId("t1-s1"), d.sessions.getActive(t)!!.currentStepId)
        assertEquals(1, haptics.stepDone)
    }

    @Test
    fun aStaleDone_isIgnored_withoutAHaptic() = runTest {
        FocusActionReceiver().handle(intent(NotificationIntents.ACTION_FOCUS_DONE))
        FocusActionReceiver().handle(intent(NotificationIntents.ACTION_FOCUS_DONE)) // same step id again
        assertEquals(1, d.tasks.getSteps(t).count { it.status == StepStatus.DONE })
        assertEquals(1, haptics.stepDone)
    }

    @Test
    fun plusFive_pause_andResume_reachTheTimer() = runTest {
        val planned = d.sessions.getActive(t)!!.timer!!.plannedSec
        FocusActionReceiver().handle(intent(NotificationIntents.ACTION_FOCUS_PLUS_FIVE))
        assertEquals(planned + 300, d.sessions.getActive(t)!!.timer!!.plannedSec)
        FocusActionReceiver().handle(intent(NotificationIntents.ACTION_FOCUS_PAUSE))
        assertFalse(d.sessions.getActive(t)!!.timer!!.running)
        FocusActionReceiver().handle(intent(NotificationIntents.ACTION_FOCUS_RESUME))
        assertTrue(d.sessions.getActive(t)!!.timer!!.running)
    }

    @Test
    fun missingTaskId_isANoOp() = runTest {
        FocusActionReceiver().handle(intent(NotificationIntents.ACTION_FOCUS_DONE, taskId = null))
        assertTrue(d.tasks.getSteps(t).none { it.status == StepStatus.DONE })
    }

    @Test
    fun dismissal_isRememberedForTheSession() = runTest {
        FocusActionReceiver().handle(intent(NotificationIntents.ACTION_FOCUS_DISMISSED))
        assertEquals("session-1", GlobalContext.get().get<AndroidFocusTimerSurface>().dismissedSessionId)
    }

    private class CountingHaptics : Haptics {
        var stepDone = 0
        override fun stepDone() { stepDone++ }
        override fun taskDone() = Unit
        override fun tick() = Unit
    }
}
