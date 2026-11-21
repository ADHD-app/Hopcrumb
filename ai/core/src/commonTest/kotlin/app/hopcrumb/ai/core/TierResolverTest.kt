package app.hopcrumb.ai.core

import app.hopcrumb.core.domain.model.AiGuards
import app.hopcrumb.core.domain.model.AiPreference
import app.hopcrumb.core.domain.model.AiTier
import app.hopcrumb.core.domain.model.LocalModelStatus
import app.hopcrumb.core.domain.model.PlatformAiStatus
import app.hopcrumb.core.domain.model.Settings
import app.hopcrumb.core.domain.port.NotEligibleReason
import app.hopcrumb.core.testing.FakeAiProvider
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Tier resolution truth table (plan §6.3.4), availability mapping (§6.3.1), allow-list (§6.3.3), RAM gate (§6.3.2, D-19). */
class TierResolverTest {
    private val platformOk = FakeAiProvider.available(AiTier.PLATFORM)
    private val localOk = FakeAiProvider.available(AiTier.LOCAL)

    @Test
    fun truthTable() {
        val resolver = TierResolver(localTierEnabled = true)
        // pref × platform usable × local usable → tier
        val table = listOf(
            Triple(AiPreference.AUTO, true to true, AiTier.PLATFORM),
            Triple(AiPreference.AUTO, true to false, AiTier.PLATFORM),
            Triple(AiPreference.AUTO, false to true, AiTier.LOCAL),
            Triple(AiPreference.AUTO, false to false, AiTier.NONE),
            Triple(AiPreference.PLATFORM, true to true, AiTier.PLATFORM),
            Triple(AiPreference.PLATFORM, true to false, AiTier.PLATFORM),
            Triple(AiPreference.PLATFORM, false to true, AiTier.NONE),
            Triple(AiPreference.PLATFORM, false to false, AiTier.NONE),
            Triple(AiPreference.LOCAL, true to true, AiTier.LOCAL),
            Triple(AiPreference.LOCAL, true to false, AiTier.NONE),
            Triple(AiPreference.LOCAL, false to true, AiTier.LOCAL),
            Triple(AiPreference.LOCAL, false to false, AiTier.NONE),
            Triple(AiPreference.OFF, true to true, AiTier.NONE),
            Triple(AiPreference.OFF, true to false, AiTier.NONE),
            Triple(AiPreference.OFF, false to true, AiTier.NONE),
            Triple(AiPreference.OFF, false to false, AiTier.NONE),
        )
        table.forEach { (pref, usable, expected) ->
            val platform = if (usable.first) platformOk else platformOk.copy(status = PlatformAiStatus.UNSUPPORTED)
            val local = if (usable.second) localOk else localOk.copy(status = PlatformAiStatus.UNSUPPORTED)
            assertEquals(expected, resolver.resolve(pref, platform, local, TierGuards(), now = 0), "$pref $usable")
        }
    }

    @Test
    fun platformNeedsAvailableAllowListedAndNoQuotaPause() {
        val r = TierResolver(localTierEnabled = true)
        PlatformAiStatus.entries.filter { it != PlatformAiStatus.AVAILABLE }.forEach { status ->
            assertEquals(AiTier.NONE, r.resolve(AiPreference.AUTO, platformOk.copy(status = status), null, TierGuards(), 0), "$status")
        }
        assertEquals(AiTier.NONE, r.resolve(AiPreference.AUTO, platformOk.copy(allowListed = false), null, TierGuards(), 0))
        val paused = TierGuards(platformQuotaBlockedUntil = 1_000)
        assertEquals(AiTier.NONE, r.resolve(AiPreference.AUTO, platformOk, null, paused, now = 999))
        assertEquals(AiTier.PLATFORM, r.resolve(AiPreference.AUTO, platformOk, null, paused, now = 1_000))
        assertEquals(AiTier.LOCAL, r.resolve(AiPreference.AUTO, platformOk, localOk, paused, now = 0))
        assertEquals(AiTier.NONE, r.resolve(AiPreference.AUTO, null, null, TierGuards(), 0))
    }

    @Test
    fun localNeedsTheTierBuiltTheModelInstalledAndNoCrashGuard() {
        assertEquals(AiTier.NONE, TierResolver(localTierEnabled = false).resolve(AiPreference.AUTO, null, localOk, TierGuards(), 0))
        val r = TierResolver(localTierEnabled = true)
        assertEquals(AiTier.NONE, r.resolve(AiPreference.AUTO, null, localOk, TierGuards(localDisabledByGuard = true), 0))
        assertEquals(AiTier.LOCAL, r.resolve(AiPreference.AUTO, null, localOk, TierGuards(), 0))
    }

    @Test
    fun availabilityMapping() {
        assertEquals(PlatformAiStatus.AVAILABLE, PlatformStatusMapping.fromAndroid("AVAILABLE"))
        assertEquals(PlatformAiStatus.NEEDS_SETUP, PlatformStatusMapping.fromAndroid("DOWNLOADABLE"))
        assertEquals(PlatformAiStatus.SETTING_UP, PlatformStatusMapping.fromAndroid("DOWNLOADING"))
        assertEquals(PlatformAiStatus.UNSUPPORTED, PlatformStatusMapping.fromAndroid("UNAVAILABLE"))
        assertEquals(PlatformAiStatus.UNKNOWN, PlatformStatusMapping.fromAndroid(null))
        assertEquals(PlatformAiStatus.UNKNOWN, PlatformStatusMapping.fromAndroid("SOMETHING_NEW"))

        assertEquals(PlatformAiStatus.AVAILABLE, PlatformStatusMapping.fromIos("available"))
        assertEquals(PlatformAiStatus.NEEDS_SETUP, PlatformStatusMapping.fromIos("appleIntelligenceNotEnabled"))
        assertEquals(PlatformAiStatus.SETTING_UP, PlatformStatusMapping.fromIos("modelNotReady"))
        assertEquals(PlatformAiStatus.UNSUPPORTED, PlatformStatusMapping.fromIos("deviceNotEligible"))
        assertEquals(PlatformAiStatus.UNSUPPORTED, PlatformStatusMapping.fromIos("unsupportedLocale"))
        assertEquals(PlatformAiStatus.UNKNOWN, PlatformStatusMapping.fromIos("unknown"))
        assertEquals(PlatformAiStatus.UNKNOWN, PlatformStatusMapping.fromIos(null))

        LocalModelStatus.entries.forEach { s ->
            val expected = if (s == LocalModelStatus.INSTALLED) PlatformAiStatus.AVAILABLE else PlatformAiStatus.UNSUPPORTED
            assertEquals(expected, PlatformStatusMapping.fromLocal(s), "$s")
        }
    }

    @Test
    fun allowList() {
        assertFalse(ModelAllowList.CURRENT.isAndroidModelAllowed("nano-v3"), "nothing has passed the gate yet")
        assertFalse(ModelAllowList.CURRENT.isIosVersionAllowed("26.4"))
        val list = ModelAllowList(setOf("nano-v3"), listOf(ModelAllowList.IOS_26_4_AND_LATER, ModelAllowList.IOS_27))
        assertTrue(list.isAndroidModelAllowed("nano-v3-2025-11"))
        assertFalse(list.isAndroidModelAllowed("nano-v2"))
        assertFalse(list.isAndroidModelAllowed(null))
        assertFalse(list.isIosVersionAllowed("26.3"), "AFM 2 is never listed")
        assertTrue(list.isIosVersionAllowed("26.4"))
        assertTrue(list.isIosVersionAllowed("26.10.1"))
        assertTrue(list.isIosVersionAllowed("27"))
        assertTrue(list.isIosVersionAllowed("27.2"))
        assertFalse(list.isIosVersionAllowed("28.0"), "iOS 28+ stays off until a release adds it")
        assertFalse(list.isIosVersionAllowed("garbage"))
    }

    @Test
    fun ramGateClasses() {
        val gib = LocalTierGate.GIB
        fun e(ram: Double, lowRam: Boolean = false, arm64: Boolean = true, enabled: Boolean = true) =
            LocalTierGate.eligibility(TestDeviceInfo(totalRamBytes = (ram * gib).toLong(), isLowRamDevice = lowRam, isArm64 = arm64), enabled)

        assertEquals(LocalEligibility.Eligible(LocalModelRole.PRIMARY, LocalModelRole.LOW_RAM), e(5.5)) // "6 GB" phone
        assertEquals(LocalEligibility.Eligible(LocalModelRole.PRIMARY, LocalModelRole.LOW_RAM), e(5.2))
        assertEquals(LocalEligibility.Eligible(LocalModelRole.LOW_RAM, null), e(5.19))
        assertEquals(LocalEligibility.Eligible(LocalModelRole.LOW_RAM, null), e(3.6)) // "4 GB" phone
        assertEquals(LocalEligibility.Eligible(LocalModelRole.LOW_RAM, null), e(3.4))
        assertEquals(LocalEligibility.NotEligible(NotEligibleReason.LOW_RAM), e(3.39))
        assertEquals(LocalEligibility.NotEligible(NotEligibleReason.LOW_RAM_DEVICE), e(8.0, lowRam = true))
        assertEquals(LocalEligibility.NotEligible(NotEligibleReason.NOT_ARM64), e(8.0, arm64 = false))
        assertEquals(LocalEligibility.NotEligible(NotEligibleReason.TIER_NOT_BUILT), e(8.0, enabled = false))
    }

    @Test
    fun downloadAndLoadPreconditions() {
        val size = 731L * 1_000_000
        val device = TestDeviceInfo(freeStorage = size + LocalTierGate.GIB, availableRam = size + 400 * LocalTierGate.MIB)
        assertTrue(LocalTierGate.canDownload(device, size))
        assertTrue(LocalTierGate.canLoad(device, size))
        assertFalse(LocalTierGate.canLoad(device, size, systemLowMemory = true))
        device.freeStorage -= 1
        device.availableRam -= 1
        assertFalse(LocalTierGate.canDownload(device, size))
        assertFalse(LocalTierGate.canLoad(device, size))
    }
}

class AiGuardStoreTest {
    @Test
    fun inFlightAtStartCountsACrashAndTwoCrashesSwitchLocalOff() = runTest {
        val storage = InMemoryAiGuardStorage(AiGuards(generationInFlight = true))
        AiGuardStore(storage).load()
        assertEquals(AiGuards(generationInFlight = false, localCrashCount = 1), storage.current)

        storage.update { it.copy(generationInFlight = true) }
        val store = AiGuardStore(storage)
        store.load()
        assertEquals(2, storage.current.localCrashCount)
        assertTrue(storage.current.localDisabledByGuard)
        assertTrue(store.guards.value.localDisabledByGuard)

        store.resetLocalGuard() // "Turn it back on"
        assertEquals(AiGuards(), storage.current)
    }

    @Test
    fun generationFlagIsWrittenBeforeAndClearedAfterAndSuccessResetsTheCount() = runTest {
        val storage = InMemoryAiGuardStorage(AiGuards(localCrashCount = 1))
        val store = AiGuardStore(storage)
        store.beginLocalGeneration()
        assertTrue(storage.current.generationInFlight)
        store.endLocalGeneration(success = false)
        assertEquals(AiGuards(localCrashCount = 1), storage.current)
        store.beginLocalGeneration()
        store.endLocalGeneration(success = true)
        assertEquals(AiGuards(), storage.current)
    }

    @Test
    fun quotaPauseIsPersistedAndNeverShortened() = runTest {
        val storage = InMemoryAiGuardStorage()
        val store = AiGuardStore(storage)
        store.blockPlatformUntil(5_000)
        store.blockPlatformUntil(1_000)
        assertEquals(5_000, storage.current.platformQuotaBlockedUntil)
        val restarted = AiGuardStore(storage)
        restarted.load()
        assertEquals(5_000, restarted.guards.value.platformQuotaBlockedUntil)
    }

    @Test
    fun storageFailureKeepsTheGuardInMemory() = runTest {
        val broken = object : AiGuardStorage {
            override suspend fun read(): AiGuards = error("disk")
            override suspend fun update(transform: (AiGuards) -> AiGuards) = error("disk")
        }
        val store = AiGuardStore(broken)
        store.blockPlatformUntil(9_000)
        assertEquals(9_000, store.guards.value.platformQuotaBlockedUntil)
    }
}

class DefaultAiStatusRepositoryTest {
    @Test
    fun noProvidersResolvesNone() = runTest {
        val repo = DefaultAiStatusRepository(emptyList(), TierResolver(true), AiGuardStore(), virtualClock(), InMemorySettings())
        repo.refresh()
        assertEquals(AiTier.NONE, repo.activeTier.value)
        assertEquals(PlatformAiStatus.UNKNOWN, repo.modelState.value.platform)
    }

    @Test
    fun publishesStatusAndTierAndFollowsThePreference() = runTest {
        val platform = FakeAiProvider(AiTier.PLATFORM)
        val local = FakeAiProvider(AiTier.LOCAL)
        val settings = InMemorySettings()
        val repo = DefaultAiStatusRepository(listOf(platform, local), TierResolver(true), AiGuardStore(), virtualClock(), settings)
        repo.refresh()
        assertEquals(AiTier.PLATFORM, repo.activeTier.value)
        assertEquals(PlatformAiStatus.AVAILABLE, repo.modelState.value.platform)
        assertEquals("fake-platform", repo.modelState.value.platformModelName)
        assertEquals(LocalModelStatus.INSTALLED, repo.modelState.value.local.status)

        settings.update { it.copy(aiPreference = AiPreference.LOCAL) }
        repo.refresh()
        assertEquals(AiTier.LOCAL, repo.activeTier.value)

        settings.update { it.copy(aiPreference = AiPreference.OFF) }
        repo.refresh()
        assertEquals(AiTier.NONE, repo.activeTier.value)
    }

    @Test
    fun aThrowingCapabilityIsUnknownNotACrash() = runTest {
        val bad = object : AiProvider {
            override val tier = AiTier.PLATFORM
            override suspend fun capability(): AiCapability = error("AICore not ready")
        }
        val repo = DefaultAiStatusRepository(listOf(bad), TierResolver(true), AiGuardStore(), virtualClock(), InMemorySettings(Settings()))
        repo.refresh()
        assertEquals(PlatformAiStatus.UNKNOWN, repo.modelState.value.platform)
        assertEquals(AiTier.NONE, repo.activeTier.value)
    }

    @Test
    fun aPlatformCheckThatNeverAnswers_isUnknownAndLocalStillServes() = runTest {
        val hanging = object : AiProvider {
            override val tier = AiTier.PLATFORM
            override suspend fun capability(): AiCapability = awaitCancellation()
        }
        val local = FakeAiProvider(AiTier.LOCAL)
        val repo = DefaultAiStatusRepository(listOf(hanging, local), TierResolver(true), AiGuardStore(), virtualClock(), InMemorySettings())
        repo.refresh()
        assertEquals(PlatformAiStatus.UNKNOWN, repo.modelState.value.platform)
        assertEquals(AiTier.LOCAL, repo.activeTier.value)
    }

    @Test
    fun setUpDelegatesToThePlatformProvider() = runTest {
        val platform = FakeAiProvider(AiTier.PLATFORM).apply { setUpProgress = listOf(10, 100) }
        val repo = DefaultAiStatusRepository(listOf(platform), TierResolver(true), AiGuardStore(), virtualClock())
        val progress = mutableListOf<Int>()
        repo.setUpPlatformModel().collect { progress += it }
        assertEquals(listOf(10, 100), progress)
    }
}
