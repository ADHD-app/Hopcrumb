package app.hopcrumb.feature.common

import app.hopcrumb.core.domain.port.ModelDownloadSurface
import app.hopcrumb.core.domain.port.NotificationPermission
import app.hopcrumb.core.testing.FakeNotificationScheduler
import app.hopcrumb.core.testing.InMemoryDeviceStateRepository
import app.hopcrumb.feature.testing.RecordingCapabilities
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DownloadNotificationPromptTest {
    private val caps = RecordingCapabilities()
    private val deviceState = InMemoryDeviceStateRepository()

    private fun prompt(surface: ModelDownloadSurface?) =
        DownloadNotificationPrompt(FakeNotificationScheduler(NotificationPermission.NOT_ASKED), deviceState, caps, surface)

    @Test
    fun notificationSurfaceAsksOnce() = runTest {
        val p = prompt(ModelDownloadSurface { })
        p.askOnce()
        p.askOnce()
        assertEquals(listOf("permission:notifications"), caps.calls)
        assertTrue(deviceState.state.first().notificationsAsked)
    }

    @Test
    fun surfaceWithoutNotificationNeverAsks() = runTest {
        val banner = object : ModelDownloadSurface {
            override fun render(notice: app.hopcrumb.core.domain.port.ModelDownloadNotice) = Unit
            override val needsNotificationPermission: Boolean get() = false
        }
        prompt(banner).askOnce()
        assertTrue(caps.calls.isEmpty())
        assertFalse(deviceState.state.first().notificationsAsked) // still free to ask later, e.g. for reminders
    }
}
