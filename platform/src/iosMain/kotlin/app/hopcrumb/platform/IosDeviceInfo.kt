package app.hopcrumb.platform

import app.hopcrumb.core.domain.port.DeviceInfo
import app.hopcrumb.platform.osproc.os_proc_available_memory
import kotlinx.cinterop.ExperimentalForeignApi
import platform.Foundation.NSFileManager
import platform.Foundation.NSFileSystemFreeSize
import platform.Foundation.NSHomeDirectory
import platform.Foundation.NSLocale
import platform.Foundation.NSLocaleCountryCode
import platform.Foundation.NSNumber
import platform.Foundation.NSProcessInfo
import platform.Foundation.NSURL
import platform.Foundation.NSURLVolumeAvailableCapacityForImportantUsageKey
import platform.Foundation.currentLocale

/**
 * Plan §8.8. Free space is a required-reason API (disk space): declared in `iosApp/iosApp/PrivacyInfo.xcprivacy`.
 * `os_proc_available_memory()` returns 0 where the process has no memory limit (the simulator); then the physical
 * memory is reported, since the LOCAL tier is device-only anyway (plan §12.7).
 */
@OptIn(ExperimentalForeignApi::class)
class IosDeviceInfo : DeviceInfo {
    override val totalRamBytes: Long = NSProcessInfo.processInfo.physicalMemory.toLong()

    override fun availableRamBytes(): Long {
        val available = os_proc_available_memory().toLong()
        return if (available > 0) available else totalRamBytes
    }

    override val isLowRamDevice: Boolean = false

    /** Every iPhone that runs iOS 26 is arm64, and so is the only simulator target (iosSimulatorArm64). */
    override val isArm64: Boolean = true

    override fun freeStorageBytes(): Long {
        val home = NSURL.fileURLWithPath(NSHomeDirectory())
        val important = home.resourceValuesForKeys(listOf(NSURLVolumeAvailableCapacityForImportantUsageKey), null)
            ?.get(NSURLVolumeAvailableCapacityForImportantUsageKey) as? NSNumber
        important?.longLongValue?.takeIf { it > 0 }?.let { return it }
        val attributes = NSFileManager.defaultManager.attributesOfFileSystemForPath(NSHomeDirectory(), null)
        return (attributes?.get(NSFileSystemFreeSize) as? NSNumber)?.longLongValue ?: 0L
    }

    override val countryCode: String get() = NSLocale.currentLocale.objectForKey(NSLocaleCountryCode) as? String ?: ""

    override val osVersion: String = NSProcessInfo.processInfo.operatingSystemVersionString.let { "iOS $it" }
}
