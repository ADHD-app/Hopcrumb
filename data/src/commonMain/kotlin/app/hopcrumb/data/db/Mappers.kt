package app.hopcrumb.data.db

import app.hopcrumb.core.domain.model.AiTier
import app.hopcrumb.core.domain.model.BrainDump
import app.hopcrumb.core.domain.model.BrainDumpId
import app.hopcrumb.core.domain.model.BrainDumpStatus
import app.hopcrumb.core.domain.model.DetailLevel
import app.hopcrumb.core.domain.model.FocusEndReason
import app.hopcrumb.core.domain.model.FocusSession
import app.hopcrumb.core.domain.model.FocusSessionId
import app.hopcrumb.core.domain.model.FocusSessionState
import app.hopcrumb.core.domain.model.InputMethod
import app.hopcrumb.core.domain.model.LocalStats
import app.hopcrumb.core.domain.model.Reminder
import app.hopcrumb.core.domain.model.ReminderId
import app.hopcrumb.core.domain.model.ReminderKind
import app.hopcrumb.core.domain.model.ReminderStatus
import app.hopcrumb.core.domain.model.SplitMethod
import app.hopcrumb.core.domain.model.Step
import app.hopcrumb.core.domain.model.StepId
import app.hopcrumb.core.domain.model.StepOutcome
import app.hopcrumb.core.domain.model.StepRun
import app.hopcrumb.core.domain.model.StepStatus
import app.hopcrumb.core.domain.model.Task
import app.hopcrumb.core.domain.model.TaskId
import app.hopcrumb.core.domain.model.TaskStatus
import app.hopcrumb.core.domain.model.Template
import app.hopcrumb.core.domain.model.TemplateId
import app.hopcrumb.core.domain.model.TemplateOrigin
import app.hopcrumb.core.domain.model.TemplateStep
import app.hopcrumb.core.domain.model.TimerState
import kotlinx.serialization.Serializable
import app.hopcrumb.core.domain.model.RoutineId
import app.hopcrumb.core.domain.model.Routine
import app.hopcrumb.core.domain.model.RoutineStep
import app.hopcrumb.core.domain.model.RecurrenceRule
import app.hopcrumb.core.domain.model.StepSource
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

// Entity <-> domain mapping. Enums are stored as their `name` (TEXT), plan §5.2.

// ── brain_dump ──
internal fun BrainDumpEntity.toDomain(): BrainDump = BrainDump(
    id = BrainDumpId(id),
    rawText = rawText,
    inputMethod = InputMethod.valueOf(inputMethod),
    status = BrainDumpStatus.valueOf(status),
    splitMethod = splitMethod?.let(SplitMethod::valueOf),
    createdAt = createdAt,
    processedAt = processedAt,
)

internal fun BrainDump.toEntity(): BrainDumpEntity = BrainDumpEntity(
    id = id.value,
    rawText = rawText,
    inputMethod = inputMethod.name,
    status = status.name,
    splitMethod = splitMethod?.name,
    createdAt = createdAt,
    processedAt = processedAt,
)

// ── task ──
internal fun TaskEntity.toDomain(): Task = Task(
    id = TaskId(id),
    title = title,
    notes = notes,
    status = TaskStatus.valueOf(status),
    brainDumpId = brainDumpId?.let(::BrainDumpId),
    detailLevel = DetailLevel.valueOf(detailLevel),
    templateId = templateId?.let(::TemplateId),
    createdAt = createdAt,
    updatedAt = updatedAt,
    lastTouchedAt = lastTouchedAt,
    completedAt = completedAt,
    archivedAt = archivedAt,
    routineId = routineId?.let(::RoutineId),
    occurrenceDay = occurrenceDay,
)

internal fun Task.toEntity(statusBeforeArchive: String? = null): TaskEntity = TaskEntity(
    id = id.value,
    title = title,
    notes = notes,
    status = status.name,
    statusBeforeArchive = statusBeforeArchive,
    brainDumpId = brainDumpId?.value,
    detailLevel = detailLevel.name,
    templateId = templateId?.value,
    createdAt = createdAt,
    updatedAt = updatedAt,
    lastTouchedAt = lastTouchedAt,
    completedAt = completedAt,
    archivedAt = archivedAt,
    routineId = routineId?.value,
    occurrenceDay = occurrenceDay,
)

// ── step ──
internal fun StepEntity.toDomain(): Step = Step(
    id = StepId(id),
    taskId = TaskId(taskId),
    position = position,
    text = text,
    estimateMin = estimateMin,
    status = StepStatus.valueOf(status),
    source = StepSource.valueOf(source),
    editedByUser = editedByUser,
    parentStepId = parentStepId?.let(::StepId),
    createdAt = createdAt,
    completedAt = completedAt,
)

internal fun Step.toEntity(): StepEntity = StepEntity(
    id = id.value,
    taskId = taskId.value,
    position = position,
    text = text,
    estimateMin = estimateMin,
    status = status.name,
    source = source.name,
    editedByUser = editedByUser,
    parentStepId = parentStepId?.value,
    createdAt = createdAt,
    completedAt = completedAt,
)

// ── focus_session + step_run ──
internal fun FocusSessionWithRuns.toDomain(): FocusSession = FocusSession(
    id = FocusSessionId(session.id),
    taskId = TaskId(session.taskId),
    state = FocusSessionState.valueOf(session.state),
    startedAt = session.startedAt,
    endedAt = session.endedAt,
    endReason = session.endReason?.let(FocusEndReason::valueOf),
    currentStepId = session.currentStepId?.let(::StepId),
    timer = session.timerPlannedSec?.let { planned ->
        TimerState(
            plannedSec = planned,
            running = session.timerRunning ?: false,
            lastStartedAt = session.timerLastStartedAt,
            accumulatedSec = session.timerAccumulatedSec ?: 0,
        )
    },
    stepRuns = runs.sortedBy { it.id }.map { it.toDomain() },
)

internal fun StepRunEntity.toDomain(): StepRun = StepRun(
    stepId = StepId(stepId),
    startedAt = startedAt,
    endedAt = endedAt,
    plannedSec = plannedSec,
    activeSec = activeSec,
    outcome = outcome?.let(StepOutcome::valueOf),
)

internal fun FocusSession.toEntity(): FocusSessionEntity = FocusSessionEntity(
    id = id.value,
    taskId = taskId.value,
    state = state.name,
    startedAt = startedAt,
    endedAt = endedAt,
    endReason = endReason?.name,
    currentStepId = currentStepId?.value,
    timerPlannedSec = timer?.plannedSec,
    timerRunning = timer?.running,
    timerLastStartedAt = timer?.lastStartedAt,
    timerAccumulatedSec = timer?.accumulatedSec,
)

internal fun StepRun.toEntity(sessionId: FocusSessionId): StepRunEntity = StepRunEntity(
    sessionId = sessionId.value,
    stepId = stepId.value,
    startedAt = startedAt,
    endedAt = endedAt,
    plannedSec = plannedSec,
    activeSec = activeSec,
    outcome = outcome?.name,
)

// ── reminder ──
internal fun ReminderEntity.toDomain(): Reminder = Reminder(
    id = ReminderId(id),
    kind = ReminderKind.valueOf(kind),
    taskId = taskId?.let(::TaskId),
    fireAt = fireAt,
    status = ReminderStatus.valueOf(status),
    snoozeCount = snoozeCount,
    createdAt = createdAt,
)

internal fun Reminder.toEntity(): ReminderEntity = ReminderEntity(
    id = id.value,
    kind = kind.name,
    taskId = taskId?.value,
    fireAt = fireAt,
    status = status.name,
    snoozeCount = snoozeCount,
    createdAt = createdAt,
)

// ── user_template ──
@Serializable
internal data class TemplateStepJson(val text: String, val estimateMin: Int? = null)

private val templateJson = Json { ignoreUnknownKeys = true }
private val keywordsSerializer = ListSerializer(String.serializer())
private val stepsSerializer = ListSerializer(TemplateStepJson.serializer())

internal fun UserTemplateEntity.toDomain(): Template = Template(
    id = TemplateId(id),
    name = name,
    keywords = templateJson.decodeFromString(keywordsSerializer, keywordsJson),
    steps = templateJson.decodeFromString(stepsSerializer, stepsJson).map { TemplateStep(it.text, it.estimateMin) },
    origin = TemplateOrigin.USER,
    packId = null,
    createdAt = createdAt,
    useCount = useCount,
)

internal fun Template.toUserEntity(): UserTemplateEntity = UserTemplateEntity(
    id = id.value,
    name = name,
    keywordsJson = templateJson.encodeToString(keywordsSerializer, keywords),
    stepsJson = templateJson.encodeToString(stepsSerializer, steps.map { TemplateStepJson(it.text, it.estimateMin) }),
    createdAt = createdAt,
    useCount = useCount,
)

// ── local_stats ──
internal fun LocalStatsEntity.toDomain(): LocalStats = LocalStats(
    tasksCreated = tasksCreated,
    tasksCompleted = tasksCompleted,
    stepsCompleted = stepsCompleted,
    breakdownsByTier = mapOf(
        AiTier.PLATFORM to breakdownsPlatform,
        AiTier.LOCAL to breakdownsLocal,
        AiTier.NONE to breakdownsNone,
    ),
    fallbacksToTemplate = fallbacksToTemplate,
    makeSmallerUses = makeSmallerUses,
    stuckUses = stuckUses,
    focusSessions = focusSessions,
    firstUseAt = firstUseAt,
)

// ── routine (v2) ──
@Serializable
internal data class RoutineStepJson(val text: String, val estimateMin: Int? = null, val source: String = "MANUAL")

private val routineStepsSerializer = ListSerializer(RoutineStepJson.serializer())

internal fun RoutineEntity.toDomain(): Routine = Routine(
    id = RoutineId(id),
    title = title,
    notes = notes,
    steps = templateJson.decodeFromString(routineStepsSerializer, stepsJson).map {
        RoutineStep(it.text, it.estimateMin, StepSource.entries.firstOrNull { s -> s.name == it.source } ?: StepSource.MANUAL)
    },
    rule = RecurrenceRule(days, everyWeeks, startDay),
    reminderMinute = reminderMinute,
    autoAdvance = autoAdvance,
    createdAt = createdAt,
    updatedAt = updatedAt,
    archivedAt = archivedAt,
)

internal fun Routine.toEntity(): RoutineEntity = RoutineEntity(
    id = id.value,
    title = title,
    notes = notes,
    stepsJson = templateJson.encodeToString(routineStepsSerializer, steps.map { RoutineStepJson(it.text, it.estimateMin, it.source.name) }),
    days = rule.days,
    everyWeeks = rule.everyWeeks,
    startDay = rule.startDay,
    reminderMinute = reminderMinute,
    autoAdvance = autoAdvance,
    createdAt = createdAt,
    updatedAt = updatedAt,
    archivedAt = archivedAt,
)
