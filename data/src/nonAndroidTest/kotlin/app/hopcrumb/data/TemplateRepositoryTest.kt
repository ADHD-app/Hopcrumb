package app.hopcrumb.data

import app.hopcrumb.core.domain.model.Template
import app.hopcrumb.core.domain.model.TemplateId
import app.hopcrumb.core.domain.model.TemplateOrigin
import app.hopcrumb.core.domain.model.TemplateStep
import app.hopcrumb.data.templates.BuiltInTemplates
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TemplateRepositoryTest {
    private val t = TestDb()

    @AfterTest
    fun close() = t.close()

    @Test
    fun builtIns_areThe16FreeTemplatesOfPlan74() {
        val free = BuiltInTemplates.free
        assertEquals(16, free.size)
        assertEquals(
            listOf(
                "generic", "tidy_room", "laundry", "dishes", "trash", "email_one", "inbox", "phone_call",
                "appointment", "bill", "form", "study", "essay", "groceries", "cook", "pack",
            ),
            free.map { it.id.value },
        )
        assertTrue(free.all { it.origin == TemplateOrigin.BUILT_IN_FREE && it.packId == null })
        assertTrue(free.all { it.steps.size in 5..7 || it.id == BuiltInTemplates.GENERIC_ID })
        assertTrue(free.flatMap { it.steps }.all { it.text.length <= 90 && (it.estimateMin ?: 0) in 1..180 })
        assertTrue(free.single { it.id == BuiltInTemplates.GENERIC_ID }.keywords.isEmpty())
        assertTrue(free.filter { it.id != BuiltInTemplates.GENERIC_ID }.all { it.keywords.isNotEmpty() })
        assertEquals(TemplateStep("Grab one trash bag", 1), free.single { it.id.value == "tidy_room" }.steps.first())
        assertEquals(listOf("home_reset", "work_email", "student", "life_admin"), BuiltInTemplates.plusPacks.map { it.id })
    }

    @Test
    fun observeAll_mergesBuiltInsWithUserTemplates() = runTest {
        val mine = userTemplate("u1", createdAt = 5)
        t.templates.saveUserTemplate(mine)

        val all = t.templates.observeAll().first()
        assertEquals(BuiltInTemplates.all.size + 1, all.size)
        assertEquals(BuiltInTemplates.all, all.dropLast(1))
        assertEquals(mine, all.last())
        assertEquals(mine, t.templates.get(TemplateId("u1")))
        assertEquals("Laundry", t.templates.get(TemplateId("laundry"))?.name)
    }

    @Test
    fun useCount_andDelete_affectUserTemplatesOnly() = runTest {
        t.templates.saveUserTemplate(userTemplate("u1"))
        t.templates.incrementUseCount(TemplateId("u1"))
        t.templates.incrementUseCount(TemplateId("u1"))
        t.templates.incrementUseCount(TemplateId("laundry"))
        assertEquals(2, t.templates.get(TemplateId("u1"))?.useCount)
        assertEquals(0, t.templates.get(TemplateId("laundry"))?.useCount)

        assertFailsWith<IllegalArgumentException> { t.templates.saveUserTemplate(userTemplate("laundry")) }

        t.templates.deleteUserTemplate(TemplateId("u1"))
        assertNull(t.templates.get(TemplateId("u1")))
        assertEquals(BuiltInTemplates.all, t.templates.observeAll().first())
    }

    private fun userTemplate(id: String, createdAt: Long = 1) = Template(
        id = TemplateId(id), name = "Mine $id", keywords = listOf("plants", "water"),
        steps = listOf(TemplateStep("Fill the can", 2), TemplateStep("Water each plant", null)),
        origin = TemplateOrigin.USER, packId = null, createdAt = createdAt, useCount = 0,
    )
}
