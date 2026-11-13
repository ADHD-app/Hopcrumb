package app.hopcrumb.platform

import app.hopcrumb.core.domain.port.NotificationPermission
import platform.Foundation.NSFileManager
import platform.Foundation.NSTemporaryDirectory
import platform.Foundation.NSUUID
import platform.UserNotifications.UNAuthorizationStatusAuthorized
import platform.UserNotifications.UNAuthorizationStatusDenied
import platform.UserNotifications.UNAuthorizationStatusEphemeral
import platform.UserNotifications.UNAuthorizationStatusNotDetermined
import platform.UserNotifications.UNAuthorizationStatusProvisional
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)
class IosPlatformTest {
    private val root = NSTemporaryDirectory() + "hopcrumb-test-" + NSUUID().UUIDString

    @AfterTest
    fun cleanUp() {
        NSFileManager.defaultManager.removeItemAtPath(root, error = null)
    }

    @Test
    fun appPathsExcludeDatabaseSettingsAndModelsFromBackup() {
        val paths = IosAppPaths(root)
        assertEquals("$root/db/hopcrumb.db", paths.databasePath)
        assertEquals(listOf("$root/db", "$root/datastore", "$root/models"), paths.backupExcludedDirs)
        paths.backupExcludedDirs.forEach { assertTrue(BackupExclusion.isExcluded(it), it) }
        assertTrue(paths.settingsDir.startsWith("$root/datastore/"))
        assertTrue(paths.deviceStateDir.startsWith("$root/datastore/"))
        // The export cache is temporary and is not flagged.
        assertFalse(BackupExclusion.isExcluded(paths.exportCacheDir))
    }

    @Test
    fun backupExclusionOnMissingPathFails() {
        assertFalse(BackupExclusion.exclude("$root/does-not-exist"))
        assertFalse(BackupExclusion.isExcluded("$root/does-not-exist"))
    }

    @Test
    fun deviceInfoIsSane() {
        val info = IosDeviceInfo()
        assertTrue(info.totalRamBytes > 1L shl 30, "total ${info.totalRamBytes}")
        assertTrue(info.availableRamBytes() > 0)
        assertTrue(info.availableRamBytes() <= info.totalRamBytes)
        assertTrue(info.freeStorageBytes() > 0)
        assertTrue(info.isArm64)
        assertFalse(info.isLowRamDevice)
        assertTrue(info.osVersion.startsWith("iOS "), info.osVersion)
    }

    /** Building the module fails at runtime when a definition's type is a Kotlin subclass of an Objective-C class. */
    @Test
    fun platformModuleDefinitionsBuild() {
        kotlin.test.assertNotNull(platformModule)
    }

    @Test
    fun authorizationStatusMapping() {
        assertEquals(NotificationPermission.NOT_ASKED, iosNotificationPermission(UNAuthorizationStatusNotDetermined))
        assertEquals(NotificationPermission.DENIED, iosNotificationPermission(UNAuthorizationStatusDenied))
        assertEquals(NotificationPermission.GRANTED, iosNotificationPermission(UNAuthorizationStatusAuthorized))
        assertEquals(NotificationPermission.GRANTED, iosNotificationPermission(UNAuthorizationStatusProvisional))
        assertEquals(NotificationPermission.GRANTED, iosNotificationPermission(UNAuthorizationStatusEphemeral))
    }
}
