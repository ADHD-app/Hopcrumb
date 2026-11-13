@file:OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)

package app.hopcrumb.ai.core

import app.hopcrumb.core.domain.ai.AiRequest
import app.hopcrumb.core.domain.model.AiAction
import app.hopcrumb.core.domain.model.DetailLevel
import app.hopcrumb.core.domain.model.Settings
import app.hopcrumb.core.domain.model.Template
import app.hopcrumb.core.domain.model.TemplateId
import app.hopcrumb.core.domain.model.TemplateOrigin
import app.hopcrumb.core.domain.model.TemplateStep
import app.hopcrumb.core.domain.port.AppForegroundState
import app.hopcrumb.core.domain.port.Clock
import app.hopcrumb.core.domain.port.DeviceInfo
import app.hopcrumb.core.domain.port.TemplateRepository
import app.hopcrumb.core.domain.port.SettingsRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.test.TestScope

/**
 * Test copy of the 16 built-in templates of plan §7.4 (the shipped data is `:data`'s `BuiltInTemplates.kt`, which
 * `:ai:core` must not depend on).
 */
object TemplatesFixture {
    private fun t(id: String, name: String, keywords: String, steps: String): Template = Template(
        id = TemplateId(id),
        name = name,
        keywords = if (keywords.isBlank()) emptyList() else keywords.split(",").map { it.trim() },
        steps = steps.split(" → ").map { s ->
            val m = Regex("^(.*) \\((\\d+)\\)$").find(s.trim())!!
            TemplateStep(m.groupValues[1], m.groupValues[2].toInt())
        },
        origin = TemplateOrigin.BUILT_IN_FREE,
        packId = null,
        createdAt = 0L,
        useCount = 0,
    )

    val ALL: List<Template> = listOf(
        t("generic", "Generic starter", "", "Put what you need for this in front of you (2) → Open or pick up the first thing (1) → Do the first 2 minutes, badly is fine (2) → Do the next small part (10) → Do the last part (10) → Put things away or close the tabs (2)"),
        t("tidy_room", "Tidy a room", "room, clean, tidy, mess, bedroom, declutter", "Grab one trash bag (1) → Put all visible trash in the bag (5) → Carry dishes and cups to the kitchen (3) → Put dirty clothes in the hamper (4) → Clear one surface (5) → Put loose items back where they live (10) → Take the trash bag out (2)"),
        t("laundry", "Laundry", "laundry, clothes, wash, washer, dryer", "Carry the hamper to the washer (2) → Load one load and add detergent (2) → Start the washer and set a timer (1) → Move the wet clothes to the dryer or rack (3) → Take the dry clothes to your bed (2) → Fold or hang what's on the bed (10) → Put the clothes away (5)"),
        t("dishes", "Dishes", "dishes, sink, dishwasher, kitchen", "Clear a space next to the sink (1) → Throw away food scraps (2) → Fill the sink or open the dishwasher (1) → Wash or load the cups and glasses (3) → Wash or load the plates and bowls (5) → Wash the pots and pans (5) → Wipe the counter (2)"),
        t("trash", "Trash and recycling", "trash, garbage, recycling, bins, rubbish", "Get a new bag ready (1) → Tie up the kitchen bag (1) → Empty the small bins into it (3) → Carry the bags outside (2) → Put new bags in the bins (2)"),
        t("email_one", "Send one email", "email, e-mail, reply, message, write to", "Open your email and start a new message (1) → Type who it's to and a subject (1) → Write one sentence saying what you need (3) → Add the one detail they need (2) → Read it once and send (2)"),
        t("inbox", "Clear an inbox", "inbox, emails, unread", "Open your inbox (1) → Delete or archive 10 easy ones (3) → Star the 3 that need a reply (3) → Reply to the shortest one (5) → Reply to the next one (5) → Stop or do one more (1)"),
        t("phone_call", "Make a phone call", "call, phone, ring", "Find the phone number (2) → Write down what you need to ask (2) → Write your first sentence (1) → Dial the number (1) → Write down what they said (2)"),
        t("appointment", "Book an appointment", "appointment, book, schedule, dentist, doctor, checkup, haircut", "Find the phone number or booking page (2) → Open your calendar and find two free times (2) → Call or open the booking page (1) → Book a time (5) → Put it in your calendar with a reminder (2)"),
        t("bill", "Pay a bill", "bill, pay, payment, invoice, rent", "Find the bill or log in to the account (3) → Look at the amount and the date (1) → Open your payment method (1) → Pay it (3) → Save or screenshot the confirmation (1)"),
        t("form", "Fill out a form", "form, application, paperwork, renew, register, registration", "Open the form (1) → Read the list of what it asks for (3) → Gather the documents or numbers it needs (10) → Fill in the first section (5) → Fill in the rest (15) → Check it once and submit (3) → Save the confirmation (1)"),
        t("study", "Study session", "study, exam, test, revise, quiz, chapter", "Put your notes or book on the desk (1) → Open to the first page you need (1) → Read or review for 10 minutes (10) → Write 3 things you remember (3) → Take a 5-minute break (5) → Do another 10 minutes (10)"),
        t("essay", "Write something", "essay, paper, report, write, draft, assignment", "Open a new document and type the title (1) → Read the instructions or prompt once (3) → Write 3 bullet points you want to say (5) → Turn the first bullet into a rough paragraph (10) → Do the same for the next bullet (10) → Do the same for the last bullet (10) → Read it once and fix the obvious things (5)"),
        t("groceries", "Grocery shopping", "grocery, groceries, shopping, store, food", "Open a note for your list (1) → Look in the fridge and write what's missing (3) → Add 3 meals you could make (3) → Grab your bags, wallet and keys (2) → Go to the store or open the delivery app (10) → Put the cold things away first (3)"),
        t("cook", "Cook a meal", "cook, dinner, lunch, meal, recipe, prep", "Pick what you're making (2) → Take out the ingredients (2) → Take out one pan or pot (1) → Do the chopping or prep (10) → Cook it (15) → Put the food on a plate (1) → Put the pan in the sink with water (1)"),
        t("pack", "Pack for a trip", "pack, trip, travel, suitcase, bag", "Put the bag on your bed, open (1) → Put in your charger, meds and wallet first (2) → Count the nights and add that many outfits (5) → Add toiletries (3) → Add one thing for the journey (1) → Zip it and put it by the door (1)"),
    )
}

class TestForeground(initial: Boolean = true) : AppForegroundState {
    private val state = MutableStateFlow(initial)
    override val isForeground: StateFlow<Boolean> = state
    fun set(value: Boolean) {
        state.value = value
    }
}

/** A [Clock] that reads the test scheduler's virtual time. */
fun TestScope.virtualClock(): Clock = Clock { testScheduler.currentTime }

class InMemorySettings(initial: Settings = Settings()) : SettingsRepository {
    private val state = MutableStateFlow(initial)
    override val settings: Flow<Settings> = state
    val current: Settings get() = state.value
    override suspend fun update(transform: (Settings) -> Settings) {
        state.update(transform)
    }
}

/** A valid prompt-A reply with [n] steps; step 1 takes [firstMin] minutes. */
fun stepsJson(n: Int, firstMin: Int = 1): String = (1..n).joinToString(",", "{\"steps\":[", "]}") { i ->
    val text = STEP_TEXTS[(i - 1) % STEP_TEXTS.size]
    "{\"text\":\"$text\",\"min\":${if (i == 1) firstMin else 3}}"
}

val STEP_TEXTS = listOf(
    "Grab one trash bag from the kitchen",
    "Put all visible trash in the bag",
    "Carry dishes and cups to the kitchen",
    "Put dirty clothes in the hamper",
    "Clear one surface like the desk",
    "Take the trash bag out to the bin",
    "Wipe the desk with a damp cloth",
    "Open the window for fresh air",
    "Stack loose papers in one pile",
    "Plug in your phone charger",
    "Line up shoes by the door",
    "Fold the blanket on the bed",
)

class TestDeviceInfo(
    override val totalRamBytes: Long = 8L * LocalTierGate.GIB,
    var availableRam: Long = 4L * LocalTierGate.GIB,
    override val isLowRamDevice: Boolean = false,
    override val isArm64: Boolean = true,
    var freeStorage: Long = 64L * LocalTierGate.GIB,
    override val countryCode: String = "US",
    override val osVersion: String = "16",
) : DeviceInfo {
    override fun availableRamBytes(): Long = availableRam
    override fun freeStorageBytes(): Long = freeStorage
}

class FakeTemplateRepository(private val all: List<Template> = TemplatesFixture.ALL) : TemplateRepository {
    override fun observeAll(): Flow<List<Template>> = flowOf(all)
    override suspend fun get(id: TemplateId): Template? = all.firstOrNull { it.id == id }
    override suspend fun saveUserTemplate(template: Template) = Unit
    override suspend fun deleteUserTemplate(id: TemplateId) = Unit
    override suspend fun incrementUseCount(id: TemplateId) = Unit
}

fun breakdown(title: String, detail: DetailLevel = DetailLevel.REGULAR, notes: String? = null, keepFirst: Boolean = false) =
    AiRequest(AiAction.BREAKDOWN, title, notes, detail, null, null, null, null, keepFirstStep = keepFirst)

fun makeSmaller(step: String, title: String = "do my taxes", prev: String? = null, next: String? = null) =
    AiRequest(AiAction.MAKE_SMALLER, title, null, null, step, prev, next, null)

fun stuck(step: String, title: String = "write essay") =
    AiRequest(AiAction.STUCK_NUDGE, title, null, null, step, null, null, null)

fun splitDump(text: String) = AiRequest(AiAction.SPLIT_DUMP, null, null, null, null, null, null, text)
