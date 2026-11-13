package app.hopcrumb.platform

import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.ObjCObjectVar
import kotlinx.cinterop.alloc
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.value
import platform.Foundation.NSNumber
import platform.Foundation.NSURL
import platform.Foundation.NSURLIsExcludedFromBackupKey
import platform.Foundation.numberWithBool

/** `NSURLIsExcludedFromBackupKey` on a file or folder (a folder's contents are excluded with it), plan §8.5. */
@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
object BackupExclusion {
    /** Returns false when the item does not exist or the flag could not be set. */
    fun exclude(path: String): Boolean =
        NSURL.fileURLWithPath(path).setResourceValue(NSNumber.numberWithBool(true), forKey = NSURLIsExcludedFromBackupKey, error = null)

    fun isExcluded(path: String): Boolean = memScoped {
        val value = alloc<ObjCObjectVar<Any?>>()
        val ok = NSURL.fileURLWithPath(path).getResourceValue(value.ptr, forKey = NSURLIsExcludedFromBackupKey, error = null)
        ok && (value.value as? NSNumber)?.boolValue == true
    }
}
