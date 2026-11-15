package app.hopcrumb.data

import androidx.datastore.preferences.core.Preferences
import androidx.datastore.core.DataStore
import app.hopcrumb.core.domain.model.AiPreference
import app.hopcrumb.core.domain.model.CelebrationLevel
import app.hopcrumb.core.domain.model.DetailLevel
import app.hopcrumb.core.domain.model.Entitlement
import app.hopcrumb.core.domain.model.LocalModel
import app.hopcrumb.core.domain.model.LocalModelStatus
import app.hopcrumb.core.domain.model.ModelFailure
import app.hopcrumb.core.domain.model.Settings
import app.hopcrumb.core.domain.model.ThemeMode
import app.hopcrumb.data.datastore.AiGuards
import app.hopcrumb.data.datastore.DataStoreDeviceStateRepository
import app.hopcrumb.data.datastore.DataStoreFiles
import app.hopcrumb.data.datastore.DataStoreSettingsRepository
import app.hopcrumb.data.datastore.DeviceState
import app.hopcrumb.data.datastore.SettingsVersionMigration
import app.hopcrumb.data.datastore.createPreferencesDataStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import okio.FileSystem
import okio.Path.Companion.toPath
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class DataStoreTest {
    private val root = tempDir()
    private val paths = TestPaths(root)
    private val scopes = mutableListOf<CoroutineScope>()

    @AfterTest
    fun tearDown() {
        scopes.forEach { it.cancel() }
        root.deleteTree()
    }

    private fun settingsStore(): DataStore<Preferences> = createPreferencesDataStore(
        dir = paths.settingsDir, fileName = DataStoreFiles.SETTINGS, scope = newScope(),
        migrations = listOf(SettingsVersionMigration),
    )

    private fun deviceStore(): DataStore<Preferences> =
        createPreferencesDataStore(dir = paths.deviceStateDir, fileName = DataStoreFiles.DEVICE_STATE, scope = newScope())

    private fun newScope() = CoroutineScope(Dispatchers.Default + SupervisorJob()).also { scopes += it }

    @Test
    fun settings_defaultsAndVersionStamp() = runTest {
        val store = settingsStore()
        val repo = DataStoreSettingsRepository(store)
        assertEquals(Settings(), repo.settings.first())
        assertEquals(1, store.data.first()[DataStoreFiles.settingsVersionKey])
        assertTrue(FileSystem.SYSTEM.exists(paths.settingsDir.toPath() / "settings.preferences_pb"))
    }

    @Test
    fun settings_roundTripEveryField() = runTest {
        val changed = Settings(
            onboardingCompleted = true, aiPreference = AiPreference.LOCAL, defaultDetail = DetailLevel.TINIER,
            themeMode = ThemeMode.DARK, plusThemeId = "forest", timerFaceId = "bar", showTimerDigits = false,
            autoStartTimer = false, keepScreenOnInFocus = false, lockScreenShowsStep = false, useRealTimes = false,
            timingResetAt = 789L, timeCues = true, companionDefault = true, checkInMinutes = 15,
            companionSounds = true, ambientSound = app.hopcrumb.core.domain.model.AmbientSound.RAIN, ambientVolume = 30,
            timerSound = false, haptics = false,
            celebration = CelebrationLevel.SUBTLE, celebrationSound = false, dailyCheckInEnabled = true,
            dailyCheckInMinuteOfDay = 600, dailyCheckInIgnoredDays = 2, quietStartMinuteOfDay = 1300,
            quietEndMinuteOfDay = 420, modelWifiOnly = false, plusCardShownCount = 1, plusCardDismissedAt = 123L,
            reviewPromptRequestedAt = 456L, dailyCheckInOfferShown = true, nudgeRotationIndex = 7,
        )
        val repo = DataStoreSettingsRepository(settingsStore())
        repo.update { changed }
        assertEquals(changed, repo.settings.first())

        // Nullable fields go back to null; other fields stay.
        repo.update { it.copy(plusThemeId = null, plusCardDismissedAt = null) }
        assertEquals(changed.copy(plusThemeId = null, plusCardDismissedAt = null), repo.settings.first())
    }

    @Test
    fun settings_keyNamesAreFieldNames() = runTest {
        val store = settingsStore()
        DataStoreSettingsRepository(store).update { it.copy(plusThemeId = "x", plusCardDismissedAt = 1, reviewPromptRequestedAt = 2, timingResetAt = 3) }
        val keys = store.data.first().asMap().keys.map { it.name }.toSet()
        val expected = setOf(
            "onboardingCompleted", "aiPreference", "defaultDetail", "themeMode", "plusThemeId", "timerFaceId",
            "showTimerDigits", "autoStartTimer", "keepScreenOnInFocus", "lockScreenShowsStep", "useRealTimes", "timingResetAt", "timeCues", "companionDefault", "checkInMinutes",
            "companionSounds", "ambientVolume", "timerSound", "haptics", "celebration",
            "celebrationSound", "dailyCheckInEnabled", "dailyCheckInMinuteOfDay", "dailyCheckInIgnoredDays",
            "quietStartMinuteOfDay", "quietEndMinuteOfDay", "modelWifiOnly", "plusCardShownCount", "plusCardDismissedAt",
            "reviewPromptRequestedAt", "dailyCheckInOfferShown", "nudgeRotationIndex", "settingsVersion",
        )
        assertEquals(expected, keys)
    }

    @Test
    fun deviceState_defaultsAndRoundTrip() = runTest {
        val repo = DataStoreDeviceStateRepository(deviceStore())
        assertEquals(DeviceState(), repo.state.first())
        assertEquals(LocalModelStatus.NOT_INSTALLED, repo.state.first().localModel.status)

        val changed = DeviceState(
            entitlement = Entitlement(plus = true, purchasedAt = 10, lastVerifiedAt = 20, pending = false),
            localModel = LocalModel(
                status = LocalModelStatus.FAILED, modelId = "qwen", version = "1", sizeBytes = 1_000_000_000L,
                downloadedBytes = 5, sha256 = "abc", failure = ModelFailure.NO_SPACE, installedAt = 30,
                measuredTokensPerSec = 12.5f,
            ),
            aiGuards = AiGuards(generationInFlight = true, localCrashCount = 2, localDisabledByGuard = true, platformQuotaBlockedUntil = 40),
            notificationsAsked = true, exactAlarmCardDismissed = true, micAsked = true,
            sessionCount = 3, completedTasksAtLastPlusCard = 4,
        )
        repo.update { changed }
        assertEquals(changed, repo.state.first())

        assertEquals(4, repo.incrementSessionCount())
        repo.setEntitlement(Entitlement(plus = false, purchasedAt = null, lastVerifiedAt = 50, pending = true))
        repo.updateAiGuards { it.copy(generationInFlight = false) }
        val s = repo.state.first()
        assertEquals(4, s.sessionCount)
        assertEquals(Entitlement(false, null, 50, true), s.entitlement)
        assertEquals(false, s.aiGuards.generationInFlight)
        assertEquals(2, s.aiGuards.localCrashCount)
        assertTrue(FileSystem.SYSTEM.exists(paths.deviceStateDir.toPath() / "device_state.preferences_pb"))
    }
}
