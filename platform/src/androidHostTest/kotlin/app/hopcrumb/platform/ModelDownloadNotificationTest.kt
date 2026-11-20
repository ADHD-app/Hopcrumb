package app.hopcrumb.platform

import android.Manifest
import android.app.Application
import android.app.Notification
import android.content.Context
import android.content.Intent
import app.hopcrumb.core.domain.model.DeviceState
import app.hopcrumb.core.domain.model.LocalModelStatus
import app.hopcrumb.core.domain.port.LocalModelController
import app.hopcrumb.core.domain.port.ModelDownloadNotice
import app.hopcrumb.core.domain.port.ModelDownloadNotice.Phase
import app.hopcrumb.core.testing.FakeLocalModelController
import app.hopcrumb.platform.notifications.AndroidModelDownloadSurface
import app.hopcrumb.platform.notifications.HopcrumbChannels
import app.hopcrumb.platform.notifications.HopcrumbNotifier
import app.hopcrumb.platform.notifications.ModelDownloadActionReceiver
import app.hopcrumb.platform.notifications.NotificationIntents
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.loadKoinModules
import org.koin.dsl.module
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.junit.Rule

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ModelDownloadNotificationTest {
    @get:Rule val rule = PlatformTestRule()

    private val context: Context = RuntimeEnvironment.getApplication()
    private val notifier = HopcrumbNotifier(context)
    private var now = 0L
    private val surface = AndroidModelDownloadSurface(notifier, minIntervalMs = 700L, elapsed = { now })

    @Before
    fun allowNotifications() {
        shadowOf(context as Application).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
    }

    private fun posted(): Notification? =
        rule.notifications.allNotifications.firstOrNull { it.channelId == HopcrumbChannels.DOWNLOADS }

    private fun downloading(bytes: Long) = ModelDownloadNotice.Active(Phase.DOWNLOADING, bytes, 740_000_000L)

    @Test
    fun runningDownloadIsAnOngoingSilentProgressNotificationOnTheDownloadsChannel() {
        surface.render(downloading(312_000_000L))
        val n = posted()!!
        assertEquals(HopcrumbChannels.DOWNLOADS, n.channelId)
        assertEquals(Notification.CATEGORY_PROGRESS, n.category)
        assertTrue(n.flags and Notification.FLAG_ONGOING_EVENT != 0)
        assertTrue(n.flags and Notification.FLAG_ONLY_ALERT_ONCE != 0)
        assertEquals("Downloading the helper", n.extras.getCharSequence(Notification.EXTRA_TITLE).toString())
        assertEquals("312 of 740 MB", n.extras.getCharSequence(Notification.EXTRA_TEXT).toString())
        assertEquals(42, n.extras.getInt(Notification.EXTRA_PROGRESS))
        assertEquals(100, n.extras.getInt(Notification.EXTRA_PROGRESS_MAX))
        assertEquals(listOf("Pause", "Cancel"), n.actions.map { it.title.toString() })
    }

    @Test
    fun progressTicksAreThrottled_butPhaseChangesPostAtOnce() {
        surface.render(downloading(100_000_000L)) // 13 %
        now += 100
        surface.render(downloading(200_000_000L)) // 27 %, too soon: dropped
        assertEquals(13, posted()!!.extras.getInt(Notification.EXTRA_PROGRESS))
        now += 700
        surface.render(downloading(200_000_000L))
        assertEquals(27, posted()!!.extras.getInt(Notification.EXTRA_PROGRESS))
        now += 10
        surface.render(ModelDownloadNotice.Active(Phase.PAUSED, 200_000_000L, 740_000_000L))
        val paused = posted()!!
        assertEquals("Helper download paused", paused.extras.getCharSequence(Notification.EXTRA_TITLE).toString())
        assertFalse(paused.flags and Notification.FLAG_ONGOING_EVENT != 0) // can be swiped away while paused
        assertEquals(listOf("Resume", "Cancel"), paused.actions.map { it.title.toString() })
    }

    /**
     * Cancel from Settings, Home, onboarding or the notification: the active download becomes Hidden. The notification is
     * first turned into a button-less "cancelled" line that times out (Android ignores cancel() while the keep-alive job
     * owns it), then cancelled now and again after the job has ended.
     */
    @Test
    fun cancellingAnActiveDownload_leavesNoNotificationWithButtons() {
        val delays = mutableListOf<Pair<Long, () -> Unit>>()
        val s = AndroidModelDownloadSurface(notifier, minIntervalMs = 0L, elapsed = { now++ }, later = { d, b -> delays += d to b })
        s.render(downloading(300_000_000L))
        assertEquals(2, posted()!!.actions.size) // Pause, Cancel

        s.render(ModelDownloadNotice.Hidden)
        assertNull(posted())
        assertEquals(listOf(800L, 3_000L), delays.map { it.first })

        // Even if the system had kept a detached copy, the later passes cancel it again.
        notifier.postModelDownload(notifier.buildModelDownloadCancelled())
        delays.forEach { it.second() }
        assertNull(posted())

        val cancelled = notifier.buildModelDownloadCancelled()
        assertEquals("Helper download cancelled", cancelled.extras.getCharSequence(Notification.EXTRA_TITLE).toString())
        assertTrue(cancelled.actions.isNullOrEmpty())
        assertTrue(cancelled.flags and Notification.FLAG_ONGOING_EVENT == 0)
        assertEquals(4_000L, cancelled.timeoutAfter)
    }

    @Test
    fun finishedReplacesProgressWithATapToDismissLine_andHiddenCancels() {
        surface.render(downloading(700_000_000L))
        surface.render(ModelDownloadNotice.Finished)
        val done = posted()!!
        assertEquals("The helper is ready.", done.extras.getCharSequence(Notification.EXTRA_TITLE).toString())
        assertTrue(done.flags and Notification.FLAG_AUTO_CANCEL != 0)
        assertEquals(1, rule.notifications.allNotifications.count { it.channelId == HopcrumbChannels.DOWNLOADS })

        surface.render(ModelDownloadNotice.Hidden)
        assertNull(posted())
    }

    @Test
    fun indeterminateWhileVerifying_withNoActions() {
        surface.render(ModelDownloadNotice.Active(Phase.VERIFYING, 740_000_000L, 740_000_000L))
        val n = posted()!!
        assertTrue(n.extras.getBoolean(Notification.EXTRA_PROGRESS_INDETERMINATE))
        assertTrue(n.actions.isNullOrEmpty())
    }

    @Test
    fun receiverActionsDriveTheController() = runBlocking {
        val controller = FakeLocalModelController().apply { holdDownload = true }
        loadKoinModules(module { single<LocalModelController> { controller } })
        controller.download("test-model", wifiOnly = true)
        val receiver = ModelDownloadActionReceiver()

        receiver.handle(Intent(NotificationIntents.ACTION_DOWNLOAD_PAUSE))
        assertEquals(LocalModelStatus.PAUSED, controller.state.value.status)
        receiver.handle(Intent(NotificationIntents.ACTION_DOWNLOAD_RESUME))
        assertEquals(LocalModelStatus.DOWNLOADING, controller.state.value.status)
        receiver.handle(Intent(NotificationIntents.ACTION_DOWNLOAD_CANCEL))
        assertEquals(DeviceState.DEFAULT_LOCAL_MODEL, controller.state.value)
    }
}
