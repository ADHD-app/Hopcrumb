package com.example.steps.data.db

import com.example.steps.core.domain.model.BrainDumpId
import com.example.steps.core.domain.model.DetailLevel
import com.example.steps.core.domain.model.Task
import com.example.steps.core.domain.model.TaskId
import com.example.steps.core.domain.model.TaskStatus
import com.example.steps.core.domain.model.TemplateId

// Enums are stored as their `name` (TEXT), plan §5.2.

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
)
