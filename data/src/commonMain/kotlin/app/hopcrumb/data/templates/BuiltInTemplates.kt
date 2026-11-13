package app.hopcrumb.data.templates

import app.hopcrumb.core.domain.model.Template
import app.hopcrumb.core.domain.model.TemplateId
import app.hopcrumb.core.domain.model.TemplateOrigin
import app.hopcrumb.core.domain.model.TemplateStep

/**
 * Built-in templates (plan §7.4 free starter set of 16, verbatim; §7.6 Plus packs). Only user templates are rows.
 * Ids are stable: they are stored in `task.template_id` and must never change. Step text is English source copy
 * and goes into the user's task as data (it is not UI chrome).
 */
object BuiltInTemplates {
    /** Id of the template used when nothing matches (6.5.6). */
    val GENERIC_ID = TemplateId("generic")

    val free: List<Template> = listOf(
        free(
            "generic", "Generic starter", emptyList(),
            "Put what you need for this in front of you" to 2,
            "Open or pick up the first thing" to 1,
            "Do the first 2 minutes, badly is fine" to 2,
            "Do the next small part" to 10,
            "Do the last part" to 10,
            "Put things away or close the tabs" to 2,
        ),
        free(
            "tidy_room", "Tidy a room", listOf("room", "clean", "tidy", "mess", "bedroom", "declutter"),
            "Grab one trash bag" to 1,
            "Put all visible trash in the bag" to 5,
            "Carry dishes and cups to the kitchen" to 3,
            "Put dirty clothes in the hamper" to 4,
            "Clear one surface" to 5,
            "Put loose items back where they live" to 10,
            "Take the trash bag out" to 2,
        ),
        free(
            "laundry", "Laundry", listOf("laundry", "clothes", "wash", "washer", "dryer"),
            "Carry the hamper to the washer" to 2,
            "Load one load and add detergent" to 2,
            "Start the washer and set a timer" to 1,
            "Move the wet clothes to the dryer or rack" to 3,
            "Take the dry clothes to your bed" to 2,
            "Fold or hang what's on the bed" to 10,
            "Put the clothes away" to 5,
        ),
        free(
            "dishes", "Dishes", listOf("dishes", "sink", "dishwasher", "kitchen"),
            "Clear a space next to the sink" to 1,
            "Throw away food scraps" to 2,
            "Fill the sink or open the dishwasher" to 1,
            "Wash or load the cups and glasses" to 3,
            "Wash or load the plates and bowls" to 5,
            "Wash the pots and pans" to 5,
            "Wipe the counter" to 2,
        ),
        free(
            "trash", "Trash and recycling", listOf("trash", "garbage", "recycling", "bins", "rubbish"),
            "Get a new bag ready" to 1,
            "Tie up the kitchen bag" to 1,
            "Empty the small bins into it" to 3,
            "Carry the bags outside" to 2,
            "Put new bags in the bins" to 2,
        ),
        free(
            "email_one", "Send one email", listOf("email", "e-mail", "reply", "message", "write to"),
            "Open your email and start a new message" to 1,
            "Type who it's to and a subject" to 1,
            "Write one sentence saying what you need" to 3,
            "Add the one detail they need" to 2,
            "Read it once and send" to 2,
        ),
        free(
            "inbox", "Clear an inbox", listOf("inbox", "emails", "unread"),
            "Open your inbox" to 1,
            "Delete or archive 10 easy ones" to 3,
            "Star the 3 that need a reply" to 3,
            "Reply to the shortest one" to 5,
            "Reply to the next one" to 5,
            "Stop or do one more" to 1,
        ),
        free(
            "phone_call", "Make a phone call", listOf("call", "phone", "ring"),
            "Find the phone number" to 2,
            "Write down what you need to ask" to 2,
            "Write your first sentence" to 1,
            "Dial the number" to 1,
            "Write down what they said" to 2,
        ),
        free(
            "appointment", "Book an appointment",
            listOf("appointment", "book", "schedule", "dentist", "doctor", "checkup", "haircut"),
            "Find the phone number or booking page" to 2,
            "Open your calendar and find two free times" to 2,
            "Call or open the booking page" to 1,
            "Book a time" to 5,
            "Put it in your calendar with a reminder" to 2,
        ),
        free(
            "bill", "Pay a bill", listOf("bill", "pay", "payment", "invoice", "rent"),
            "Find the bill or log in to the account" to 3,
            "Look at the amount and the date" to 1,
            "Open your payment method" to 1,
            "Pay it" to 3,
            "Save or screenshot the confirmation" to 1,
        ),
        free(
            "form", "Fill out a form", listOf("form", "application", "paperwork", "renew", "register", "registration"),
            "Open the form" to 1,
            "Read the list of what it asks for" to 3,
            "Gather the documents or numbers it needs" to 10,
            "Fill in the first section" to 5,
            "Fill in the rest" to 15,
            "Check it once and submit" to 3,
            "Save the confirmation" to 1,
        ),
        free(
            "study", "Study session", listOf("study", "exam", "test", "revise", "quiz", "chapter"),
            "Put your notes or book on the desk" to 1,
            "Open to the first page you need" to 1,
            "Read or review for 10 minutes" to 10,
            "Write 3 things you remember" to 3,
            "Take a 5-minute break" to 5,
            "Do another 10 minutes" to 10,
        ),
        free(
            "essay", "Write something", listOf("essay", "paper", "report", "write", "draft", "assignment"),
            "Open a new document and type the title" to 1,
            "Read the instructions or prompt once" to 3,
            "Write 3 bullet points you want to say" to 5,
            "Turn the first bullet into a rough paragraph" to 10,
            "Do the same for the next bullet" to 10,
            "Do the same for the last bullet" to 10,
            "Read it once and fix the obvious things" to 5,
        ),
        free(
            "groceries", "Grocery shopping", listOf("grocery", "groceries", "shopping", "store", "food"),
            "Open a note for your list" to 1,
            "Look in the fridge and write what's missing" to 3,
            "Add 3 meals you could make" to 3,
            "Grab your bags, wallet and keys" to 2,
            "Go to the store or open the delivery app" to 10,
            "Put the cold things away first" to 3,
        ),
        free(
            "cook", "Cook a meal", listOf("cook", "dinner", "lunch", "meal", "recipe", "prep"),
            "Pick what you're making" to 2,
            "Take out the ingredients" to 2,
            "Take out one pan or pot" to 1,
            "Do the chopping or prep" to 10,
            "Cook it" to 15,
            "Put the food on a plate" to 1,
            "Put the pan in the sink with water" to 1,
        ),
        free(
            "pack", "Pack for a trip", listOf("pack", "trip", "travel", "suitcase", "bag"),
            "Put the bag on your bed, open" to 1,
            "Put in your charger, meds and wallet first" to 2,
            "Count the nights and add that many outfits" to 5,
            "Add toiletries" to 3,
            "Add one thing for the journey" to 1,
            "Zip it and put it by the door" to 1,
        ),
    )

    /**
     * Plus packs (plan §7.6: Home reset, Work and email, Student, Life admin; about 40 templates in all).
     * Content arrives in Phase 7; the packs exist now so ids and UI wiring are stable. Every template in a pack
     * must use origin [TemplateOrigin.BUILT_IN_PLUS] and `packId = pack.id`.
     */
    val plusPacks: List<PlusPack> = listOf(
        PlusPack(id = "home_reset", name = "Home reset", templates = emptyList()),
        PlusPack(id = "work_email", name = "Work and email", templates = emptyList()),
        PlusPack(id = "student", name = "Student", templates = emptyList()),
        PlusPack(id = "life_admin", name = "Life admin", templates = emptyList()),
    )

    val plus: List<Template> get() = plusPacks.flatMap { it.templates }

    /** Free templates first, then every Plus pack template. */
    val all: List<Template> get() = free + plus

    private fun free(id: String, name: String, keywords: List<String>, vararg steps: Pair<String, Int>) = Template(
        id = TemplateId(id),
        name = name,
        keywords = keywords,
        steps = steps.map { (text, minutes) -> TemplateStep(text, minutes) },
        origin = TemplateOrigin.BUILT_IN_FREE,
        packId = null,
        createdAt = 0L,
        useCount = 0,
    )
}

/** A Plus template pack; every template has origin BUILT_IN_PLUS and `packId == id`. */
data class PlusPack(val id: String, val name: String, val templates: List<Template>)
