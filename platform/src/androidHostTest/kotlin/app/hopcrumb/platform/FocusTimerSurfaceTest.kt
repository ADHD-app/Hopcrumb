package app.hopcrumb.platform

import android.Manifest
import android.app.Application
import android.app.Notification
import androidx.core.app.NotificationCompat
import app.hopcrumb.core.domain.port.FocusSurfaceState
import app.hopcrumb.platform.notifications.AlarmMode
import app.hopcrumb.platform.notifications.AlarmScheduler
import app.hopcrumb.platform.notifications.AndroidFocusTimerSurface
import app.hopcrumb.platform.notifications.HopcrumbChannels
import app.hopcrumb.platform.notifications.NotificationIntents
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.GlobalContext
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowAlarmManager

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class FocusTimerSurfaceTest {
    @get:Rule val rule = PlatformTestRule()

    private val surface: AndroidFocusTimerSurface get() = GlobalContext.get().get()

    private fun state(endAt: Long? = rule.clock.now + 300_000, paused: Boolean = false, showStepText: Boolean = true) = FocusSurfaceState(
        taskId = "t1", taskTitle = "Clean my room", stepText = "Grab one trash bag", stepIndex = 1, stepCount = 4,
        endAtMs = if (paused) null else endAt, paused = paused, remainingSec = 300,
        stepId = "s2", stepsDone = 1, showStepText = showStepText, sessionId = "session-1",
    )

    private fun Notification.actionTitles() = actions.orEmpty().map { it.title.toString() }

    private fun Notification.texts(): List<String> = listOfNotNull(
        extras.getCharSequence(Notification.EXTRA_TITLE), extras.getCharSequence(Notification.EXTRA_TEXT),
    ).map { it.toString() }

    @Before
    fun allowNotifications() {
        shadowOf(rule.context as Application).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
    }

    private fun ongoing(): Notification? =
        rule.notifications.allNotifications.firstOrNull { it.channelId == HopcrumbChannels.FOCUS_TIMER }

    @Test
    fun runningTimerPostsCountdownAndExactEndAlarmWhenAllowed() {
        ShadowAlarmManager.setCanScheduleExactAlarms(true)
        val s = state()
        surface.show(s)

        val n = ongoing()!!
        assertTrue(n.flags and Notification.FLAG_ONGOING_EVENT != 0)
        assertEquals(s.endAtMs, n.`when`)
        assertTrue(n.extras.getBoolean(Notification.EXTRA_SHOW_CHRONOMETER))
        assertTrue(n.extras.getBoolean(Notification.EXTRA_CHRONOMETER_COUNT_DOWN))
        assertEquals("Grab one trash bag", n.extras.getCharSequence(Notification.EXTRA_TITLE).toString())
        assertEquals("Clean my room", n.extras.getCharSequence(Notification.EXTRA_TEXT).toString())
        assertEquals("Step 2 of 4", n.extras.getCharSequence(Notification.EXTRA_SUB_TEXT).toString())

        assertEquals(AlarmMode.EXACT, surface.lastAlarmMode)
        val alarm = rule.alarms.scheduledAlarms.single()
        assertEquals(s.endAtMs, alarm.triggerAtMs)
        assertTrue(alarm.isAllowWhileIdle)
        assertEquals(NotificationIntents.ACTION_TIMER_END, shadowOf(alarm.operation).savedIntent.action)
    }

    @Test
    fun withoutExactPermissionFallsBackToWindow() {
        ShadowAlarmManager.setCanScheduleExactAlarms(false)
        surface.show(state())
        assertEquals(AlarmMode.WINDOW, surface.lastAlarmMode)
        assertEquals(AlarmScheduler.WINDOW_MS, rule.alarms.scheduledAlarms.single().windowLengthMs)
    }

    @Test
    fun updateReplacesTheAlarmAndPauseCancelsIt() {
        ShadowAlarmManager.setCanScheduleExactAlarms(true)
        surface.show(state())
        surface.update(state(endAt = rule.clock.now + 420_000)) // +2
        assertEquals(listOf(rule.clock.now + 420_000), rule.alarms.scheduledAlarms.map { it.triggerAtMs })

        surface.update(state(paused = true))
        assertTrue(rule.alarms.scheduledAlarms.isEmpty())
        val n = ongoing()!!
        assertFalse(n.extras.getBoolean(Notification.EXTRA_SHOW_CHRONOMETER))
        assertEquals("Paused · Clean my room", n.extras.getCharSequence(Notification.EXTRA_TEXT).toString())
    }

    @Test
    fun clearRemovesNotificationAndAlarm() {
        surface.show(state())
        surface.clear()
        assertTrue(rule.alarms.scheduledAlarms.isEmpty())
        assertNull(ongoing())
        assertNull(surface.lastState)
    }

    @Test
    fun aFinishTime_joinsTheTaskLine_butNeverThePublicVersion() {
        val finish = rule.clock.now + 30 * 60_000L
        surface.show(state().copy(finishAtMs = finish))

        val n = ongoing()!!
        val time = android.text.format.DateFormat.getTimeFormat(rule.context).format(java.util.Date(finish))
        assertEquals("Clean my room · Done around $time", n.extras.getCharSequence(Notification.EXTRA_TEXT).toString())
        assertTrue(n.publicVersion.texts().none { "Done around" in it })
    }

    @Test
    fun overtimeCountsUp_withTheCalmLine_andDoneAndPlusFive() {
        surface.show(state(endAt = rule.clock.now - 1_000))
        val n = ongoing()!!
        assertFalse(n.extras.getBoolean(Notification.EXTRA_CHRONOMETER_COUNT_DOWN))
        assertTrue(n.extras.getBoolean(Notification.EXTRA_SHOW_CHRONOMETER))
        assertEquals("Time's up. No rush.", n.extras.getCharSequence(Notification.EXTRA_TEXT).toString())
        assertEquals(listOf("Done", "+5 min"), n.actionTitles())
    }

    @Test
    fun actionsPerState_carryTheStepTheyWereDrawnFor() {
        surface.show(state())
        val running = ongoing()!!
        assertEquals(listOf("Done", "+5 min", "Pause"), running.actionTitles())
        val done = shadowOf(running.actions[0].actionIntent).savedIntent
        assertEquals(NotificationIntents.ACTION_FOCUS_DONE, done.action)
        assertEquals("t1", done.getStringExtra(NotificationIntents.EXTRA_TASK_ID))
        assertEquals("s2", done.getStringExtra("app.hopcrumb.extra.STEP_ID"))

        surface.update(state(paused = true))
        assertEquals(listOf("Resume", "Done"), ongoing()!!.actionTitles())
    }

    @Test
    fun theLockScreenVersionNeverShowsStepOrTaskText() {
        surface.show(state())
        val full = ongoing()!!
        assertEquals(NotificationCompat.VISIBILITY_PRIVATE, full.visibility)
        val public = full.publicVersion!!
        assertEquals(listOf("Focus timer"), public.texts())
        assertTrue(public.actions.isNullOrEmpty())
        assertTrue(public.extras.getBoolean(Notification.EXTRA_SHOW_CHRONOMETER))
    }

    @Test
    fun settingOff_drawsOnlyTheTimer() {
        surface.show(state(showStepText = false))
        val n = ongoing()!!
        assertEquals(listOf("Focus timer"), n.texts())
        assertEquals(NotificationCompat.VISIBILITY_PUBLIC, n.visibility)
        surface.update(state(paused = true, showStepText = false))
        assertEquals(listOf("Focus timer", "Paused"), ongoing()!!.texts())
    }

    @Test
    fun stepTrack_showsDoneStepsOfAll() {
        surface.show(state())
        val n = ongoing()!!
        assertEquals(4, n.extras.getInt(Notification.EXTRA_PROGRESS_MAX))
        assertEquals(1, n.extras.getInt(Notification.EXTRA_PROGRESS))
        assertEquals("Step 2 of 4", n.extras.getCharSequence(Notification.EXTRA_SUB_TEXT).toString())
    }

    @Test
    fun aDismissedLiveUpdate_isNotPostedAgainForThatSession_butItsAlarmStays() {
        ShadowAlarmManager.setCanScheduleExactAlarms(true)
        surface.show(state())
        rule.context.getSystemService(android.app.NotificationManager::class.java).cancelAll()
        surface.onDismissed("session-1")

        surface.update(state(endAt = rule.clock.now + 600_000))
        assertNull(ongoing())
        assertEquals(1, rule.alarms.scheduledAlarms.size)

        surface.clear() // the session ended: the next one may show again
        surface.show(state().copy(sessionId = "session-2"))
        assertTrue(ongoing() != null)
    }
}
