package app.hopcrumb.platform

import app.hopcrumb.core.domain.port.AppPaths
import kotlinx.cinterop.ExperimentalForeignApi
import platform.Foundation.NSApplicationSupportDirectory
import platform.Foundation.NSCachesDirectory
import platform.Foundation.NSFileManager
import platform.Foundation.NSSearchPathDirectory
import platform.Foundation.NSURL
import platform.Foundation.NSUserDomainMask

/**
 * Everything lives under Application Support (plan §8.5). The database, DataStore (settings and device state) and
 * models folders carry `NSURLIsExcludedFromBackupKey`, so nothing reaches iCloud Backup (OD-18, decided). The flag is
 * re-applied on every launch (cheap and idempotent; it also covers folders restored from an older build).
 */
@OptIn(ExperimentalForeignApi::class)
class IosAppPaths(root: String? = null) : AppPaths {
    private val support: String = root ?: directory(NSApplicationSupportDirectory)
    private val caches: String = if (root != null) "$root/Caches" else directory(NSCachesDirectory)

    private val dbDir = ensure("$support/db")
    private val datastoreDir = ensure("$support/datastore")

    override val databasePath: String = "$dbDir/hopcrumb.db"
    override val settingsDir: String = ensure("$datastoreDir/settings")
    override val deviceStateDir: String = ensure("$datastoreDir/device")
    override val modelsDir: String = ensure("$support/models")
    override val exportCacheDir: String = ensure("$caches/export")

    /** The folders excluded from iCloud Backup. */
    val backupExcludedDirs: List<String> = listOf(dbDir, datastoreDir, modelsDir)

    init {
        backupExcludedDirs.forEach { BackupExclusion.exclude(it) }
    }

    private fun directory(kind: NSSearchPathDirectory): String {
        val url: NSURL? = NSFileManager.defaultManager.URLForDirectory(kind, NSUserDomainMask, null, true, null)
        return requireNotNull(url?.path) { "No directory for $kind" }
    }

    private fun ensure(path: String): String {
        NSFileManager.defaultManager.createDirectoryAtPath(path, withIntermediateDirectories = true, attributes = null, error = null)
        return path
    }
}
