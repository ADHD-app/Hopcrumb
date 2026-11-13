package app.hopcrumb.ai.core

import app.hopcrumb.core.domain.ai.AiEvent
import app.hopcrumb.core.domain.model.AiTier
import app.hopcrumb.core.domain.model.AiGuards
import app.hopcrumb.core.domain.model.DeviceState
import app.hopcrumb.core.domain.port.AiStatusRepository
import app.hopcrumb.core.domain.port.Clock
import app.hopcrumb.core.domain.port.DeviceStateRepository
import app.hopcrumb.core.domain.port.DumpSplitter
import app.hopcrumb.core.domain.port.SafetyCheck
import app.hopcrumb.core.domain.port.SettingsRepository
import app.hopcrumb.core.domain.port.StepWriter
import app.hopcrumb.core.domain.port.TemplateRepository
import app.hopcrumb.core.testing.FakeAiProvider
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.test.runTest
import org.koin.core.Koin
import org.koin.dsl.bind
import org.koin.dsl.koinApplication
import org.koin.dsl.module
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertSame
import kotlin.test.assertTrue

/** `aiCoreModule` resolves every port it promises, with and without provider modules plugged in. */
class AiCoreModuleTest {
    private class MemDeviceState : DeviceStateRepository {
        val flow = MutableStateFlow(DeviceState())
        override val state: Flow<DeviceState> = flow
        override suspend fun update(transform: (DeviceState) -> DeviceState) = flow.update(transform)
        override suspend fun incrementSessionCount(): Int = 0
    }

    /**
     * Koin keeps `single` instances in the module's factories, so each app is closed after use; otherwise the next test
     * would get the previous graph's singletons.
     */
    private suspend fun withKoin(vararg extra: org.koin.core.module.Module, block: suspend (Koin) -> Unit) {
        val app = koinApplication {
            modules(
                aiCoreModule,
                module {
                    single<Clock> { Clock { 0L } }
                    single<TemplateRepository> { FakeTemplateRepository() }
                    single<SettingsRepository> { InMemorySettings() }
                },
                *extra,
            )
        }
        try {
            block(app.koin)
        } finally {
            app.close()
        }
    }

    @Test
    fun withoutProvidersEveryPortResolvesAndTheNonePathRuns() = runTest {
        withKoin { k ->
        val writer = k.get<StepWriter>()
        assertIs<TieredStepWriter>(writer)
        assertIs<DefaultAiStatusRepository>(k.get<AiStatusRepository>())
        assertSame<Any>(k.get<AiStatusRepository>(), k.get<TierResolutionSource>())
        assertTrue(k.get<SafetyCheck>().check("i want to die. laundry").flagged)
        assertEquals(listOf("a", "b"), k.get<DumpSplitter>().split("a; b"))
        assertIs<InMemoryAiGuardStorage>(k.get<AiGuardStorage>())

        val events = writer.run(breakdown("dishes are piled up")).toList()
        assertEquals(AiEvent.Completed(AiTier.NONE, 0, fellBack = false, templateName = "Dishes"), events.last())
        }
    }

    @Test
    fun aProviderModulePlugsInWithBindAiProvider() = runTest {
        val provider = FakeAiProvider(AiTier.PLATFORM).apply { enqueue(FakeAiProvider.reply(stepsJson(5))) }
        withKoin(module { single { provider } bind AiProvider::class }) { k ->
        val status = k.get<AiStatusRepository>()
        status.refresh()
        assertEquals(AiTier.PLATFORM, status.activeTier.value)
        val events = k.get<StepWriter>().run(breakdown("clean my room")).toList()
        assertEquals(AiTier.PLATFORM, (events.last() as AiEvent.Completed).tier)
        }
    }

    @Test
    fun guardsPersistThroughTheDeviceStateRepository() = runTest {
        val deviceState = MemDeviceState()
        withKoin(module { single<DeviceStateRepository> { deviceState } }) { k ->
        assertIs<DeviceStateAiGuardStorage>(k.get<AiGuardStorage>())
        k.get<AiGuardStore>().blockPlatformUntil(42L)
        assertEquals(AiGuards(platformQuotaBlockedUntil = 42L), deviceState.flow.value.aiGuards)
        }
    }
}
