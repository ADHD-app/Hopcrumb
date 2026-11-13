package app.hopcrumb.ai.core

import app.hopcrumb.core.domain.model.AiPreference
import app.hopcrumb.core.domain.model.AiTier
import app.hopcrumb.core.domain.model.EpochMs
import app.hopcrumb.core.domain.model.LocalModelStatus
import app.hopcrumb.core.domain.model.PlatformAiStatus
import app.hopcrumb.core.domain.port.DeviceInfo
import app.hopcrumb.core.domain.port.NotEligibleReason

/** Tier resolution of plan §6.3.4. Run at app start, on resume and before every AI request. */
class TierResolver(private val localTierEnabled: Boolean) {

    fun resolve(
        pref: AiPreference,
        platform: AiCapability?,
        local: AiCapability?,
        guards: TierGuards,
        now: EpochMs,
    ): AiTier {
        if (pref == AiPreference.OFF) return AiTier.NONE
        if (isPlatformUsable(platform, guards, now) && pref in PLATFORM_PREFS) return AiTier.PLATFORM
        if (isLocalUsable(local, guards) && pref in LOCAL_PREFS) return AiTier.LOCAL
        return AiTier.NONE
    }

    /** `status == AVAILABLE and allowListed and now >= platformQuotaBlockedUntil`. */
    fun isPlatformUsable(platform: AiCapability?, guards: TierGuards, now: EpochMs): Boolean =
        platform != null &&
            platform.status == PlatformAiStatus.AVAILABLE &&
            platform.allowListed &&
            now >= guards.platformQuotaBlockedUntil

    /** `localTierEnabled and model INSTALLED (capability AVAILABLE) and not localDisabledByGuard`. */
    fun isLocalUsable(local: AiCapability?, guards: TierGuards): Boolean =
        localTierEnabled &&
            local != null &&
            local.status == PlatformAiStatus.AVAILABLE &&
            !guards.localDisabledByGuard

    private companion object {
        val PLATFORM_PREFS = setOf(AiPreference.AUTO, AiPreference.PLATFORM)
        val LOCAL_PREFS = setOf(AiPreference.AUTO, AiPreference.LOCAL)
    }
}

/** Availability mapping of plan §6.3.1, shared by the provider modules so the table lives in one tested place. */
object PlatformStatusMapping {

    /**
     * Android ML Kit `FeatureStatus`, by constant name (`AVAILABLE`, `DOWNLOADABLE`, `DOWNLOADING`, `UNAVAILABLE`).
     * Null (exception from `checkStatus()`, or the module left out of the build) → UNKNOWN. UNSUPPORTED may be
     * transient: never persist it; re-check on every launch and resume.
     */
    fun fromAndroid(featureStatusName: String?): PlatformAiStatus = when (featureStatusName?.uppercase()) {
        "AVAILABLE" -> PlatformAiStatus.AVAILABLE
        "DOWNLOADABLE" -> PlatformAiStatus.NEEDS_SETUP
        "DOWNLOADING" -> PlatformAiStatus.SETTING_UP
        "UNAVAILABLE" -> PlatformAiStatus.UNSUPPORTED
        else -> PlatformAiStatus.UNKNOWN
    }

    /** iOS bridge status string from `statusJson()`; a nil bridge → null → UNKNOWN. */
    fun fromIos(status: String?): PlatformAiStatus = when (status) {
        "available" -> PlatformAiStatus.AVAILABLE
        "appleIntelligenceNotEnabled" -> PlatformAiStatus.NEEDS_SETUP
        "modelNotReady" -> PlatformAiStatus.SETTING_UP
        "deviceNotEligible", "unsupportedLocale" -> PlatformAiStatus.UNSUPPORTED
        else -> PlatformAiStatus.UNKNOWN
    }

    /** LOCAL maps INSTALLED → AVAILABLE, everything else → UNSUPPORTED. */
    fun fromLocal(status: LocalModelStatus): PlatformAiStatus =
        if (status == LocalModelStatus.INSTALLED) PlatformAiStatus.AVAILABLE else PlatformAiStatus.UNSUPPORTED
}

/** An inclusive range of iOS versions "major.minor" (minor `null` = any minor). */
data class OsVersionRange(val major: Int, val minMinor: Int = 0, val maxMinor: Int? = null) {
    fun contains(version: String): Boolean {
        val parts = version.trim().split('.')
        val maj = parts.getOrNull(0)?.toIntOrNull() ?: return false
        val min = parts.getOrNull(1)?.toIntOrNull() ?: 0
        return maj == major && min >= minMinor && (maxMinor == null || min <= maxMinor)
    }
}

/**
 * Allow-list of evaluated PLATFORM model versions (plan §6.3.3, D-25). A version is added only after it passes the
 * ship gate of §6.9 on a real device; a model that is AVAILABLE but not listed shows "Built-in AI: not yet supported in
 * this version" and the user gets LOCAL or NONE.
 */
data class ModelAllowList(
    /** Prefixes matched against ML Kit `GenerativeModel.getBaseModelName()` (recorded in S2). */
    val androidModelPrefixes: Set<String>,
    /** iOS: OS version ranges, because the iOS 26 SDK cannot read the model variant. */
    val iosVersionRanges: List<OsVersionRange>,
) {
    fun isAndroidModelAllowed(baseModelName: String?): Boolean =
        baseModelName != null && androidModelPrefixes.any { baseModelName.startsWith(it) }

    fun isIosVersionAllowed(osVersion: String?): Boolean =
        osVersion != null && iosVersionRanges.any { it.contains(osVersion) }

    companion object {
        /** iOS 26.4–26.x (AFM 2.1): list once I2 passes the gate. 26.0–26.3 (AFM 2) is never listed. */
        val IOS_26_4_AND_LATER = OsVersionRange(major = 26, minMinor = 4)

        /** iOS 27.x (AFM 3): list once I1 passes the gate. iOS 28+ stays off until a release adds it. */
        val IOS_27 = OsVersionRange(major = 27)

        /**
         * The shipped list. Empty until S2 / S3 / S6 record passing versions: no PLATFORM model has passed the gate
         * yet, so PLATFORM resolves to "not yet supported" everywhere.
         */
        val CURRENT = ModelAllowList(androidModelPrefixes = emptySet(), iosVersionRanges = emptyList())
    }
}

/** Which manifest entry a device class gets (plan §6.7 `Role`). */
enum class LocalModelRole { PRIMARY, LOW_RAM }

/** Plan §6.3.2 `eligibility(device)`. */
sealed interface LocalEligibility {
    data class NotEligible(val reason: NotEligibleReason) : LocalEligibility
    data class Eligible(val recommended: LocalModelRole, val smallerOption: LocalModelRole?) : LocalEligibility
}

/**
 * LOCAL eligibility and the RAM gate of plan §6.3.2 / D-19 (GiB = 2^30 bytes): below 3.4 GiB or `isLowRamDevice` → no
 * LOCAL; 3.4–5.2 GiB → the low-RAM model only; ≥ 5.2 GiB → the primary model with the low-RAM one as the smaller option.
 * Used by `:ai:provider-local` (`ModelManager.eligibility()`, download and load preconditions).
 */
object LocalTierGate {
    const val GIB: Long = 1L shl 30
    const val MIB: Long = 1L shl 20
    val MIN_TOTAL_RAM: Long = (3.4 * GIB).toLong()
    val PRIMARY_TOTAL_RAM: Long = (5.2 * GIB).toLong()

    /** Free storage needed on top of the file (plan §6.3.2: size + 1 GiB). */
    const val DOWNLOAD_HEADROOM: Long = GIB

    /** Available RAM needed on top of the file at every load (size + 400 MiB). */
    const val LOAD_HEADROOM: Long = 400 * MIB

    fun eligibility(device: DeviceInfo, localTierEnabled: Boolean): LocalEligibility {
        return when {
            !localTierEnabled -> LocalEligibility.NotEligible(NotEligibleReason.TIER_NOT_BUILT)
            !device.isArm64 -> LocalEligibility.NotEligible(NotEligibleReason.NOT_ARM64)
            device.isLowRamDevice -> LocalEligibility.NotEligible(NotEligibleReason.LOW_RAM_DEVICE)
            device.totalRamBytes < MIN_TOTAL_RAM -> LocalEligibility.NotEligible(NotEligibleReason.LOW_RAM)
            device.totalRamBytes >= PRIMARY_TOTAL_RAM ->
                LocalEligibility.Eligible(recommended = LocalModelRole.PRIMARY, smallerOption = LocalModelRole.LOW_RAM)
            else -> LocalEligibility.Eligible(recommended = LocalModelRole.LOW_RAM, smallerOption = null)
        }
    }

    /** Download precondition: `freeStorage >= sizeBytes + 1 GiB`, else `ModelFailure.NO_SPACE`. */
    fun canDownload(device: DeviceInfo, sizeBytes: Long): Boolean = device.freeStorageBytes() >= sizeBytes + DOWNLOAD_HEADROOM

    /**
     * Load precondition, checked before every load: `availableRam >= sizeBytes + 400 MiB` and not system-low-memory.
     * When false the request fails with UNAVAILABLE (next link in the chain); the model stays installed.
     */
    fun canLoad(device: DeviceInfo, sizeBytes: Long, systemLowMemory: Boolean = false): Boolean =
        !systemLowMemory && device.availableRamBytes() >= sizeBytes + LOAD_HEADROOM
}
