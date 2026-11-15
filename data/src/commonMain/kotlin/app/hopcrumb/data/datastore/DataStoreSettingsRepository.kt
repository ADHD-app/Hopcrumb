package app.hopcrumb.data.datastore

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import app.hopcrumb.core.domain.model.AmbientSound
import app.hopcrumb.core.domain.model.Settings
import app.hopcrumb.core.domain.port.SettingsRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/**
 * `settings.preferences_pb`: one key per [Settings] field, key name = field name (plan §5.3).
 * Enums are stored by name; a null field has no key. Keys are only added, never renamed or re-typed (plan §5.4).
 */
internal class DataStoreSettingsRepository(private val store: DataStore<Preferences>) : SettingsRepository {
    override val settings: Flow<Settings> = store.data.map { it.toSettings() }.distinctUntilChanged()

    override suspend fun update(transform: (Settings) -> Settings) {
        store.edit { prefs -> prefs.write(transform(prefs.toSettings())) }
    }
}

internal object SettingsKeys {
    val onboardingCompleted = booleanPreferencesKey("onboardingCompleted")
    val aiPreference = stringPreferencesKey("aiPreference")
    val defaultDetail = stringPreferencesKey("defaultDetail")
    val themeMode = stringPreferencesKey("themeMode")
    val plusThemeId = stringPreferencesKey("plusThemeId")
    val timerFaceId = stringPreferencesKey("timerFaceId")
    val showTimerDigits = booleanPreferencesKey("showTimerDigits")
    val autoStartTimer = booleanPreferencesKey("autoStartTimer")
    val keepScreenOnInFocus = booleanPreferencesKey("keepScreenOnInFocus")
    val lockScreenShowsStep = booleanPreferencesKey("lockScreenShowsStep")
    val useRealTimes = booleanPreferencesKey("useRealTimes")
    val timingResetAt = longPreferencesKey("timingResetAt")
    val timeCues = booleanPreferencesKey("timeCues")
    val companionDefault = booleanPreferencesKey("companionDefault")
    val checkInMinutes = intPreferencesKey("checkInMinutes")
    val companionSounds = booleanPreferencesKey("companionSounds")
    val ambientSound = stringPreferencesKey("ambientSound")
    val ambientVolume = intPreferencesKey("ambientVolume")
    val timerSound = booleanPreferencesKey("timerSound")
    val haptics = booleanPreferencesKey("haptics")
    val celebration = stringPreferencesKey("celebration")
    val celebrationSound = booleanPreferencesKey("celebrationSound")
    val dailyCheckInEnabled = booleanPreferencesKey("dailyCheckInEnabled")
    val dailyCheckInMinuteOfDay = intPreferencesKey("dailyCheckInMinuteOfDay")
    val dailyCheckInIgnoredDays = intPreferencesKey("dailyCheckInIgnoredDays")
    val quietStartMinuteOfDay = intPreferencesKey("quietStartMinuteOfDay")
    val quietEndMinuteOfDay = intPreferencesKey("quietEndMinuteOfDay")
    val modelWifiOnly = booleanPreferencesKey("modelWifiOnly")
    val plusCardShownCount = intPreferencesKey("plusCardShownCount")
    val plusCardDismissedAt = longPreferencesKey("plusCardDismissedAt")
    val reviewPromptRequestedAt = longPreferencesKey("reviewPromptRequestedAt")
    val dailyCheckInOfferShown = booleanPreferencesKey("dailyCheckInOfferShown")
    val nudgeRotationIndex = intPreferencesKey("nudgeRotationIndex")
}

internal fun Preferences.toSettings(): Settings {
    val d = Settings()
    val k = SettingsKeys
    return Settings(
        onboardingCompleted = this[k.onboardingCompleted] ?: d.onboardingCompleted,
        aiPreference = enumOr(this[k.aiPreference], d.aiPreference),
        defaultDetail = enumOr(this[k.defaultDetail], d.defaultDetail),
        themeMode = enumOr(this[k.themeMode], d.themeMode),
        plusThemeId = this[k.plusThemeId],
        timerFaceId = this[k.timerFaceId] ?: d.timerFaceId,
        showTimerDigits = this[k.showTimerDigits] ?: d.showTimerDigits,
        autoStartTimer = this[k.autoStartTimer] ?: d.autoStartTimer,
        keepScreenOnInFocus = this[k.keepScreenOnInFocus] ?: d.keepScreenOnInFocus,
        lockScreenShowsStep = this[k.lockScreenShowsStep] ?: d.lockScreenShowsStep,
        useRealTimes = this[k.useRealTimes] ?: d.useRealTimes,
        timingResetAt = this[k.timingResetAt],
        timeCues = this[k.timeCues] ?: d.timeCues,
        companionDefault = this[k.companionDefault] ?: d.companionDefault,
        checkInMinutes = this[k.checkInMinutes] ?: d.checkInMinutes,
        companionSounds = this[k.companionSounds] ?: d.companionSounds,
        ambientSound = this[k.ambientSound]?.let { name -> AmbientSound.entries.firstOrNull { it.name == name } },
        ambientVolume = (this[k.ambientVolume] ?: d.ambientVolume).coerceIn(0, 100),
        timerSound = this[k.timerSound] ?: d.timerSound,
        haptics = this[k.haptics] ?: d.haptics,
        celebration = enumOr(this[k.celebration], d.celebration),
        celebrationSound = this[k.celebrationSound] ?: d.celebrationSound,
        dailyCheckInEnabled = this[k.dailyCheckInEnabled] ?: d.dailyCheckInEnabled,
        dailyCheckInMinuteOfDay = this[k.dailyCheckInMinuteOfDay] ?: d.dailyCheckInMinuteOfDay,
        dailyCheckInIgnoredDays = this[k.dailyCheckInIgnoredDays] ?: d.dailyCheckInIgnoredDays,
        quietStartMinuteOfDay = this[k.quietStartMinuteOfDay] ?: d.quietStartMinuteOfDay,
        quietEndMinuteOfDay = this[k.quietEndMinuteOfDay] ?: d.quietEndMinuteOfDay,
        modelWifiOnly = this[k.modelWifiOnly] ?: d.modelWifiOnly,
        plusCardShownCount = this[k.plusCardShownCount] ?: d.plusCardShownCount,
        plusCardDismissedAt = this[k.plusCardDismissedAt],
        reviewPromptRequestedAt = this[k.reviewPromptRequestedAt],
        dailyCheckInOfferShown = this[k.dailyCheckInOfferShown] ?: d.dailyCheckInOfferShown,
        nudgeRotationIndex = this[k.nudgeRotationIndex] ?: d.nudgeRotationIndex,
    )
}

internal fun MutablePreferences.write(s: Settings) {
    val k = SettingsKeys
    this[k.onboardingCompleted] = s.onboardingCompleted
    this[k.aiPreference] = s.aiPreference.name
    this[k.defaultDetail] = s.defaultDetail.name
    this[k.themeMode] = s.themeMode.name
    setOrRemove(k.plusThemeId, s.plusThemeId)
    this[k.timerFaceId] = s.timerFaceId
    this[k.showTimerDigits] = s.showTimerDigits
    this[k.autoStartTimer] = s.autoStartTimer
    this[k.keepScreenOnInFocus] = s.keepScreenOnInFocus
    this[k.lockScreenShowsStep] = s.lockScreenShowsStep
    this[k.useRealTimes] = s.useRealTimes
    setOrRemove(k.timingResetAt, s.timingResetAt)
    this[k.timeCues] = s.timeCues
    this[k.companionDefault] = s.companionDefault
    this[k.checkInMinutes] = s.checkInMinutes
    this[k.companionSounds] = s.companionSounds
    setOrRemove(k.ambientSound, s.ambientSound?.name)
    this[k.ambientVolume] = s.ambientVolume
    this[k.timerSound] = s.timerSound
    this[k.haptics] = s.haptics
    this[k.celebration] = s.celebration.name
    this[k.celebrationSound] = s.celebrationSound
    this[k.dailyCheckInEnabled] = s.dailyCheckInEnabled
    this[k.dailyCheckInMinuteOfDay] = s.dailyCheckInMinuteOfDay
    this[k.dailyCheckInIgnoredDays] = s.dailyCheckInIgnoredDays
    this[k.quietStartMinuteOfDay] = s.quietStartMinuteOfDay
    this[k.quietEndMinuteOfDay] = s.quietEndMinuteOfDay
    this[k.modelWifiOnly] = s.modelWifiOnly
    this[k.plusCardShownCount] = s.plusCardShownCount
    setOrRemove(k.plusCardDismissedAt, s.plusCardDismissedAt)
    setOrRemove(k.reviewPromptRequestedAt, s.reviewPromptRequestedAt)
    this[k.dailyCheckInOfferShown] = s.dailyCheckInOfferShown
    this[k.nudgeRotationIndex] = s.nudgeRotationIndex
}

/** Unknown or missing enum names fall back to the default (a value from a newer app version, say). */
internal inline fun <reified E : Enum<E>> enumOr(name: String?, default: E): E =
    name?.let { n -> enumValues<E>().firstOrNull { it.name == n } } ?: default

internal fun <T> MutablePreferences.setOrRemove(key: Preferences.Key<T>, value: T?) {
    if (value == null) remove(key) else this[key] = value
}

