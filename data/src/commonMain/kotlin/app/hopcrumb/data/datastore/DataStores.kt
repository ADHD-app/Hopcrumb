package app.hopcrumb.data.datastore

import androidx.datastore.core.DataMigration
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.intPreferencesKey
import kotlinx.coroutines.CoroutineScope
import app.hopcrumb.data.systemFileSystem
import okio.FileSystem
import okio.Path.Companion.toPath

/**
 * The two Preferences DataStore files (plan §5.3). They are separate because the settings may move to a new phone
 * (device-to-device transfer) and the device state must not.
 */
object DataStoreFiles {
    const val SETTINGS = "settings.preferences_pb"
    const val DEVICE_STATE = "device_state.preferences_pb"

    const val SETTINGS_VERSION = 1
    val settingsVersionKey = intPreferencesKey("settingsVersion")
}

/** Creates a Preferences DataStore at `dir/fileName` (Okio path); the directory is created when missing. */
fun createPreferencesDataStore(
    dir: String,
    fileName: String,
    scope: CoroutineScope,
    fileSystem: FileSystem = systemFileSystem,
    migrations: List<DataMigration<Preferences>> = emptyList(),
): DataStore<Preferences> {
    val directory = dir.toPath()
    return PreferenceDataStoreFactory.createWithPath(
        migrations = migrations,
        scope = scope,
        produceFile = {
            fileSystem.createDirectories(directory)
            directory / fileName
        },
    )
}

/** Stamps `settingsVersion = 1` into a settings file that has none (new install). Keys are only ever added. */
internal object SettingsVersionMigration : DataMigration<Preferences> {
    override suspend fun shouldMigrate(currentData: Preferences): Boolean =
        currentData[DataStoreFiles.settingsVersionKey] == null

    override suspend fun migrate(currentData: Preferences): Preferences =
        currentData.toMutablePreferences().apply { this[DataStoreFiles.settingsVersionKey] = DataStoreFiles.SETTINGS_VERSION }

    override suspend fun cleanUp() = Unit
}

