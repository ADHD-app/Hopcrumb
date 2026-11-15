package app.hopcrumb.platform

import android.app.job.JobScheduler
import android.content.Context
import app.hopcrumb.core.domain.port.ModelDownloadNotice
import app.hopcrumb.core.domain.port.ModelDownloadNotice.Phase
import app.hopcrumb.platform.notifications.AndroidModelDownloadSurface
import app.hopcrumb.platform.notifications.HopcrumbNotifier
import app.hopcrumb.platform.notifications.ModelDownloadKeepAlive
import android.app.job.JobInfo
import android.content.ComponentName
import android.os.PersistableBundle
import app.hopcrumb.core.testing.FakeLocalModelController
import app.hopcrumb.platform.notifications.ModelDownloadJobService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
class ModelDownloadKeepAliveTest {
    private val context: Context = RuntimeEnvironment.getApplication()
    private val notifier = HopcrumbNotifier(context)
    private val controller = FakeLocalModelController()
    private val keepAlive = ModelDownloadKeepAlive(context, notifier, { controller }, CoroutineScope(Dispatchers.Unconfined))
    private var now = 0L
    private val surface = AndroidModelDownloadSurface(notifier, keepAlive, minIntervalMs = 0L, elapsed = { now++ })
    private val jobs get() = context.getSystemService(JobScheduler::class.java).allPendingJobs

    private fun active(phase: Phase, bytes: Long = 100L) = ModelDownloadNotice.Active(phase, bytes, 1_000L)

    @Test
    @Config(sdk = [34])
    fun aRunningDownloadHoldsOneUserInitiatedJob_releasedOnPauseAndFinish() {
        surface.render(active(Phase.QUEUED, 0L))
        surface.render(active(Phase.DOWNLOADING, 200L))
        surface.render(active(Phase.DOWNLOADING, 400L))
        assertTrue(keepAlive.isHolding)
        val job = jobs.single()
        assertEquals(ModelDownloadKeepAlive.JOB_ID, job.id)
        assertTrue(job.isUserInitiated)
        assertTrue(job.isPersisted) // comes back after a reboot

        surface.render(active(Phase.PAUSED, 400L))
        assertFalse(keepAlive.isHolding)
        assertTrue(jobs.isEmpty())

        surface.render(active(Phase.DOWNLOADING, 500L)) // resumed
        assertTrue(keepAlive.isHolding)
        surface.render(active(Phase.VERIFYING, 1_000L))
        assertTrue(keepAlive.isHolding)
        surface.render(ModelDownloadNotice.Finished)
        assertFalse(keepAlive.isHolding)
        assertTrue(jobs.isEmpty())
    }

    @Test
    @Config(sdk = [34])
    fun failureAndCancelRelease() {
        surface.render(active(Phase.DOWNLOADING))
        surface.render(ModelDownloadNotice.Failed(null))
        assertFalse(keepAlive.isHolding)
        surface.render(active(Phase.DOWNLOADING))
        surface.render(ModelDownloadNotice.Hidden)
        assertFalse(keepAlive.isHolding)
        assertTrue(jobs.isEmpty())
    }

    @Test
    @Config(sdk = [34])
    fun aJobAlreadyScheduledIsAdopted_notReplaced() {
        // As after a reboot: JobScheduler reloaded the persisted job before the app's own state caught up.
        val scheduler = context.getSystemService(JobScheduler::class.java)
        val marker = PersistableBundle().apply { putString("from", "before-reboot") }
        scheduler.schedule(
            JobInfo.Builder(ModelDownloadKeepAlive.JOB_ID, ComponentName(context, ModelDownloadJobService::class.java))
                .setUserInitiated(true).setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).setExtras(marker).build(),
        )
        surface.render(active(Phase.DOWNLOADING))
        assertTrue(keepAlive.isHolding)
        assertEquals("before-reboot", jobs.single().extras.getString("from"))

        surface.render(active(Phase.PAUSED))
        assertTrue(jobs.isEmpty())
    }

    @Test
    @Config(sdk = [34])
    fun releaseAlsoCancelsALeftoverJobFromAnEarlierProcess() {
        val scheduler = context.getSystemService(JobScheduler::class.java)
        scheduler.schedule(
            JobInfo.Builder(ModelDownloadKeepAlive.JOB_ID, ComponentName(context, ModelDownloadJobService::class.java))
                .setUserInitiated(true).setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).build(),
        )
        surface.render(ModelDownloadNotice.Hidden) // e.g. the download was cancelled before the restart
        assertTrue(jobs.isEmpty())
    }

    @Test
    @Config(sdk = [33])
    fun belowAndroid14ItIsANoOp() {
        surface.render(active(Phase.DOWNLOADING))
        assertFalse(keepAlive.supported)
        assertFalse(keepAlive.isHolding)
        assertTrue(jobs.isEmpty())
    }
}
