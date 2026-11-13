package app.hopcrumb.data.datastore

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import app.hopcrumb.core.domain.model.Entitlement
import app.hopcrumb.core.domain.model.LocalModel
import app.hopcrumb.core.domain.model.ModelFailure
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/** The device-state model and port live in `:core:domain` (so `:ai:core` and `:platform` can use them). */
typealias DeviceState = app.hopcrumb.core.domain.model.DeviceState
typealias AiGuards = app.hopcrumb.core.domain.model.AiGuards
typealias DeviceStateRepository = app.hopcrumb.core.domain.port.DeviceStateRepository

internal class DataStoreDeviceStateRepository(private val store: DataStore<Preferences>) : DeviceStateRepository {
    override val state: Flow<DeviceState> = store.data.map { it.toDeviceState() }.distinctUntilChanged()

    override suspend fun update(transform: (DeviceState) -> DeviceState) {
        store.edit { prefs -> prefs.write(transform(prefs.toDeviceState())) }
    }

    override suspend fun incrementSessionCount(): Int {
        var next = 0
        store.edit { prefs ->
            next = (prefs[DeviceStateKeys.sessionCount] ?: 0) + 1
            prefs[DeviceStateKeys.sessionCount] = next
        }
        return next
    }
}

/** Key name = field name, prefixed by the record it belongs to where the field name alone is ambiguous. */
internal object DeviceStateKeys {
    val entitlementPlus = booleanPreferencesKey("entitlementPlus")
    val entitlementPurchasedAt = longPreferencesKey("entitlementPurchasedAt")
    val entitlementLastVerifiedAt = longPreferencesKey("entitlementLastVerifiedAt")
    val entitlementPending = booleanPreferencesKey("entitlementPending")

    val localModelStatus = stringPreferencesKey("localModelStatus")
    val localModelId = stringPreferencesKey("localModelId")
    val localModelVersion = stringPreferencesKey("localModelVersion")
    val localModelSizeBytes = longPreferencesKey("localModelSizeBytes")
    val localModelDownloadedBytes = longPreferencesKey("localModelDownloadedBytes")
    val localModelSha256 = stringPreferencesKey("localModelSha256")
    val localModelFailure = stringPreferencesKey("localModelFailure")
    val localModelInstalledAt = longPreferencesKey("localModelInstalledAt")
    val localModelMeasuredTokensPerSec = floatPreferencesKey("localModelMeasuredTokensPerSec")

    val generationInFlight = booleanPreferencesKey("generationInFlight")
    val localCrashCount = intPreferencesKey("localCrashCount")
    val localDisabledByGuard = booleanPreferencesKey("localDisabledByGuard")
    val platformQuotaBlockedUntil = longPreferencesKey("platformQuotaBlockedUntil")

    val notificationsAsked = booleanPreferencesKey("notificationsAsked")
    val exactAlarmCardDismissed = booleanPreferencesKey("exactAlarmCardDismissed")
    val micAsked = booleanPreferencesKey("micAsked")
    val sessionCount = intPreferencesKey("sessionCount")
    val completedTasksAtLastPlusCard = intPreferencesKey("completedTasksAtLastPlusCard")
}

internal fun Preferences.toDeviceState(): DeviceState {
    val k = DeviceStateKeys
    val d = DeviceState()
    return DeviceState(
        entitlement = Entitlement(
            plus = this[k.entitlementPlus] ?: d.entitlement.plus,
            purchasedAt = this[k.entitlementPurchasedAt],
            lastVerifiedAt = this[k.entitlementLastVerifiedAt],
            pending = this[k.entitlementPending] ?: d.entitlement.pending,
        ),
        localModel = LocalModel(
            status = enumOr(this[k.localModelStatus], d.localModel.status),
            modelId = this[k.localModelId],
            version = this[k.localModelVersion],
            sizeBytes = this[k.localModelSizeBytes],
            downloadedBytes = this[k.localModelDownloadedBytes] ?: d.localModel.downloadedBytes,
            sha256 = this[k.localModelSha256],
            failure = this[k.localModelFailure]?.let { n -> ModelFailure.entries.firstOrNull { it.name == n } },
            installedAt = this[k.localModelInstalledAt],
            measuredTokensPerSec = this[k.localModelMeasuredTokensPerSec],
        ),
        aiGuards = AiGuards(
            generationInFlight = this[k.generationInFlight] ?: false,
            localCrashCount = this[k.localCrashCount] ?: 0,
            localDisabledByGuard = this[k.localDisabledByGuard] ?: false,
            platformQuotaBlockedUntil = this[k.platformQuotaBlockedUntil],
        ),
        notificationsAsked = this[k.notificationsAsked] ?: false,
        exactAlarmCardDismissed = this[k.exactAlarmCardDismissed] ?: false,
        micAsked = this[k.micAsked] ?: false,
        sessionCount = this[k.sessionCount] ?: 0,
        completedTasksAtLastPlusCard = this[k.completedTasksAtLastPlusCard] ?: 0,
    )
}

internal fun MutablePreferences.write(s: DeviceState) {
    val k = DeviceStateKeys
    this[k.entitlementPlus] = s.entitlement.plus
    setOrRemove(k.entitlementPurchasedAt, s.entitlement.purchasedAt)
    setOrRemove(k.entitlementLastVerifiedAt, s.entitlement.lastVerifiedAt)
    this[k.entitlementPending] = s.entitlement.pending

    this[k.localModelStatus] = s.localModel.status.name
    setOrRemove(k.localModelId, s.localModel.modelId)
    setOrRemove(k.localModelVersion, s.localModel.version)
    setOrRemove(k.localModelSizeBytes, s.localModel.sizeBytes)
    this[k.localModelDownloadedBytes] = s.localModel.downloadedBytes
    setOrRemove(k.localModelSha256, s.localModel.sha256)
    setOrRemove(k.localModelFailure, s.localModel.failure?.name)
    setOrRemove(k.localModelInstalledAt, s.localModel.installedAt)
    setOrRemove(k.localModelMeasuredTokensPerSec, s.localModel.measuredTokensPerSec)

    this[k.generationInFlight] = s.aiGuards.generationInFlight
    this[k.localCrashCount] = s.aiGuards.localCrashCount
    this[k.localDisabledByGuard] = s.aiGuards.localDisabledByGuard
    setOrRemove(k.platformQuotaBlockedUntil, s.aiGuards.platformQuotaBlockedUntil)

    this[k.notificationsAsked] = s.notificationsAsked
    this[k.exactAlarmCardDismissed] = s.exactAlarmCardDismissed
    this[k.micAsked] = s.micAsked
    this[k.sessionCount] = s.sessionCount
    this[k.completedTasksAtLastPlusCard] = s.completedTasksAtLastPlusCard
}
