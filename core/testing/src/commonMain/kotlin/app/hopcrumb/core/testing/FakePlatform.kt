package app.hopcrumb.core.testing

import app.hopcrumb.core.domain.model.Entitlement
import app.hopcrumb.core.domain.model.Reminder
import app.hopcrumb.core.domain.model.ReminderId
import app.hopcrumb.core.domain.port.AppForegroundState
import app.hopcrumb.core.domain.port.AppPaths
import app.hopcrumb.core.domain.port.DeviceInfo
import app.hopcrumb.core.domain.port.FocusSurfaceState
import app.hopcrumb.core.domain.port.FocusTimerSurface
import app.hopcrumb.core.domain.port.NotificationPermission
import app.hopcrumb.core.domain.port.NotificationScheduler
import app.hopcrumb.core.domain.port.PlusProduct
import app.hopcrumb.core.domain.port.PurchaseOutcome
import app.hopcrumb.core.domain.port.PurchaseRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

class FakeAppForegroundState(foreground: Boolean = true) : AppForegroundState {
    private val state = MutableStateFlow(foreground)
    override val isForeground: StateFlow<Boolean> = state
    fun set(foreground: Boolean) { state.value = foreground }
}

/** Device classes used by the RAM gate (plan §6.3.2, §8.8). Use the presets or [custom]. */
class FakeDeviceInfo(
    override val totalRamBytes: Long = 8 * GIB,
    var availableRam: Long = totalRamBytes / 2,
    override val isLowRamDevice: Boolean = false,
    override val isArm64: Boolean = true,
    var freeStorage: Long = 32 * GIB,
    override val countryCode: String = "US",
    override val osVersion: String = "16",
) : DeviceInfo {
    override fun availableRamBytes(): Long = availableRam
    override fun freeStorageBytes(): Long = freeStorage

    companion object {
        const val GIB: Long = 1024L * 1024L * 1024L

        fun lowRam3Gb() = FakeDeviceInfo(totalRamBytes = 3 * GIB, isLowRamDevice = true)
        fun ram4Gb() = FakeDeviceInfo(totalRamBytes = 4 * GIB)
        fun ram6Gb() = FakeDeviceInfo(totalRamBytes = 6 * GIB)
        fun ram8Gb() = FakeDeviceInfo(totalRamBytes = 8 * GIB)
        fun ram12Gb() = FakeDeviceInfo(totalRamBytes = 12 * GIB)
        fun notArm64() = FakeDeviceInfo(isArm64 = false)
        fun custom(totalGb: Int, country: String = "US") = FakeDeviceInfo(totalRamBytes = totalGb * GIB, countryCode = country)
    }
}

class FakeAppPaths(root: String = "/tmp/hopcrumb-test") : AppPaths {
    override val databasePath: String = "$root/hopcrumb.db"
    override val settingsDir: String = "$root/datastore"
    override val deviceStateDir: String = "$root/no_backup/datastore"
    override val modelsDir: String = "$root/models"
    override val exportCacheDir: String = "$root/cache/export"
}

/** Records every scheduled and cancelled reminder; [failNextSchedule] simulates the system refusing. */
class FakeNotificationScheduler(
    permission: NotificationPermission = NotificationPermission.GRANTED,
    canScheduleExact: Boolean = false,
) : NotificationScheduler {
    data class Scheduled(val reminder: Reminder, val title: String, val body: String)

    private val permissionState = MutableStateFlow(permission)
    private val exactState = MutableStateFlow(canScheduleExact)
    override val permission: StateFlow<NotificationPermission> = permissionState
    override val canScheduleExact: StateFlow<Boolean> = exactState

    /** Currently pending notifications by reminder id. */
    val pending = linkedMapOf<ReminderId, Scheduled>()
    val scheduleCalls = mutableListOf<Scheduled>()
    val cancelled = mutableListOf<ReminderId>()
    var cancelAllCalls: Int = 0
        private set
    var failNextSchedule: Boolean = false

    fun setPermission(value: NotificationPermission) { permissionState.value = value }
    fun setCanScheduleExact(value: Boolean) { exactState.value = value }

    override suspend fun schedule(reminder: Reminder, title: String, body: String) {
        if (failNextSchedule) {
            failNextSchedule = false
            throw IllegalStateException("scheduling refused")
        }
        val entry = Scheduled(reminder, title, body)
        scheduleCalls += entry
        pending[reminder.id] = entry
    }

    override suspend fun cancel(id: ReminderId) {
        cancelled += id
        pending.remove(id)
    }

    override suspend fun cancelAll() {
        cancelAllCalls++
        pending.clear()
    }
}

/** Records what the timer surface (ongoing notification / Live Activity) was told. */
class FakeFocusTimerSurface : FocusTimerSurface {
    val events = mutableListOf<Event>()
    var current: FocusSurfaceState? = null
        private set

    sealed interface Event {
        data class Start(val state: FocusSurfaceState) : Event
        data class Show(val state: FocusSurfaceState) : Event
        data class Update(val state: FocusSurfaceState) : Event
        data object Hide : Event
        data object Clear : Event
    }

    override fun start(state: FocusSurfaceState) { events += Event.Start(state); current = state }
    override fun hide() { events += Event.Hide; current = null }
    override fun show(state: FocusSurfaceState) { events += Event.Show(state); current = state }
    override fun update(state: FocusSurfaceState) { events += Event.Update(state); current = state }
    override fun clear() { events += Event.Clear; current = null }
}

/** Scripted store: set [nextPurchaseOutcome], [product] and the entitlement directly. */
class FakePurchaseRepository(
    entitlement: Entitlement = FREE,
    var product: PlusProduct? = PlusProduct("plus_unlock", "$4.99"),
    var nextPurchaseOutcome: PurchaseOutcome = PurchaseOutcome.Success,
    var nextRestoreOutcome: PurchaseOutcome = PurchaseOutcome.Success,
    private val nowMs: () -> Long = { 0L },
) : PurchaseRepository {
    private val state = MutableStateFlow(entitlement)
    override val entitlement: StateFlow<Entitlement> = state
    var refreshCalls: Int = 0
        private set

    fun setPlus(plus: Boolean) { state.value = state.value.copy(plus = plus, purchasedAt = if (plus) nowMs() else null) }

    override suspend fun loadProduct(): PlusProduct? = product

    override suspend fun purchasePlus(): PurchaseOutcome = nextPurchaseOutcome.also { applyOutcome(it) }

    override suspend fun restore(): PurchaseOutcome = nextRestoreOutcome.also { applyOutcome(it) }

    override suspend fun refresh() { refreshCalls++ }

    private fun applyOutcome(outcome: PurchaseOutcome) {
        when (outcome) {
            PurchaseOutcome.Success, PurchaseOutcome.AlreadyOwned -> setPlus(true)
            PurchaseOutcome.Pending -> state.value = state.value.copy(pending = true)
            else -> Unit
        }
    }

    companion object {
        val FREE = Entitlement(plus = false, purchasedAt = null, lastVerifiedAt = null, pending = false)
        val PLUS = Entitlement(plus = true, purchasedAt = 0L, lastVerifiedAt = 0L, pending = false)
    }
}
