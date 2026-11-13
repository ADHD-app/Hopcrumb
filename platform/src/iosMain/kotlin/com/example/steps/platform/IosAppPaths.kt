package com.example.steps.platform

import com.example.steps.core.domain.port.AppPaths
import kotlinx.cinterop.ExperimentalForeignApi
import platform.Foundation.NSApplicationSupportDirectory
import platform.Foundation.NSCachesDirectory
import platform.Foundation.NSFileManager
import platform.Foundation.NSSearchPathDirectory
import platform.Foundation.NSURL
import platform.Foundation.NSUserDomainMask

/**
 * Everything lives under Application Support (plan §8.5). The :platform agent adds NSURLIsExcludedFromBackupKey
 * on the database, settings and models folders (OD-18).
 */
@OptIn(ExperimentalForeignApi::class)
class IosAppPaths : AppPaths {
    private val support: String = directory(NSApplicationSupportDirectory)
    private val caches: String = directory(NSCachesDirectory)

    override val databasePath: String = "${ensure("$support/db")}/steps.db"
    override val settingsDir: String = ensure("$support/datastore/settings")
    override val deviceStateDir: String = ensure("$support/datastore/device")
    override val modelsDir: String = ensure("$support/models")
    override val exportCacheDir: String = ensure("$caches/export")

    private fun directory(kind: NSSearchPathDirectory): String {
        val url: NSURL? = NSFileManager.defaultManager.URLForDirectory(kind, NSUserDomainMask, null, true, null)
        return requireNotNull(url?.path) { "No directory for $kind" }
    }

    private fun ensure(path: String): String {
        NSFileManager.defaultManager.createDirectoryAtPath(path, withIntermediateDirectories = true, attributes = null, error = null)
        return path
    }
}
