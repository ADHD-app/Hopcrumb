package app.hopcrumb.core.domain.port

import app.hopcrumb.core.domain.ai.AiEvent
import app.hopcrumb.core.domain.ai.AiRequest
import app.hopcrumb.core.domain.model.AiTier
import app.hopcrumb.core.domain.model.EpochMs
import app.hopcrumb.core.domain.model.Entitlement
import app.hopcrumb.core.domain.model.LocalModel
import app.hopcrumb.core.domain.model.ModelFailure
import app.hopcrumb.core.domain.model.ModelState
import app.hopcrumb.core.domain.model.Reminder
import app.hopcrumb.core.domain.model.ReminderId
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

// Ports defined in :core:domain (interfaces only). The module that implements each one is in brackets.

/** [:platform] */
fun interface Clock {
    fun nowMs(): EpochMs
}

/** [:ai:core TieredStepWriter] */
fun interface StepWriter {
    fun run(request: AiRequest): Flow<AiEvent>
}

/** [:ai:core] */
interface AiStatusRepository {
    val modelState: StateFlow<ModelState>
    val activeTier: StateFlow<AiTier>

    /** App start, on resume, before every request. */
    suspend fun refresh()

    /** Percent; "Set it up". */
    fun setUpPlatformModel(): Flow<Int>
}

/** [:ai:provider-local] */
interface LocalModelController {
    /** Live model state: every status change and every progress tick of a running download. */
    val state: StateFlow<LocalModel>

    fun offer(): LocalModelOffer
    suspend fun download(modelId: String, wifiOnly: Boolean)
    suspend fun pause()
    suspend fun resume()

    /** Stops a queued, running or paused download and forgets it (an older installed model stays). */
    suspend fun cancel()

    /**
     * Restarts a download the app lost mid-transfer (process killed, phone restarted, app force-stopped); a download the
     * user paused stays paused. Safe to call any number of times. True when a download is under way afterwards.
     */
    suspend fun resumeInterrupted(): Boolean
    suspend fun delete()

    /** AC-F10-8. */
    suspend fun tryIt(): TryItResult
}

sealed interface LocalModelOffer {
    data class NotEligible(val reason: NotEligibleReason) : LocalModelOffer
    data class Offer(
        val modelId: String,
        val name: String,
        val sizeBytes: Long,
        val freeBytesNeeded: Long,
        val licenceName: String,
        val licenceUrl: String,
        val smallerOption: Offer?,
    ) : LocalModelOffer
}

/**
 * What the system download surface shows for the helper download (Android: the ongoing notification on the Downloads
 * channel). Derived from [LocalModel] transitions, so [Finished] appears only after a download seen in this process.
 */
sealed interface ModelDownloadNotice {
    enum class Phase { QUEUED, DOWNLOADING, PAUSED, VERIFYING }

    /** While [Phase.VERIFYING], [downloadedBytes] counts the bytes checked so far (the transfer itself is complete). */
    data class Active(val phase: Phase, val downloadedBytes: Long, val totalBytes: Long) : ModelDownloadNotice {
        /** 0–100, or null while the size is unknown or the phase has no measurable progress. */
        val percent: Int? get() = if (totalBytes > 0 && phase != Phase.QUEUED && phase != Phase.VERIFYING) {
            ((downloadedBytes * 100) / totalBytes).toInt().coerceIn(0, 100)
        } else {
            null
        }
    }

    data object Finished : ModelDownloadNotice
    data class Failed(val failure: ModelFailure?) : ModelDownloadNotice

    /** Nothing to show (idle, installed at start, cancelled, deleted). */
    data object Hidden : ModelDownloadNotice
}

/** [:platform] Android: posts the download notification. iOS: holds a continued processing task. Must be cheap and never throw. */
fun interface ModelDownloadSurface {
    fun render(notice: ModelDownloadNotice)

    /** True when the progress shows as a notification, so starting a download asks for that permission (Android). */
    val needsNotificationPermission: Boolean get() = true
}

enum class NotEligibleReason { NOT_ARM64, LOW_RAM, LOW_RAM_DEVICE, NOT_ENOUGH_SPACE, DISABLED_BY_GUARD, TIER_NOT_BUILT }

sealed interface TryItResult {
    data class Success(val firstStepText: String, val firstStepMs: Long, val totalMs: Long) : TryItResult
    data class Failed(val reason: ModelFailure) : TryItResult
}

/** [:platform] */
interface PurchaseRepository {
    val entitlement: StateFlow<Entitlement>

    /** Formatted price from the store; null when the store is unreachable. */
    suspend fun loadProduct(): PlusProduct?
    suspend fun purchasePlus(): PurchaseOutcome
    suspend fun restore(): PurchaseOutcome

    /** App start and on resume; handles refund and revocation. */
    suspend fun refresh()
}

data class PlusProduct(val productId: String, val formattedPrice: String)

sealed interface PurchaseOutcome {
    data object Success : PurchaseOutcome
    data object Pending : PurchaseOutcome
    data object Cancelled : PurchaseOutcome
    data object StoreUnavailable : PurchaseOutcome
    data object AlreadyOwned : PurchaseOutcome
    data class Error(val message: String?) : PurchaseOutcome
}

/** [:platform] Schedule, cancel, permission state for nudges and check-in. */
interface NotificationScheduler {
    val permission: StateFlow<NotificationPermission>
    val canScheduleExact: StateFlow<Boolean>
    suspend fun schedule(reminder: Reminder, title: String, body: String)
    suspend fun cancel(id: ReminderId)
    suspend fun cancelAll()
}

enum class NotificationPermission { NOT_ASKED, GRANTED, DENIED }

/**
 * [:platform] The Focus timer outside the app: Android's ongoing notification / Live Update, iOS's Live Activity
 * (docs/plans/FOCUS_LOCK_SCREEN.md). The calls describe what happened; each platform decides what to draw:
 * - [start]: the timer changed while Focus is in front. iOS starts or updates the Live Activity (ActivityKit can only
 *   start one from the foreground); Android draws nothing in front, the in-app ticker covers it.
 * - [show]: the app went to the background with a running timer.
 * - [update]: the state changed from outside the app (a lock-screen action, the end alarm).
 * - [hide]: the app came back to the front. Android removes the notification; iOS keeps the activity (the system
 *   hides it inside its own app).
 * - [clear]: the session paused in the app, ended or completed. Removes everything.
 */
interface FocusTimerSurface {
    fun start(state: FocusSurfaceState) = Unit
    fun show(state: FocusSurfaceState)
    fun update(state: FocusSurfaceState)
    fun hide() = clear()
    fun clear()
}

data class FocusSurfaceState(
    val taskId: String,
    val taskTitle: String,
    val stepText: String,
    /** 0-based. */
    val stepIndex: Int,
    val stepCount: Int,
    /** Defined only while running. */
    val endAtMs: EpochMs?,
    val paused: Boolean,
    /** Remaining seconds when paused (negative = overtime). */
    val remainingSec: Int,
    /** The current step; lock-screen actions carry it so a stale tap is ignored. */
    val stepId: String = "",
    /** Start of the current countdown (`endAtMs - plannedSec`), for a progress ring. Null while paused. */
    val startedAtMs: EpochMs? = null,
    val plannedSec: Int = 0,
    val stepsDone: Int = 0,
    /** "Show the step on the lock screen"; false → only "Focus timer" and the time, no step or task text. */
    val showStepText: Boolean = true,
    val sessionId: String = "",
    /** "Done around 4:35" (docs/plans/TIME_BLINDNESS.md §4.4); null while paused, with the step text hidden, or unknown. */
    val finishAtMs: EpochMs? = null,
)

/** [:platform] */
interface DeviceInfo {
    val totalRamBytes: Long
    fun availableRamBytes(): Long
    val isLowRamDevice: Boolean
    val isArm64: Boolean
    fun freeStorageBytes(): Long
    val countryCode: String
    val osVersion: String
}

/** [:platform] */
interface AppPaths {
    val databasePath: String
    val settingsDir: String
    val deviceStateDir: String
    val modelsDir: String
    val exportCacheDir: String
}

/** [:platform] */
interface AppForegroundState {
    val isForeground: StateFlow<Boolean>
}
