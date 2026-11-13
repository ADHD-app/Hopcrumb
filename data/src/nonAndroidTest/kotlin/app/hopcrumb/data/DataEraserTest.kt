package app.hopcrumb.data

import app.hopcrumb.core.domain.model.AiPreference
import app.hopcrumb.core.domain.model.Entitlement
import app.hopcrumb.core.domain.model.Settings
import app.hopcrumb.core.domain.port.StatCounter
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
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DataEraserTest {
    private val t = TestDb()
    private val root = tempDir()
    private val paths = TestPaths(root)
    private val scope = CoroutineScope(Dispatchers.Default + SupervisorJob())

    @AfterTest
    fun tearDown() {
        scope.cancel()
        t.close()
        root.deleteTree()
    }

    @Test
    fun deleteAll_wipesEveryTableBothDataStoresAndExports() = runTest {
        val settingsStore = createPreferencesDataStore(
            paths.settingsDir, DataStoreFiles.SETTINGS, scope, migrations = listOf(SettingsVersionMigration),
        )
        val deviceStore = createPreferencesDataStore(paths.deviceStateDir, DataStoreFiles.DEVICE_STATE, scope)
        val settings = DataStoreSettingsRepository(settingsStore)
        val device = DataStoreDeviceStateRepository(deviceStore)

        t.seedExportFixture()
        t.stats.increment(StatCounter.STUCK_USES)
        settings.update { it.copy(onboardingCompleted = true, aiPreference = AiPreference.OFF) }
        device.incrementSessionCount()
        val plus = Entitlement(plus = true, purchasedAt = 5, lastVerifiedAt = 6, pending = false)
        device.update { it.copy(entitlement = plus, notificationsAsked = true, aiGuards = AiGuards(localCrashCount = 1)) }
        FileSystem.SYSTEM.createDirectories(paths.exportCacheDir.toPath())
        FileSystem.SYSTEM.write(paths.exportCacheDir.toPath() / "old.json") { writeUtf8("{}") }

        HopcrumbDataEraser(t.db, settingsStore, deviceStore, paths, Dispatchers.Default).deleteAll()

        assertTrue(t.tasks.observeTasks().first().isEmpty())
        assertTrue(t.dumps.observeAll().first().isEmpty())
        assertEquals(t.templates.observeAll().first().size, app.hopcrumb.data.templates.BuiltInTemplates.all.size)
        assertEquals(0, t.stats.observe().first().stuckUses)
        assertEquals(0, t.db.localStatsDao().get()?.tasksCreated ?: 0)
        assertEquals(Settings(), settings.settings.first())
        assertEquals(1, settingsStore.data.first()[DataStoreFiles.settingsVersionKey])
        // Plus purchase cache, model record and crash guards describe the device and stay; the rest resets.
        assertEquals(DeviceState(entitlement = plus, aiGuards = AiGuards(localCrashCount = 1)), device.state.first())
        assertFalse(FileSystem.SYSTEM.exists(paths.exportCacheDir.toPath()))

        // Still usable afterwards.
        t.tasks.upsertTask(task("new"))
        settings.update { it.copy(haptics = false) }
        assertEquals(1, t.tasks.observeTasks().first().size)
        assertEquals(false, settings.settings.first().haptics)
    }
}
