package app.hopcrumb.ai.provider.local

import app.hopcrumb.core.domain.model.DeviceState
import app.hopcrumb.core.domain.model.LocalModel
import app.hopcrumb.core.domain.model.LocalModelStatus
import app.hopcrumb.core.domain.model.ModelFailure
import app.hopcrumb.core.domain.port.ModelDownloadNotice
import app.hopcrumb.core.domain.port.ModelDownloadNotice.Phase
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ModelDownloadObserverTest {
    private fun model(status: LocalModelStatus, downloaded: Long = 0L, failure: ModelFailure? = null): LocalModel =
        DeviceState.DEFAULT_LOCAL_MODEL.copy(status = status, modelId = "m", sizeBytes = 1_000L, downloadedBytes = downloaded, failure = failure)

    @Test
    fun playAiPack_storeShowsTheTransfer_appShowsOnlyCheckingReadyAndFailed() {
        for (status in listOf(LocalModelStatus.QUEUED, LocalModelStatus.DOWNLOADING, LocalModelStatus.PAUSED)) {
            assertEquals(ModelDownloadNotice.Hidden, downloadNotice(LocalModelStatus.QUEUED, model(status, 300L), storeShowsProgress = true))
        }
        assertEquals(
            Phase.VERIFYING,
            (downloadNotice(LocalModelStatus.DOWNLOADING, model(LocalModelStatus.VERIFYING, 1_000L), storeShowsProgress = true)
                as ModelDownloadNotice.Active).phase,
        )
        assertEquals(
            ModelDownloadNotice.Finished,
            downloadNotice(LocalModelStatus.VERIFYING, model(LocalModelStatus.INSTALLED, 1_000L), storeShowsProgress = true),
        )
        assertEquals(
            ModelDownloadNotice.Failed(ModelFailure.NO_SPACE),
            downloadNotice(LocalModelStatus.DOWNLOADING, model(LocalModelStatus.FAILED, failure = ModelFailure.NO_SPACE), storeShowsProgress = true),
        )
    }

    @Test
    fun runningDownloadShowsProgressPercent() {
        val notice = downloadNotice(LocalModelStatus.QUEUED, model(LocalModelStatus.DOWNLOADING, downloaded = 425L))
        assertEquals(ModelDownloadNotice.Active(Phase.DOWNLOADING, 425L, 1_000L), notice)
        assertEquals(42, (notice as ModelDownloadNotice.Active).percent)
    }

    @Test
    fun queuedAndVerifyingAreIndeterminate() {
        assertNull((downloadNotice(null, model(LocalModelStatus.QUEUED)) as ModelDownloadNotice.Active).percent)
        assertNull((downloadNotice(LocalModelStatus.DOWNLOADING, model(LocalModelStatus.VERIFYING, 1_000L)) as ModelDownloadNotice.Active).percent)
    }

    @Test
    fun verifyingCarriesBytesChecked() {
        val notice = downloadNotice(LocalModelStatus.DOWNLOADING, model(LocalModelStatus.VERIFYING, 1_000L), verifiedBytes = 400L)
        assertEquals(ModelDownloadNotice.Active(Phase.VERIFYING, 400L, 1_000L), notice)
    }

    @Test
    fun pausedShowsEvenRightAfterStart() {
        assertEquals(Phase.PAUSED, (downloadNotice(null, model(LocalModelStatus.PAUSED, 300L)) as ModelDownloadNotice.Active).phase)
    }

    @Test
    fun finishedOnlyAfterATransferSeenInThisProcess() {
        assertEquals(ModelDownloadNotice.Finished, downloadNotice(LocalModelStatus.VERIFYING, model(LocalModelStatus.INSTALLED, 1_000L)))
        assertEquals(ModelDownloadNotice.Hidden, downloadNotice(null, model(LocalModelStatus.INSTALLED, 1_000L)))
        assertEquals(ModelDownloadNotice.Hidden, downloadNotice(LocalModelStatus.NOT_INSTALLED, model(LocalModelStatus.INSTALLED, 1_000L)))
    }

    @Test
    fun failureOnlyAfterATransfer_andCancelHides() {
        assertEquals(
            ModelDownloadNotice.Failed(ModelFailure.NO_NETWORK),
            downloadNotice(LocalModelStatus.DOWNLOADING, model(LocalModelStatus.FAILED, failure = ModelFailure.NO_NETWORK)),
        )
        assertEquals(ModelDownloadNotice.Hidden, downloadNotice(null, model(LocalModelStatus.FAILED, failure = ModelFailure.UNKNOWN)))
        assertEquals(ModelDownloadNotice.Hidden, downloadNotice(LocalModelStatus.DOWNLOADING, DeviceState.DEFAULT_LOCAL_MODEL))
    }
}
