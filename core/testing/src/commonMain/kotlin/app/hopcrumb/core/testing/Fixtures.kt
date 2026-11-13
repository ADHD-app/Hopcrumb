package app.hopcrumb.core.testing

import app.hopcrumb.core.domain.model.BrainDump
import app.hopcrumb.core.domain.model.BrainDumpId
import app.hopcrumb.core.domain.model.BrainDumpStatus
import app.hopcrumb.core.domain.model.DetailLevel
import app.hopcrumb.core.domain.model.EpochMs
import app.hopcrumb.core.domain.model.FocusSession
import app.hopcrumb.core.domain.model.FocusSessionId
import app.hopcrumb.core.domain.model.FocusSessionState
import app.hopcrumb.core.domain.model.InputMethod
import app.hopcrumb.core.domain.model.Reminder
import app.hopcrumb.core.domain.model.ReminderId
import app.hopcrumb.core.domain.model.ReminderKind
import app.hopcrumb.core.domain.model.ReminderStatus
import app.hopcrumb.core.domain.model.Step
import app.hopcrumb.core.domain.model.StepId
import app.hopcrumb.core.domain.model.StepSource
import app.hopcrumb.core.domain.model.StepStatus
import app.hopcrumb.core.domain.model.Task
import app.hopcrumb.core.domain.model.TaskId
import app.hopcrumb.core.domain.model.TaskStatus
import app.hopcrumb.core.domain.model.Template
import app.hopcrumb.core.domain.model.TemplateId
import app.hopcrumb.core.domain.model.TemplateOrigin
import app.hopcrumb.core.domain.model.TemplateStep
import app.hopcrumb.core.domain.model.TimerState

/** Builders with readable defaults for tests and previews. */
object Fixtures {
    fun task(
        id: String = "t1",
        title: String = "Pay rent",
        status: TaskStatus = TaskStatus.READY,
        touchedAt: EpochMs = 0L,
        createdAt: EpochMs = touchedAt,
        completedAt: EpochMs? = if (status == TaskStatus.DONE) touchedAt else null,
        notes: String? = null,
        brainDumpId: String? = null,
        detail: DetailLevel = DetailLevel.REGULAR,
    ) = Task(
        id = TaskId(id), title = title, notes = notes, status = status, brainDumpId = brainDumpId?.let(::BrainDumpId),
        detailLevel = detail, templateId = null, createdAt = createdAt, updatedAt = touchedAt, lastTouchedAt = touchedAt,
        completedAt = completedAt, archivedAt = if (status == TaskStatus.ARCHIVED) touchedAt else null,
    )

    fun step(
        taskId: String = "t1",
        position: Int = 0,
        status: StepStatus = StepStatus.TODO,
        text: String = "Step $position",
        estimateMin: Int? = 2,
        id: String = "$taskId-s$position",
        source: StepSource = StepSource.AI_PLATFORM,
        editedByUser: Boolean = false,
    ) = Step(
        id = StepId(id), taskId = TaskId(taskId), position = position, text = text, estimateMin = estimateMin,
        status = status, source = source, editedByUser = editedByUser, parentStepId = null, createdAt = 0L,
        completedAt = if (status == StepStatus.DONE) 0L else null,
    )

    /** Steps 0..n-1 of a task with the given statuses. */
    fun steps(taskId: String = "t1", vararg statuses: StepStatus): List<Step> =
        statuses.mapIndexed { i, s -> step(taskId = taskId, position = i, status = s) }

    fun dump(
        id: String = "d1",
        rawText: String = "call mom\nlaundry",
        status: BrainDumpStatus = BrainDumpStatus.DRAFT,
        createdAt: EpochMs = 0L,
    ) = BrainDump(BrainDumpId(id), rawText, InputMethod.TYPED, status, null, createdAt, null)

    fun reminder(
        id: String = "r1",
        taskId: String? = "t1",
        status: ReminderStatus = ReminderStatus.SCHEDULED,
        fireAt: EpochMs = 0L,
        snoozeCount: Int = 0,
        kind: ReminderKind = ReminderKind.TASK_NUDGE,
    ) = Reminder(ReminderId(id), kind, taskId?.let(::TaskId), fireAt, status, snoozeCount, 0L)

    fun session(
        id: String = "fs1",
        taskId: String = "t1",
        state: FocusSessionState = FocusSessionState.RUNNING,
        currentStepId: String? = "$taskId-s0",
        timer: TimerState? = TimerState(plannedSec = 120, running = true, lastStartedAt = 0L, accumulatedSec = 0),
        startedAt: EpochMs = 0L,
    ) = FocusSession(
        id = FocusSessionId(id), taskId = TaskId(taskId), state = state, startedAt = startedAt, endedAt = null,
        endReason = null, currentStepId = currentStepId?.let(::StepId), timer = timer, stepRuns = emptyList(),
    )

    fun template(
        id: String,
        name: String,
        keywords: List<String>,
        steps: List<Pair<String, Int?>>,
        origin: TemplateOrigin = TemplateOrigin.BUILT_IN_FREE,
    ) = Template(TemplateId(id), name, keywords, steps.map { TemplateStep(it.first, it.second) }, origin, null, 0L, 0)

    /** The keyword table of the 16 free templates (05 §2.4, plan §7.4), in table order; steps shortened for tests. */
    fun builtInTemplates(): List<Template> = listOf(
        template(
            "generic", "Generic starter", emptyList(),
            listOf(
                "Put what you need for this in front of you" to 2, "Open or pick up the first thing" to 1,
                "Do the first 2 minutes, badly is fine" to 2, "Do the next small part" to 10, "Do the last part" to 10,
                "Put things away or close the tabs" to 2,
            ),
        ),
        template("tidy_room", "Tidy a room", listOf("room", "clean", "tidy", "mess", "bedroom", "declutter"), listOf("Grab one trash bag" to 1, "Put all visible trash in the bag" to 5)),
        template("laundry", "Laundry", listOf("laundry", "clothes", "wash", "washer", "dryer"), listOf("Carry the hamper to the washer" to 2, "Load one load and add detergent" to 2)),
        template("dishes", "Dishes", listOf("dishes", "sink", "dishwasher", "kitchen"), listOf("Clear a space next to the sink" to 1, "Throw away food scraps" to 2)),
        template("trash", "Trash and recycling", listOf("trash", "garbage", "recycling", "bins", "rubbish"), listOf("Get a new bag ready" to 1, "Tie up the kitchen bag" to 1)),
        template("email_one", "Send one email", listOf("email", "e-mail", "reply", "message", "write to"), listOf("Open your email and start a new message" to 1, "Read it once and send" to 2)),
        template("inbox", "Clear an inbox", listOf("inbox", "emails", "unread"), listOf("Open your inbox" to 1, "Delete or archive 10 easy ones" to 3)),
        template("phone_call", "Make a phone call", listOf("call", "phone", "ring"), listOf("Find the phone number" to 2, "Dial the number" to 1)),
        template("appointment", "Book an appointment", listOf("appointment", "book", "schedule", "dentist", "doctor", "checkup", "haircut"), listOf("Find the phone number or booking page" to 2, "Book a time" to 5)),
        template("bill", "Pay a bill", listOf("bill", "pay", "payment", "invoice", "rent"), listOf("Find the bill or log in to the account" to 3, "Pay it" to 3)),
        template("form", "Fill out a form", listOf("form", "application", "paperwork", "renew", "register", "registration"), listOf("Open the form" to 1, "Check it once and submit" to 3)),
        template("study", "Study session", listOf("study", "exam", "test", "revise", "quiz", "chapter"), listOf("Put your notes or book on the desk" to 1, "Read or review for 10 minutes" to 10)),
        template("essay", "Write something", listOf("essay", "paper", "report", "write", "draft", "assignment"), listOf("Open a new document and type the title" to 1, "Write 3 bullet points you want to say" to 5)),
        template("groceries", "Grocery shopping", listOf("grocery", "groceries", "shopping", "store", "food"), listOf("Open a note for your list" to 1, "Grab your bags, wallet and keys" to 2)),
        template("cook", "Cook a meal", listOf("cook", "dinner", "lunch", "meal", "recipe", "prep"), listOf("Pick what you're making" to 2, "Cook it" to 15)),
        template("pack", "Pack for a trip", listOf("pack", "trip", "travel", "suitcase", "bag"), listOf("Put the bag on your bed, open" to 1, "Zip it and put it by the door" to 1)),
    )
}
