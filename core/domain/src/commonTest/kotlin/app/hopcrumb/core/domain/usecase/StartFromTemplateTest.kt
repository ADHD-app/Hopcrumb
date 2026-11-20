package app.hopcrumb.core.domain.usecase

import app.hopcrumb.core.domain.model.StepSource
import app.hopcrumb.core.domain.model.TaskStatus
import app.hopcrumb.core.domain.model.TemplateId
import app.hopcrumb.core.testing.FakeDomain
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** "Start from a template" on Brain dump while the AI helper is still downloading. */
class StartFromTemplateTest {
    private val d = FakeDomain()
    private val laundry = TemplateId("laundry")

    @Test
    fun createsAReadyTask_withTheTemplatesSteps_inOrder() = runTest {
        val id = assertNotNull(d.startFromTemplate(laundry))
        val task = d.db.task(id)
        assertEquals("Laundry", task.title)
        assertEquals(TaskStatus.READY, task.status)
        assertEquals(laundry, task.templateId)
        assertNull(task.brainDumpId)
        assertEquals(d.clock.nowMs(), task.createdAt)
        val steps = d.db.stepsOf(id)
        assertEquals(listOf("Carry the hamper to the washer", "Load one load and add detergent"), steps.map { it.text })
        assertEquals(listOf(0, 1), steps.map { it.position })
        assertTrue(steps.all { it.source == StepSource.TEMPLATE })
        assertEquals(1, d.templates.get(laundry)!!.useCount)
    }

    @Test
    fun countsTheTaskAsCreated_once_insideATransaction() = runTest {
        d.startFromTemplate(laundry)
        assertEquals(1, d.stats.observe().first().tasksCreated)
        assertTrue(d.stats.incrementsOutsideTransaction.isEmpty())
    }

    @Test
    fun anUnknownTemplate_returnsNull_andWritesNothing() = runTest {
        assertNull(d.startFromTemplate(TemplateId("nope")))
        assertTrue(d.db.tasks.value.isEmpty())
        assertTrue(d.db.steps.value.isEmpty())
        assertTrue(d.db.writes.value.isEmpty())
        assertEquals(0, d.stats.observe().first().tasksCreated)
    }
}
