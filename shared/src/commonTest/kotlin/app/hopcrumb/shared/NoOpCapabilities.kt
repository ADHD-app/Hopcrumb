package app.hopcrumb.shared

import app.hopcrumb.core.domain.model.EpochMs
import app.hopcrumb.core.domain.model.Entitlement
import app.hopcrumb.core.domain.model.Reminder
import app.hopcrumb.core.domain.model.ReminderId
import app.hopcrumb.core.domain.port.AppForegroundState
import app.hopcrumb.core.domain.port.DeviceInfo
import app.hopcrumb.core.domain.port.FocusSurfaceState
import app.hopcrumb.core.domain.port.FocusTimerSurface
import app.hopcrumb.core.domain.port.IdGenerator
import app.hopcrumb.core.domain.port.LocalTimeCalculator
import app.hopcrumb.core.domain.port.NotificationPermission
import app.hopcrumb.core.domain.port.NotificationScheduler
import app.hopcrumb.core.domain.port.PlusProduct
import app.hopcrumb.core.domain.port.PurchaseOutcome
import app.hopcrumb.core.domain.port.PurchaseRepository
import app.hopcrumb.platform.Clipboard
import app.hopcrumb.platform.ExportOutcome
import app.hopcrumb.platform.ExternalActions
import app.hopcrumb.platform.FileExporter
import app.hopcrumb.platform.FileImporter
import app.hopcrumb.platform.ImportPick
import app.hopcrumb.platform.Haptics
import app.hopcrumb.platform.KeepScreenOn
import app.hopcrumb.platform.PermissionRequester
import app.hopcrumb.platform.ReviewPrompter
import app.hopcrumb.platform.SoundPlayer
import app.hopcrumb.platform.SpeechResult
import app.hopcrumb.platform.SpeechToText
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.plus
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import org.koin.core.module.Module
import org.koin.dsl.module
import kotlin.time.Instant
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

/**
 * Safe no-op stand-ins for every `:platform` binding (domain capability ports and UI capabilities), used by the Koin
 * graph tests in place of `platformModule`, which needs an Android Context or UIKit.
 */
val noOpCapabilitiesModule: Module = module {
    single<IdGenerator> { UuidIdGenerator }
    single<LocalTimeCalculator> { SystemLocalTimeCalculator }
    single<NotificationScheduler> { NoNotificationScheduler() }
    single<FocusTimerSurface> { NoFocusTimerSurface }
    single<DeviceInfo> { UnknownDeviceInfo }
    single<AppForegroundState> { AlwaysForeground }
    single<PurchaseRepository> { NoStorePurchases() }

    single<Haptics> { NoHaptics }
    single<SoundPlayer> { NoSound }
    single<KeepScreenOn> { NoKeepScreenOn }
    single<FileExporter> { NoFileExporter }
    single<FileImporter> { NoFileImporter }
    single<ExternalActions> { NoExternalActions }
    single<PermissionRequester> { NoPermissionRequester }
    single<ReviewPrompter> { NoReviewPrompter }
    single<SpeechToText> { NoSpeechToText }
    single<Clipboard> { NoClipboard }
}

@OptIn(ExperimentalUuidApi::class)
private object UuidIdGenerator : IdGenerator {
    override fun newId(): String = Uuid.random().toString()
}

private object SystemLocalTimeCalculator : LocalTimeCalculator {
    override fun minuteOfDay(at: EpochMs): Int {
        val t = Instant.fromEpochMilliseconds(at).toLocalDateTime(TimeZone.currentSystemDefault())
        return t.hour * 60 + t.minute
    }

    override fun atMinuteOfDay(at: EpochMs, minuteOfDay: Int, dayOffset: Int): EpochMs {
        val zone = TimeZone.currentSystemDefault()
        val date = Instant.fromEpochMilliseconds(at).toLocalDateTime(zone).date.plus(DatePeriod(days = dayOffset))
        val m = minuteOfDay.coerceIn(0, 24 * 60 - 1)
        return LocalDateTime(date, LocalTime(m / 60, m % 60)).toInstant(zone).toEpochMilliseconds()
    }
}

private class NoNotificationScheduler : NotificationScheduler {
    override val permission: StateFlow<NotificationPermission> = MutableStateFlow(NotificationPermission.NOT_ASKED)
    override val canScheduleExact: StateFlow<Boolean> = MutableStateFlow(false)
    override suspend fun schedule(reminder: Reminder, title: String, body: String) = Unit
    override suspend fun cancel(id: ReminderId) = Unit
    override suspend fun cancelAll() = Unit
}

private object NoFocusTimerSurface : FocusTimerSurface {
    override fun show(state: FocusSurfaceState) = Unit
    override fun update(state: FocusSurfaceState) = Unit
    override fun clear() = Unit
}

private object UnknownDeviceInfo : DeviceInfo {
    override val totalRamBytes: Long = 0
    override fun availableRamBytes(): Long = 0
    override val isLowRamDevice: Boolean = true
    override val isArm64: Boolean = false
    override fun freeStorageBytes(): Long = 0
    override val countryCode: String = ""
    override val osVersion: String = ""
}

private object AlwaysForeground : AppForegroundState {
    override val isForeground: StateFlow<Boolean> = MutableStateFlow(true)
}

private class NoStorePurchases : PurchaseRepository {
    override val entitlement: StateFlow<Entitlement> =
        MutableStateFlow(Entitlement(plus = false, purchasedAt = null, lastVerifiedAt = null, pending = false))
    override suspend fun loadProduct(): PlusProduct? = null
    override suspend fun purchasePlus(): PurchaseOutcome = PurchaseOutcome.StoreUnavailable
    override suspend fun restore(): PurchaseOutcome = PurchaseOutcome.StoreUnavailable
    override suspend fun refresh() = Unit
}

private object NoHaptics : Haptics {
    override fun stepDone() = Unit
    override fun taskDone() = Unit
    override fun tick() = Unit
}

private object NoSound : SoundPlayer {
    override fun playTimerEnd() = Unit
    override fun playCelebration() = Unit
    override fun playCheckIn() = Unit
}

private object NoKeepScreenOn : KeepScreenOn {
    override fun set(enabled: Boolean) = Unit
}

private object NoFileImporter : FileImporter {
    override suspend fun pickText(maxBytes: Long): ImportPick = ImportPick.Cancelled
}

private object NoFileExporter : FileExporter {
    override suspend fun export(sourcePath: String, suggestedName: String, mimeType: String) = ExportOutcome.FAILED
}

private object NoExternalActions : ExternalActions {
    override fun dial(number: String) = false
    override fun sms(number: String) = false
    override fun email(to: String, subject: String, body: String) = false
    override fun openUrl(url: String) = false
    override fun openNotificationSettings() = false
    override fun openExactAlarmSettings() = false
    override fun openBatterySettings() = false
    override fun openAppStoreListing() = false
}

private object NoPermissionRequester : PermissionRequester {
    override suspend fun requestNotifications() = false
}

private object NoReviewPrompter : ReviewPrompter {
    override suspend fun request() = Unit
}

private object NoSpeechToText : SpeechToText {
    override val isAvailable: StateFlow<Boolean> = MutableStateFlow(false)
    override suspend fun listen(onPartial: (String) -> Unit): SpeechResult = SpeechResult.Unavailable
    override fun stop() = Unit
}

private object NoClipboard : Clipboard {
    override fun copy(text: String) = Unit
}
