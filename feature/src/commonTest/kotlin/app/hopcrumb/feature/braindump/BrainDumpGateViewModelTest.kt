package app.hopcrumb.feature.braindump

import app.hopcrumb.core.domain.model.AiTier
import app.hopcrumb.core.domain.model.LocalModelStatus
import app.hopcrumb.core.domain.model.TaskId
import app.hopcrumb.core.domain.model.TemplateOrigin
import app.hopcrumb.core.domain.usecase.ApplyTemplate
import app.hopcrumb.core.domain.usecase.StartFromTemplate
import app.hopcrumb.core.testing.Fixtures
import app.hopcrumb.core.testing.InMemoryTemplateRepository
import app.hopcrumb.feature.common.HelperDownloadPhase
import app.hopcrumb.feature.navigation.NavAction
import app.hopcrumb.feature.navigation.TaskDetail
import app.hopcrumb.feature.testing.ViewModelHarness
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** D1 gate: no AI tier yet and the helper is still downloading → no typing, templates instead. */
@OptIn(ExperimentalCoroutinesApi::class)
class BrainDumpGateViewModelTest {
    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    private fun vmTest(block: suspend TestScope.(ViewModelHarness) -> Unit) = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        block(ViewModelHarness(CoroutineScope(backgroundScope.coroutineContext + UnconfinedTestDispatcher(testScheduler))))
    }

    private suspend fun ViewModelHarness.startDownload() {
        localModels.holdDownload = true
        localModels.download("test-model", wifiOnly = false)
    }

    @Test
    fun downloadingWithNoAi_gatesTheDump() = vmTest { h ->
        h.startDownload()
        val vm = h.brainDump()
        // Known from the first frame, so the field never flashes.
        assertNotNull(vm.uiState.value.gate)
        advanceUntilIdle()
        val gate = assertNotNull(vm.uiState.value.gate)
        assertEquals(HelperDownloadPhase.DOWNLOADING, gate.download.phase)
        assertTrue(gate.templates.isNotEmpty())
        assertEquals("Generic starter", gate.templates.first().name)
        assertEquals(6, gate.templates.first().stepCount)
    }

    @Test
    fun pausedQueuedAndVerifying_alsoGate() = vmTest { h ->
        h.startDownload()
        val vm = h.brainDump()
        advanceUntilIdle()
        for (status in listOf(LocalModelStatus.PAUSED, LocalModelStatus.QUEUED, LocalModelStatus.VERIFYING)) {
            h.localModels.setModel(h.localModels.state.value.copy(status = status))
            advanceUntilIdle()
            assertNotNull(vm.uiState.value.gate, "gated while $status")
        }
    }

    @Test
    fun noDownload_notGated() = vmTest { h ->
        val vm = h.brainDump()
        advanceUntilIdle()
        assertNull(vm.uiState.value.gate)
    }

    @Test
    fun withAiTier_notGatedEvenWhileDownloading() = vmTest { h ->
        h.startDownload()
        for (tier in listOf(AiTier.LOCAL, AiTier.PLATFORM)) {
            h.aiStatus.activeTier.value = tier
            val vm = h.brainDump()
            advanceUntilIdle()
            assertNull(vm.uiState.value.gate, "not gated with $tier")
        }
    }

    @Test
    fun gateLifts_whenDownloadIsCancelled_orFinishes() = vmTest { h ->
        h.startDownload()
        val vm = h.brainDump()
        advanceUntilIdle()
        assertNotNull(vm.uiState.value.gate)

        h.localModels.cancel()
        advanceUntilIdle()
        assertNull(vm.uiState.value.gate)

        h.startDownload()
        advanceUntilIdle()
        assertNotNull(vm.uiState.value.gate)
        h.localModels.setModel(h.localModels.state.value.copy(status = LocalModelStatus.INSTALLED))
        h.aiStatus.activeTier.value = AiTier.LOCAL
        advanceUntilIdle()
        assertNull(vm.uiState.value.gate)
    }

    @Test
    fun whileGated_typingIsIgnored_andTheDraftIsKept() = vmTest { h ->
        h.domain.saveDumpDraft("Call the bank")
        h.startDownload()
        val vm = h.brainDump()
        advanceUntilIdle()
        assertEquals("Call the bank", vm.uiState.value.text)
        vm.onEvent(BrainDumpEvent.TextChanged("something else"))
        vm.onEvent(BrainDumpEvent.SortItOut)
        vm.onEvent(BrainDumpEvent.SaveAsOneTask)
        advanceUntilIdle()
        assertEquals("Call the bank", vm.uiState.value.text)
        assertFalse(vm.uiState.value.sorting)
        assertTrue(h.navigation.isEmpty())

        h.localModels.cancel()
        advanceUntilIdle()
        assertNull(vm.uiState.value.gate)
        assertEquals("Call the bank", vm.uiState.value.text)
    }

    @Test
    fun tappingATemplate_createsTheTask_andReplacesD1WithT1() = vmTest { h ->
        h.startDownload()
        val vm = h.brainDump()
        advanceUntilIdle()
        val template = vm.uiState.value.gate!!.templates.first { it.name == "Laundry" }
        vm.onEvent(BrainDumpEvent.StartFromTemplate(template.id))
        advanceUntilIdle()

        val nav = h.navigation.single()
        assertTrue(nav is NavAction.ReplaceTop)
        val key = nav.key as TaskDetail
        assertFalse(key.autoBreakdown)
        val task = assertNotNull(h.domain.tasks.getTask(TaskId(key.taskId)))
        assertEquals("Laundry", task.title)
        assertFalse(vm.uiState.value.gate!!.starting)
    }

    @Test
    fun backToHome_goesBack() = vmTest { h ->
        h.startDownload()
        val vm = h.brainDump()
        advanceUntilIdle()
        vm.onEvent(BrainDumpEvent.Back)
        advanceUntilIdle()
        assertEquals(listOf<NavAction>(NavAction.Back), h.navigation)
    }

    @Test
    fun plusTemplates_onlyWithPlus_ownTemplatesAlways() = vmTest { h ->
        val plusTemplate = Fixtures.template("plus_move", "Move house", emptyList(), listOf("Book a van" to 5), TemplateOrigin.BUILT_IN_PLUS)
        val templates = InMemoryTemplateRepository(h.domain.db, Fixtures.builtInTemplates() + plusTemplate)
        templates.saveUserTemplate(Fixtures.template("mine", "My morning", emptyList(), listOf("Water" to 1, "Stretch" to 2)))
        val d = h.domain
        val start = StartFromTemplate(d.tasks, templates, ApplyTemplate(d.tasks, templates, d.tx, d.clock, d.ids), d.stats, d.tx, d.clock, d.ids)
        h.startDownload()
        val vm = BrainDumpViewModel(
            d.dumps, d.saveDumpDraft, d.processDump, h.support, h.appScope,
            aiStatus = h.aiStatus, localModels = h.localModels, templates = templates, purchases = d.purchases,
            startFromTemplate = start,
        )
        advanceUntilIdle()
        var names = vm.uiState.value.gate!!.templates.map { it.name }
        assertFalse("Move house" in names)
        assertEquals("My morning", names.last())

        d.purchases.setPlus(true)
        advanceUntilIdle()
        names = vm.uiState.value.gate!!.templates.map { it.name }
        assertTrue("Move house" in names)
        assertEquals("My morning", names.last())
    }

    @Test
    fun withoutTheGateDependencies_neverGated() = vmTest { h ->
        h.startDownload()
        val d = h.domain
        val vm = BrainDumpViewModel(d.dumps, d.saveDumpDraft, d.processDump, h.support, h.appScope)
        advanceUntilIdle()
        assertNull(vm.uiState.value.gate)
    }
}
