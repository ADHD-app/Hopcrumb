package app.hopcrumb.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import app.hopcrumb.core.domain.port.AppPaths
import app.hopcrumb.core.domain.port.DataEraser
import app.hopcrumb.data.datastore.DataStoreFiles
import app.hopcrumb.data.datastore.DeviceState
import app.hopcrumb.data.datastore.toDeviceState
import app.hopcrumb.data.datastore.write
import app.hopcrumb.data.db.AppDatabase
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import okio.FileSystem
import okio.Path.Companion.toPath

/**
 * "Delete all my data" (AC-F11-5): empties every table, resets the settings file to defaults, resets the device-state
 * file except the Plus purchase cache, the downloaded-model record and the AI crash guards (they describe this device,
 * not the user's data, and the model file itself is kept), and removes old export files.
 * The database and DataStores stay open and valid (no file is deleted under a live instance), so the app keeps
 * running and shows the first-run state.
 */
internal class HopcrumbDataEraser(
    private val db: AppDatabase,
    private val settingsStore: DataStore<Preferences>,
    private val deviceStateStore: DataStore<Preferences>,
    private val appPaths: AppPaths,
    private val io: CoroutineDispatcher,
    private val fileSystem: FileSystem = systemFileSystem,
) : DataEraser {
    override suspend fun deleteAll() {
        db.clearAllTables()
        settingsStore.edit {
            it.clear()
            it[DataStoreFiles.settingsVersionKey] = DataStoreFiles.SETTINGS_VERSION
        }
        deviceStateStore.edit { prefs ->
            val kept = prefs.toDeviceState()
            prefs.clear()
            prefs.write(DeviceState(entitlement = kept.entitlement, localModel = kept.localModel, aiGuards = kept.aiGuards))
        }
        withContext(io) { fileSystem.deleteRecursively(appPaths.exportCacheDir.toPath(), mustExist = false) }
    }
}
