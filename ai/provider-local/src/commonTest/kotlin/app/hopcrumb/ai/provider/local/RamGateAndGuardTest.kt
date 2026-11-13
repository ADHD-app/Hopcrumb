package app.hopcrumb.ai.provider.local

import app.hopcrumb.ai.core.AiGuardStore
import app.hopcrumb.ai.core.AiProviderException
import app.hopcrumb.ai.core.InMemoryAiGuardStorage
import app.hopcrumb.core.domain.model.AiFailure
import app.hopcrumb.core.domain.model.AiGuards
import app.hopcrumb.core.domain.model.ModelFailure
import app.hopcrumb.core.domain.port.LocalModelOffer
import app.hopcrumb.core.domain.port.NotEligibleReason
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import okio.fakefilesystem.FakeFileSystem
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** RAM gate of plan §6.3.2 / D-19 through the real manifest, as the helper card (S2) sees it. */
class RamGateTest {

    private fun TestScope.offer(device: FakeDeviceInfo, localTierEnabled: Boolean = true): LocalModelOffer {
        val manifest = ModelManifest.CURRENT
        val fs = FakeFileSystem()
        val manager = DefaultModelManager(
            manifest, FakeModelDelivery(fs, TestModels.DIR), fs, device, localTierEnabled,
            backgroundScope, StandardTestDispatcher(testScheduler), { 0L },
        )
        val provider = LocalLlmProvider(FakeLocalLlmEngine(), manager, device, AiGuardStore(), backgroundScope)
        return DefaultLocalModelController(manager, provider, manifest, device).offer()
    }

    private fun notEligible(reason: NotEligibleReason) = LocalModelOffer.NotEligible(reason)

    @Test
    fun gateTable() = runTest {
        val primary = ModelManifest.LFM2_5_1_2B_INSTRUCT.id
        val small = ModelManifest.LFM2_5_350M.id
        data class Row(val device: FakeDeviceInfo, val expectedId: String?, val smaller: String?, val reason: NotEligibleReason?)
        val rows = listOf(
            Row(FakeDeviceInfo(isArm64 = false), null, null, NotEligibleReason.NOT_ARM64),
            Row(FakeDeviceInfo(isLowRamDevice = true), null, null, NotEligibleReason.LOW_RAM_DEVICE),
            Row(FakeDeviceInfo(totalRamBytes = (3.3 * GIB).toLong()), null, null, NotEligibleReason.LOW_RAM),
            // "4 GB" phone ≈ 3.5–3.8 GiB → low-RAM model only
            Row(FakeDeviceInfo(totalRamBytes = (3.5 * GIB).toLong()), small, null, null),
            Row(FakeDeviceInfo(totalRamBytes = (5.19 * GIB).toLong()), small, null, null),
            // "6 GB" phone ≈ 5.4–5.7 GiB → primary, low-RAM as the smaller option
            Row(FakeDeviceInfo(totalRamBytes = (5.2 * GIB).toLong()), primary, small, null),
            Row(FakeDeviceInfo(totalRamBytes = 12 * GIB), primary, small, null),
            // Space: primary needs 731 MB + 1 GiB; with ~1.5 GiB free only the small one fits
            Row(FakeDeviceInfo(totalRamBytes = 8 * GIB, freeStorage = (1.5 * GIB).toLong()), small, null, null),
            Row(FakeDeviceInfo(totalRamBytes = 8 * GIB, freeStorage = GIB), null, null, NotEligibleReason.NOT_ENOUGH_SPACE),
        )
        for ((i, row) in rows.withIndex()) {
            val o = offer(row.device)
            if (row.reason != null) {
                assertEquals(notEligible(row.reason), o, "row $i")
            } else {
                assertIs<LocalModelOffer.Offer>(o, "row $i")
                assertEquals(row.expectedId, o.modelId, "row $i")
                assertEquals(row.smaller, o.smallerOption?.modelId, "row $i")
            }
        }
        assertEquals(notEligible(NotEligibleReason.TIER_NOT_BUILT), offer(FakeDeviceInfo(), localTierEnabled = false))
    }

    @Test
    fun offerCarriesSizeSpaceAndLicence() = runTest {
        val o = offer(FakeDeviceInfo()) as LocalModelOffer.Offer
        val e = ModelManifest.LFM2_5_1_2B_INSTRUCT
        assertEquals(e.sizeBytes, o.sizeBytes)
        assertEquals(e.sizeBytes + GIB, o.freeBytesNeeded)
        assertEquals("LFM Open License v1.0", o.licenceName)
        assertTrue(o.licenceUrl.startsWith("https://huggingface.co/LiquidAI/"))
    }

    /** Load precondition: availableRam >= size + 400 MiB and not system-low-memory, checked before every load. */
    @Test
    fun loadPrecondition() = runTest {
        val entry = TestModels.PRIMARY // 19 bytes: the 400 MiB headroom dominates
        val cases = listOf(
            Triple(399 * MIB, false, false),
            Triple(401 * MIB, false, true),
            Triple(4 * GIB, true, false), // system low memory
        )
        for ((available, lowMemory, shouldLoad) in cases) {
            val engine = FakeLocalLlmEngine()
            val device = FakeDeviceInfo(availableRam = available)
            val p = LocalLlmProvider(
                engine, FakeModelManager(entry), device, AiGuardStore(), backgroundScope,
                memory = FakeMemoryPressure(lowMemory),
            )
            if (shouldLoad) {
                p.generate(breakdownSpec()).toList()
                assertEquals(1, engine.loads.size)
            } else {
                val e = assertFailsWith<AiProviderException> { p.generate(breakdownSpec()).toList() }
                assertEquals(AiFailure.UNAVAILABLE, e.failure)
                assertTrue(engine.loads.isEmpty())
            }
        }
    }
}

/** Crash-loop guard of plan §6.6.5 through AiGuardStore, as LocalLlmProvider uses it. */
class CrashLoopGuardTest {

    private fun TestScope.provider(storage: InMemoryAiGuardStorage, engine: FakeLocalLlmEngine = FakeLocalLlmEngine()) =
        LocalLlmProvider(engine, FakeModelManager(), FakeDeviceInfo(), AiGuardStore(storage), backgroundScope) to engine

    @Test
    fun secondCrashSwitchesLocalOff() = runTest {
        // The previous process died mid-generation for the second time.
        val storage = InMemoryAiGuardStorage(AiGuards(generationInFlight = true, localCrashCount = 1))
        val (p, engine) = provider(storage)
        val e = assertFailsWith<AiProviderException> { p.generate(breakdownSpec()).toList() }
        assertEquals(AiFailure.UNAVAILABLE, e.failure)
        assertTrue(storage.current.localDisabledByGuard)
        assertEquals(2, storage.current.localCrashCount)
        assertFalse(storage.current.generationInFlight)
        p.prewarm(breakdownSpec())
        assertTrue(engine.loads.isEmpty() && engine.requests.isEmpty())
    }

    @Test
    fun firstCrashIsCountedButLocalStaysOn() = runTest {
        val storage = InMemoryAiGuardStorage(AiGuards(generationInFlight = true, localCrashCount = 0))
        val (p, _) = provider(storage)
        p.generate(breakdownSpec()).toList()
        assertFalse(storage.current.localDisabledByGuard)
        assertEquals(0, storage.current.localCrashCount) // the successful generation reset it
    }

    @Test
    fun flagIsWrittenBeforeNativeWorkAndClearedAfter() = runTest {
        val storage = InMemoryAiGuardStorage(AiGuards(localCrashCount = 1))
        val (p, engine) = provider(storage)
        var inFlightDuringNative: Boolean? = null
        engine.onGenerate = { inFlightDuringNative = storage.current.generationInFlight }
        p.generate(breakdownSpec()).toList()
        assertEquals(true, inFlightDuringNative)
        assertFalse(storage.current.generationInFlight)
        assertEquals(0, storage.current.localCrashCount)
    }

    @Test
    fun failedLoadClearsFlagAndKeepsCount() = runTest {
        val storage = InMemoryAiGuardStorage(AiGuards(localCrashCount = 1))
        val engine = FakeLocalLlmEngine().apply { loadError = EngineException(ModelFailure.LOAD_FAILED, "bad file") }
        val (p, _) = provider(storage, engine)
        val e = assertFailsWith<AiProviderException> { p.generate(breakdownSpec()).toList() }
        assertEquals(AiFailure.UNAVAILABLE, e.failure)
        assertFalse(storage.current.generationInFlight)
        assertEquals(1, storage.current.localCrashCount)
    }

    @Test
    fun turnItBackOnReEnables() = runTest {
        val storage = InMemoryAiGuardStorage(AiGuards(generationInFlight = true, localCrashCount = 1))
        val guard = AiGuardStore(storage)
        val p = LocalLlmProvider(FakeLocalLlmEngine(), FakeModelManager(), FakeDeviceInfo(), guard, backgroundScope)
        assertFailsWith<AiProviderException> { p.generate(breakdownSpec()).toList() }
        guard.resetLocalGuard()
        assertTrue(p.generate(breakdownSpec()).toList().isNotEmpty())
        assertNull(storage.current.platformQuotaBlockedUntil)
    }
}
