package app.hopcrumb.core.domain.usecase

import app.hopcrumb.core.domain.model.StepSource
import app.hopcrumb.core.domain.model.StepStatus.TODO
import app.hopcrumb.core.domain.model.TaskId
import app.hopcrumb.core.domain.model.TaskStatus
import app.hopcrumb.core.domain.model.TemplateId
import app.hopcrumb.core.domain.model.TemplateOrigin
import app.hopcrumb.core.testing.FakeDomain
import app.hopcrumb.core.testing.Fixtures
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class TemplateUseCasesTest {
    private val d = FakeDomain()
    private val t = TaskId("t1")

    @Test
    fun match_findsBestTemplate_orGeneric() = runTest {
        assertEquals("bill", d.matchTemplate("Pay the electricity bill")?.id?.value)
        assertEquals("generic", d.matchTemplate("Fix the bike")?.id?.value)
    }

    @Test
    fun match_ignoresPlusTemplates_withoutEntitlement() = runTest {
        d.db.userTemplates.value = emptyMap()
        val plusOnly = Fixtures.template("plus_bike", "Bike repair", listOf("bike"), listOf("Find the pump" to 2), TemplateOrigin.BUILT_IN_PLUS)
        val repo = app.hopcrumb.core.testing.InMemoryTemplateRepository(d.db, Fixtures.builtInTemplates() + plusOnly)
        val match = MatchTemplate(repo, d.purchases)
        assertEquals("generic", match("Fix the bike")?.id?.value)
        d.purchases.setPlus(true)
        assertEquals("plus_bike", match("Fix the bike")?.id?.value)
    }

    @Test
    fun apply_replacesStepsWithTemplateSteps_andCountsUse() = runTest {
        d.db.seed(Fixtures.task(status = TaskStatus.INBOX))
        val snapshot = d.applyTemplate(t, TemplateId("generic"))!!
        val steps = d.db.stepsOf(t)
        assertEquals(6, steps.size)
        assertTrue(steps.all { it.source == StepSource.TEMPLATE && it.status == TODO })
        assertEquals(2, steps.first().estimateMin)
        assertEquals(TaskStatus.READY, d.db.task(t).status)
        assertEquals(TemplateId("generic"), d.db.task(t).templateId)
        assertEquals(1, d.templates.get(TemplateId("generic"))?.useCount)
        assertTrue(snapshot.steps.isEmpty())
    }

    @Test
    fun saveAsTemplate_createsUserTemplate_withKeywords() = runTest {
        d.db.seed(Fixtures.task(title = "Renew passport"), Fixtures.steps("t1", TODO, TODO))
        val saved = assertIs<SaveTemplateResult.Saved>(d.saveAsTemplate(t))
        assertEquals("Renew passport", saved.template.name)
        assertEquals(listOf("renew", "passport"), saved.template.keywords)
        assertEquals(listOf("Step 0", "Step 1"), saved.template.steps.map { it.text })
        assertEquals(TemplateOrigin.USER, d.templates.observeAll().first().last().origin)
    }

    @Test
    fun saveAsTemplate_freeUsersKeep3() = runTest {
        d.db.seed(Fixtures.task(), Fixtures.steps("t1", TODO))
        repeat(3) { assertIs<SaveTemplateResult.Saved>(d.saveAsTemplate(t, "mine $it")) }
        assertEquals(SaveTemplateResult.LimitReached, d.saveAsTemplate(t))
        d.purchases.setPlus(true)
        assertIs<SaveTemplateResult.Saved>(d.saveAsTemplate(t))
    }

    @Test
    fun saveAsTemplate_withoutSteps_isNothingToSave() = runTest {
        d.db.seed(Fixtures.task(status = TaskStatus.INBOX))
        assertEquals(SaveTemplateResult.NothingToSave, d.saveAsTemplate(t))
    }
}
