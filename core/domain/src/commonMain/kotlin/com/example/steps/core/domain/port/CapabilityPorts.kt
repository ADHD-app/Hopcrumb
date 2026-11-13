package com.example.steps.core.domain.port

import com.example.steps.core.domain.ai.AiEvent
import com.example.steps.core.domain.ai.AiRequest
import com.example.steps.core.domain.model.AiTier
import com.example.steps.core.domain.model.EpochMs
import com.example.steps.core.domain.model.Entitlement
import com.example.steps.core.domain.model.ModelFailure
import com.example.steps.core.domain.model.ModelState
import com.example.steps.core.domain.model.Reminder
import com.example.steps.core.domain.model.ReminderId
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
    fun offer(): LocalModelOffer
    suspend fun download(modelId: String, wifiOnly: Boolean)
    suspend fun pause()
    suspend fun resume()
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

/** [:platform] */
interface FocusTimerSurface {
    fun show(state: FocusSurfaceState)
    fun update(state: FocusSurfaceState)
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
