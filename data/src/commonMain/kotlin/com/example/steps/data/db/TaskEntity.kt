package com.example.steps.data.db

import androidx.room3.ColumnInfo
import androidx.room3.Entity
import androidx.room3.Index
import androidx.room3.PrimaryKey

/**
 * Table `task` (plan §5.2). S0 skeleton: the FK to `brain_dump` is added with the full schema v1
 * (Phase 1 item 4) together with the other tables.
 */
@Entity(
    tableName = "task",
    indices = [Index(value = ["status", "last_touched_at"])],
)
data class TaskEntity(
    @PrimaryKey val id: String,
    val title: String,
    val notes: String?,
    val status: String,
    @ColumnInfo(name = "status_before_archive") val statusBeforeArchive: String?,
    @ColumnInfo(name = "brain_dump_id") val brainDumpId: String?,
    @ColumnInfo(name = "detail_level") val detailLevel: String,
    @ColumnInfo(name = "template_id") val templateId: String?,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
    @ColumnInfo(name = "last_touched_at") val lastTouchedAt: Long,
    @ColumnInfo(name = "completed_at") val completedAt: Long?,
    @ColumnInfo(name = "archived_at") val archivedAt: Long?,
)
