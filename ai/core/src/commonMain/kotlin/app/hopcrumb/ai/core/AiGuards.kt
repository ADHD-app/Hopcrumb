package app.hopcrumb.ai.core

import app.hopcrumb.core.domain.model.AiGuards
import app.hopcrumb.core.domain.model.EpochMs
import app.hopcrumb.core.domain.port.DeviceStateRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** The part of [AiGuards] that tier resolution reads (plan §6.3.4). */
data class TierGuards(
    /** Set to now + 60 min when PLATFORM reports a quota error. */
    val platformQuotaBlockedUntil: EpochMs = 0L,
    /** Crash-loop guard of plan §6.6.5. */
    val localDisabledByGuard: Boolean = false,
)

/** Where [AiGuards] are kept. Production: `device_state` through [DeviceStateRepository] (plan §5.3). */
interface AiGuardStorage {
    suspend fun read(): AiGuards

    /** Atomic read-modify-write; returns when the write is durable. */
    suspend fun update(transform: (AiGuards) -> AiGuards)
}

/** [AiGuardStorage] over the domain [DeviceStateRepository] (`:data` DataStore). */
class DeviceStateAiGuardStorage(private val repository: DeviceStateRepository) : AiGuardStorage {
    override suspend fun read(): AiGuards = repository.state.first().aiGuards
    override suspend fun update(transform: (AiGuards) -> AiGuards) = repository.updateAiGuards(transform)
}

/** Used when no [DeviceStateRepository] is bound (tests, previews). Guards then last only for the process. */
class InMemoryAiGuardStorage(initial: AiGuards = AiGuards()) : AiGuardStorage {
    private val state = MutableStateFlow(initial)
    private val lock = Mutex()
    val current: AiGuards get() = state.value
    override suspend fun read(): AiGuards = state.value
    override suspend fun update(transform: (AiGuards) -> AiGuards) {
        lock.withLock { state.value = transform(state.value) }
    }
}

/**
 * AI guards (plan §6.3.4, §6.6.5): the 60-minute PLATFORM quota pause and the LOCAL crash-loop guard, persisted in
 * `device_state` so they survive process death.
 *
 * Crash-loop guard: [beginLocalGeneration] writes `generationInFlight = true` (and waits for the write) before a LOCAL
 * load or generation; [endLocalGeneration] clears it on success, failure or cancel. When [load] (first use after app
 * start) still finds the flag, the previous process died inside native code: `localCrashCount` is incremented and the
 * flag cleared. At [CRASH_LIMIT] crashes LOCAL is switched off (`localDisabledByGuard`) until the user turns it back on
 * ([resetLocalGuard]). A successful generation resets the count.
 */
class AiGuardStore(private val storage: AiGuardStorage = InMemoryAiGuardStorage()) {
    private val mutex = Mutex()
    private var loaded = false
    private val _guards = MutableStateFlow(TierGuards())

    /** What tier resolution reads. Valid after [load]. */
    val guards: StateFlow<TierGuards> = _guards.asStateFlow()

    private val _state = MutableStateFlow(AiGuards())

    /** The full persisted guard record (for the debug screen and Settings "The helper stopped unexpectedly"). */
    val state: StateFlow<AiGuards> = _state.asStateFlow()

    /** Reads the persisted guards once per process and applies crash detection. Safe to call often. */
    suspend fun load() {
        mutex.withLock {
            if (loaded) return
            val stored = runCatchingNonCancel { storage.read() } ?: AiGuards()
            if (stored.generationInFlight) {
                write { g ->
                    val count = g.localCrashCount + 1
                    g.copy(
                        generationInFlight = false,
                        localCrashCount = count,
                        localDisabledByGuard = g.localDisabledByGuard || count >= CRASH_LIMIT,
                    )
                }
            } else {
                publish(stored)
            }
            loaded = true
        }
    }

    /** PLATFORM returned a quota error: skip it until [until]. */
    suspend fun blockPlatformUntil(until: EpochMs) = locked {
        write { it.copy(platformQuotaBlockedUntil = maxOf(it.platformQuotaBlockedUntil ?: 0L, until)) }
    }

    /** Before a LOCAL load or generation. Returns after the flag is written. */
    suspend fun beginLocalGeneration() = locked { write { it.copy(generationInFlight = true) } }

    /** After a LOCAL generation ends in any way. [success] (a valid reply) resets the crash count. */
    suspend fun endLocalGeneration(success: Boolean) = locked {
        write { it.copy(generationInFlight = false, localCrashCount = if (success) 0 else it.localCrashCount) }
    }

    /** Settings "Turn it back on" (or a crash-guard decision made by `:ai:provider-local`). */
    suspend fun setLocalDisabledByGuard(disabled: Boolean) = locked {
        write { it.copy(localDisabledByGuard = disabled, localCrashCount = if (disabled) it.localCrashCount else 0) }
    }

    suspend fun resetLocalGuard() = setLocalDisabledByGuard(false)

    private suspend fun locked(block: suspend () -> Unit) {
        load()
        mutex.withLock { block() }
    }

    /** Must hold [mutex]. Updates storage, then publishes what was written. */
    private suspend fun write(transform: (AiGuards) -> AiGuards) {
        var written: AiGuards? = null
        val ok = runCatchingNonCancel {
            storage.update { g -> transform(g).also { written = it } }
        } != null
        // Storage failure: keep the guard in memory so this process still honours it.
        publish(if (ok) written ?: transform(_state.value) else transform(_state.value))
    }

    private fun publish(g: AiGuards) {
        _state.value = g
        _guards.value = TierGuards(
            platformQuotaBlockedUntil = g.platformQuotaBlockedUntil ?: 0L,
            localDisabledByGuard = g.localDisabledByGuard,
        )
    }

    companion object {
        const val CRASH_LIMIT = 2
    }
}

/** Runs [block]; rethrows cancellation, maps any other failure to null. */
internal suspend fun <T> runCatchingNonCancel(block: suspend () -> T): T? = try {
    block()
} catch (e: kotlinx.coroutines.CancellationException) {
    throw e
} catch (_: Throwable) {
    null
}
