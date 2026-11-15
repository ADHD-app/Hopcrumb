package app.hopcrumb.core.domain.model

import kotlin.jvm.JvmInline

/** UTC milliseconds since the epoch. */
typealias EpochMs = Long

// IDs are random UUID strings.
@JvmInline value class TaskId(val value: String)
@JvmInline value class StepId(val value: String)
@JvmInline value class BrainDumpId(val value: String)
@JvmInline value class FocusSessionId(val value: String)
@JvmInline value class ReminderId(val value: String)
@JvmInline value class TemplateId(val value: String)
@JvmInline value class RoutineId(val value: String)
