package app.hopcrumb.ai.provider.local

import app.hopcrumb.core.domain.model.DeviceState
import app.hopcrumb.core.domain.model.LocalModel
import app.hopcrumb.core.domain.model.LocalModelStatus
import app.hopcrumb.core.domain.model.ModelFailure
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import okio.fakefilesystem.FakeFileSystem
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ModelManagerTest {

    private class Env(
        scope: TestScope,
        val device: FakeDeviceInfo = FakeDeviceInfo(),
        initial: LocalModel? = null,
        localTierEnabled: Boolean = true,
    ) {
        val fs = FakeFileSystem()
        val delivery = FakeModelDelivery(fs, TestModels.DIR)
        val store = FakeDeviceStateRepository(DeviceState(localModel = initial ?: DeviceState.DEFAULT_LOCAL_MODEL))
        val probed = mutableListOf<String>()
        val manager = DefaultModelManager(
            manifest = TestModels.MANIFEST,
            delivery = delivery,
            fileSystem = fs,
            device = device,
            localTierEnabled = localTierEnabled,
            scope = scope.backgroundScope,
            io = StandardTestDispatcher(scope.testScheduler),
            clock = { 1_000L },
            store = store,
            speedProbe = ModelSpeedProbe { path -> probed += path; 9.5f },
        )
        val status get() = manager.state.value.status
    }

    private val P = TestModels.PRIMARY

    @Test
    fun downloadVerifyInstallHappyPath() = runTest {
        val env = Env(this)
        env.manager.startDownload(P.id, wifiOnly = true)
        assertEquals(LocalModelStatus.QUEUED, env.status)

        env.delivery.script.send(DeliveryEvent.Progress(5, P.sizeBytes))
        runCurrent()
        assertEquals(LocalModelStatus.DOWNLOADING, env.status)
        assertEquals(5, env.manager.state.value.downloadedBytes)

        env.delivery.script.send(env.delivery.deliver(P, TestModels.PRIMARY_CONTENT))
        runCurrent()
        val s = env.manager.state.value
        assertEquals(LocalModelStatus.INSTALLED, s.status)
        assertEquals(P.id, s.modelId)
        assertEquals(1_000L, s.installedAt)
        assertEquals(9.5f, s.measuredTokensPerSec) // speed probe ran once after install
        assertEquals(listOf(env.delivery.pathOf(P).toString()), env.probed)
        assertEquals(env.delivery.pathOf(P).toString(), env.manager.installedModelPath())
        assertEquals(P, env.manager.installedEntry())
        assertEquals(LocalModelStatus.INSTALLED, env.store.flow.value.localModel.status) // persisted
        assertEquals(0L, env.manager.verifiedBytes.value) // reset once the check is over
    }

    @Test
    fun checksumMismatchDeletesFileAndFailsThenRetryQueues() = runTest {
        val env = Env(this)
        env.manager.startDownload(P.id, wifiOnly = true)
        val bad = "X".repeat(TestModels.PRIMARY_CONTENT.length) // right size, wrong bytes
        env.delivery.script.send(env.delivery.deliver(P, bad))
        runCurrent()
        assertEquals(LocalModelStatus.FAILED, env.status)
        assertEquals(ModelFailure.CHECKSUM_MISMATCH, env.manager.state.value.failure)
        assertFalse(env.fs.exists(env.delivery.pathOf(P)))
        assertNull(env.manager.installedModelPath())

        env.manager.startDownload(P.id, wifiOnly = true) // FAILED ─Try again─► QUEUED
        assertEquals(LocalModelStatus.QUEUED, env.status)
        runCurrent()
        assertEquals(2, env.delivery.fetches)
    }

    @Test
    fun truncatedFileFailsVerification() = runTest {
        val env = Env(this)
        env.manager.startDownload(P.id, wifiOnly = false)
        env.delivery.script.send(env.delivery.deliver(P, "short"))
        runCurrent()
        assertEquals(ModelFailure.CHECKSUM_MISMATCH, env.manager.state.value.failure)
    }

    @Test
    fun noSpaceBeforeStartingNeverFetches() = runTest {
        val env = Env(this, device = FakeDeviceInfo(freeStorage = GIB)) // needs size + 1 GiB
        env.manager.startDownload(P.id, wifiOnly = true)
        runCurrent()
        assertEquals(LocalModelStatus.FAILED, env.status)
        assertEquals(ModelFailure.NO_SPACE, env.manager.state.value.failure)
        assertEquals(0, env.delivery.fetches)
    }

    @Test
    fun noSpaceDuringTransferFails() = runTest {
        val env = Env(this)
        env.manager.startDownload(P.id, wifiOnly = true)
        env.delivery.script.send(DeliveryEvent.Failed(ModelFailure.NO_SPACE))
        runCurrent()
        assertEquals(LocalModelStatus.FAILED, env.status)
        assertEquals(ModelFailure.NO_SPACE, env.manager.state.value.failure)
    }

    @Test
    fun pauseAndResume() = runTest {
        val env = Env(this)
        env.manager.startDownload(P.id, wifiOnly = true)
        env.delivery.script.send(DeliveryEvent.Progress(3, P.sizeBytes))
        runCurrent()
        env.manager.pause()
        assertEquals(LocalModelStatus.PAUSED, env.status)
        assertEquals(3, env.manager.state.value.downloadedBytes)
        assertEquals(1, env.delivery.pauses)

        env.manager.resume()
        assertEquals(LocalModelStatus.QUEUED, env.status)
        assertEquals(1, env.delivery.resumes)
        env.delivery.script.send(env.delivery.deliver(P, TestModels.PRIMARY_CONTENT))
        runCurrent()
        assertEquals(2, env.delivery.fetches)
        assertEquals(LocalModelStatus.INSTALLED, env.status)
    }

    @Test
    fun waitingForWifiStaysQueued() = runTest {
        val env = Env(this)
        env.manager.startDownload(P.id, wifiOnly = true)
        env.delivery.script.send(DeliveryEvent.WaitingForWifi)
        runCurrent()
        assertEquals(LocalModelStatus.QUEUED, env.status)
    }

    @Test
    fun cancelReturnsToNotInstalled() = runTest {
        val env = Env(this)
        env.manager.startDownload(P.id, wifiOnly = true)
        env.delivery.script.send(DeliveryEvent.Progress(3, P.sizeBytes))
        runCurrent()
        env.manager.cancel()
        assertEquals(LocalModelStatus.NOT_INSTALLED, env.status)
        assertEquals(1, env.delivery.cancels)
    }

    @Test
    fun deleteFreesTheFile() = runTest {
        val env = Env(this)
        env.manager.startDownload(P.id, wifiOnly = true)
        env.delivery.script.send(env.delivery.deliver(P, TestModels.PRIMARY_CONTENT))
        runCurrent()
        env.manager.delete()
        assertEquals(LocalModelStatus.NOT_INSTALLED, env.status)
        assertFalse(env.fs.exists(env.delivery.pathOf(P)))
        assertEquals(LocalModelStatus.NOT_INSTALLED, env.store.flow.value.localModel.status)
    }

    @Test
    fun installedPathRecheckedEveryTime() = runTest {
        val env = Env(this)
        env.manager.startDownload(P.id, wifiOnly = true)
        env.delivery.script.send(env.delivery.deliver(P, TestModels.PRIMARY_CONTENT))
        runCurrent()
        env.fs.write(env.delivery.pathOf(P)) { writeUtf8("trunc") } // truncated behind our back
        assertNull(env.manager.installedModelPath())
        assertEquals(LocalModelStatus.NOT_INSTALLED, env.status)
    }

    @Test
    fun reconcileRepairsPersistedState() = runTest {
        fun model(status: LocalModelStatus, version: String = P.version) =
            LocalModel(status, P.id, version, P.sizeBytes, 3, P.sha256, null, null, null)

        // INSTALLED but the file is gone → NOT_INSTALLED
        Env(this, initial = model(LocalModelStatus.INSTALLED)).let { env ->
            env.manager.reconcile()
            assertEquals(LocalModelStatus.NOT_INSTALLED, env.status)
        }
        // DOWNLOADING with no active transfer → PAUSED, and resume starts a fetch
        Env(this, initial = model(LocalModelStatus.DOWNLOADING)).let { env ->
            env.manager.reconcile()
            assertEquals(LocalModelStatus.PAUSED, env.status)
            env.manager.resume()
            runCurrent()
            assertEquals(1, env.delivery.fetches)
        }
        // INSTALLED, file present → stays INSTALLED
        Env(this, initial = model(LocalModelStatus.INSTALLED)).let { env ->
            env.delivery.deliver(P, TestModels.PRIMARY_CONTENT)
            env.manager.reconcile()
            assertEquals(LocalModelStatus.INSTALLED, env.status)
        }
        // INSTALLED from an older manifest version → NOT_INSTALLED (offer the new one)
        Env(this, initial = model(LocalModelStatus.INSTALLED, version = "0")).let { env ->
            env.delivery.deliver(P, TestModels.PRIMARY_CONTENT)
            env.manager.reconcile()
            assertEquals(LocalModelStatus.NOT_INSTALLED, env.status)
        }
        // Tier compiled out → NOT_ELIGIBLE
        Env(this, initial = model(LocalModelStatus.INSTALLED), localTierEnabled = false).let { env ->
            env.manager.reconcile()
            assertEquals(LocalModelStatus.NOT_ELIGIBLE, env.status)
        }
    }

    @Test
    fun storeManagedFileTheAppHasNotRecorded_isVerifiedAndAdoptedAtStart() = runTest {
        fun model(status: LocalModelStatus) = LocalModel(status, P.id, P.version, P.sizeBytes, 3, P.sha256, null, null, null)

        // Play finished the pack (or an update re-installed it) after the app had recorded "not installed".
        for (persisted in listOf(DeviceState.DEFAULT_LOCAL_MODEL, model(LocalModelStatus.NOT_INSTALLED))) {
            Env(this, initial = persisted).let { env ->
                env.delivery.storeManaged = true
                val delivered = env.delivery.deliver(P, TestModels.PRIMARY_CONTENT)
                env.manager.reconcile()
                assertEquals(LocalModelStatus.QUEUED, env.status)
                env.delivery.script.send(delivered) // Play's fetch reports the pack as already there
                runCurrent()
                assertEquals(1, env.delivery.fetches)
                assertEquals(LocalModelStatus.INSTALLED, env.status)
                assertEquals(P.id, env.manager.state.value.modelId)
            }
        }
        // Nothing in the store → stays NOT_INSTALLED, no fetch.
        Env(this).let { env ->
            env.delivery.storeManaged = true
            env.manager.reconcile()
            runCurrent()
            assertEquals(LocalModelStatus.NOT_INSTALLED, env.status)
            assertEquals(0, env.delivery.fetches)
        }
        // An app-owned file (HTTP, side-load) is not adopted: the persisted state is the authority there.
        Env(this).let { env ->
            env.delivery.deliver(P, TestModels.PRIMARY_CONTENT)
            env.manager.reconcile()
            runCurrent()
            assertEquals(LocalModelStatus.NOT_INSTALLED, env.status)
            assertEquals(0, env.delivery.fetches)
        }
    }

    @Test
    fun storeFileThatArrivesAfterStart_isAdoptedOnALaterLook_withoutARestart() = runTest {
        // An app update: the app starts before Play has finished installing the updated pack.
        Env(this).let { env ->
            env.delivery.storeManaged = true
            env.manager.reconcile()
            runCurrent()
            assertEquals(LocalModelStatus.NOT_INSTALLED, env.status)

            val delivered = env.delivery.deliver(P, TestModels.PRIMARY_CONTENT)
            env.manager.reconcile() // the next tier check (brain dump, Settings)
            assertEquals(LocalModelStatus.QUEUED, env.status)
            env.delivery.script.send(delivered)
            runCurrent()
            assertEquals(LocalModelStatus.INSTALLED, env.status)

            env.manager.reconcile() // installed: nothing more happens
            runCurrent()
            assertEquals(1, env.delivery.fetches)
        }
        // App-owned files are still never adopted, however often the app looks.
        Env(this).let { env ->
            env.manager.reconcile()
            env.delivery.deliver(P, TestModels.PRIMARY_CONTENT)
            env.manager.reconcile()
            runCurrent()
            assertEquals(LocalModelStatus.NOT_INSTALLED, env.status)
            assertEquals(0, env.delivery.fetches)
        }
    }

    @Test
    fun aTransferLostWithTheProcessRestartsAtStart_butAUserPauseStaysPaused() = runTest {
        fun model(status: LocalModelStatus) = LocalModel(status, P.id, P.version, P.sizeBytes, 3, P.sha256, null, null, null)

        // Killed / rebooted / force-stopped mid-transfer → restarts by itself.
        for (lost in listOf(LocalModelStatus.QUEUED, LocalModelStatus.DOWNLOADING, LocalModelStatus.VERIFYING)) {
            Env(this, initial = model(lost)).let { env ->
                assertTrue(env.manager.resumeInterrupted())
                runCurrent()
                assertEquals(LocalModelStatus.QUEUED, env.status)
                assertEquals(1, env.delivery.fetches)
                assertTrue(env.manager.resumeInterrupted()) // idempotent: reports, no second fetch
                runCurrent()
                assertEquals(1, env.delivery.fetches)
            }
        }
        // Paused by the user → stays paused.
        Env(this, initial = model(LocalModelStatus.PAUSED)).let { env ->
            assertFalse(env.manager.resumeInterrupted())
            assertEquals(LocalModelStatus.PAUSED, env.status)
            assertEquals(0, env.delivery.fetches)
        }
        // Lost mid-transfer, then cancelled before the restart ran → nothing restarts.
        Env(this, initial = model(LocalModelStatus.DOWNLOADING)).let { env ->
            env.manager.reconcile()
            env.manager.cancel()
            assertFalse(env.manager.resumeInterrupted())
            assertEquals(0, env.delivery.fetches)
        }
    }

    @Test
    fun progressPersistenceIsThrottled() = runTest {
        val big = P
        val env = Env(this)
        env.manager.startDownload(big.id, wifiOnly = true)
        val before = env.store.writes
        repeat(3) { env.delivery.script.send(DeliveryEvent.Progress(0, big.sizeBytes)) }
        runCurrent()
        assertEquals(before + 1, env.store.writes) // only the QUEUED → DOWNLOADING status change is written
    }

    @Test
    fun unknownOrIneligibleModelIsRejected() = runTest {
        val env = Env(this, device = FakeDeviceInfo(totalRamBytes = 4 * GIB))
        assertFailsWith<IllegalArgumentException> { env.manager.startDownload("nope", true) }
        assertFailsWith<IllegalStateException> { env.manager.startDownload(P.id, true) } // primary needs 5.2 GiB
        env.manager.startDownload(TestModels.SMALL.id, true)
        assertTrue(env.status == LocalModelStatus.QUEUED)
    }
}
