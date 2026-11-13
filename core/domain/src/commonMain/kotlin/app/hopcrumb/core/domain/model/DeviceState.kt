package app.hopcrumb.core.domain.model

/**
 * Contents of `device_state.preferences_pb` (plan §5.3). Never backed up or transferred: everything here is about
 * this device (store cache, the downloaded model, crash guards, which permission prompts were shown).
 * "Delete all my data" keeps [entitlement], [localModel] and [aiGuards] and resets the rest.
 */
data class DeviceState(
    val entitlement: Entitlement = Entitlement(plus = false, purchasedAt = null, lastVerifiedAt = null, pending = false),
    val localModel: LocalModel = DEFAULT_LOCAL_MODEL,
    val aiGuards: AiGuards = AiGuards(),
    val notificationsAsked: Boolean = false,
    val exactAlarmCardDismissed: Boolean = false,
    val micAsked: Boolean = false,
    /** App sessions started on this device (Plus timing rule 1). */
    val sessionCount: Int = 0,
    /** `LocalStats.tasksCompleted` when the Plus card was last shown (Plus timing rule 3). */
    val completedTasksAtLastPlusCard: Int = 0,
) {
    companion object {
        val DEFAULT_LOCAL_MODEL = LocalModel(
            status = LocalModelStatus.NOT_INSTALLED, modelId = null, version = null, sizeBytes = null,
            downloadedBytes = 0L, sha256 = null, failure = null, installedAt = null, measuredTokensPerSec = null,
        )
    }
}

/** AI crash and quota guards (plan §6.3). */
data class AiGuards(
    /** True while a LOCAL generation runs; still true at next launch = the process died mid-generation. */
    val generationInFlight: Boolean = false,
    val localCrashCount: Int = 0,
    val localDisabledByGuard: Boolean = false,
    val platformQuotaBlockedUntil: EpochMs? = null,
)
