package app.hopcrumb.platform

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import android.os.Process
import android.os.StatFs
import androidx.core.content.getSystemService
import app.hopcrumb.core.domain.port.DeviceInfo
import java.util.Locale

/** Plan §8.8 (RAM gate of §6.3.2). */
class AndroidDeviceInfo(context: Context) : DeviceInfo {
    private val context = context.applicationContext
    private val activityManager: ActivityManager = requireNotNull(context.getSystemService())

    override val totalRamBytes: Long by lazy {
        val info = memoryInfo()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE && info.advertisedMem > 0) info.advertisedMem else info.totalMem
    }

    override fun availableRamBytes(): Long = memoryInfo().let { if (it.lowMemory) 0L else it.availMem }

    override val isLowRamDevice: Boolean by lazy { activityManager.isLowRamDevice }

    override val isArm64: Boolean by lazy { Process.is64Bit() && "arm64-v8a" in Build.SUPPORTED_64_BIT_ABIS }

    override fun freeStorageBytes(): Long = StatFs(context.filesDir.absolutePath).availableBytes

    override val countryCode: String get() = Locale.getDefault().country

    override val osVersion: String = "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})"

    private fun memoryInfo() = ActivityManager.MemoryInfo().also(activityManager::getMemoryInfo)
}
