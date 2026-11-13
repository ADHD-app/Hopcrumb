package com.example.steps.platform

import android.content.Context
import com.example.steps.core.domain.port.AppPaths
import java.io.File

/** Plan §5.3 / D-21: settings in filesDir (device-transfer only), device state and models in noBackupFilesDir. */
class AndroidAppPaths(context: Context) : AppPaths {
    private val app = context.applicationContext
    override val databasePath: String = app.getDatabasePath(DATABASE_NAME).absolutePath
    override val settingsDir: String = File(app.filesDir, "datastore").absolutePath
    override val deviceStateDir: String = File(app.noBackupFilesDir, "datastore").absolutePath
    override val modelsDir: String = File(app.noBackupFilesDir, "models").absolutePath
    override val exportCacheDir: String = File(app.cacheDir, "export").absolutePath

    private companion object {
        const val DATABASE_NAME = "steps.db"
    }
}
