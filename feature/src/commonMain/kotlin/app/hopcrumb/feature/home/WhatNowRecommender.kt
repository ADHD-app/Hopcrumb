package app.hopcrumb.feature.home

import app.hopcrumb.core.domain.model.BrainWeatherCheckIn
import app.hopcrumb.core.domain.model.EnergyLevel
import app.hopcrumb.core.domain.model.TaskId
import app.hopcrumb.core.domain.model.TaskStatus
import app.hopcrumb.core.domain.usecase.HomeModel
import app.hopcrumb.core.domain.usecase.HomeTaskItem as DomainTaskItem

/**
 * "What now?" — a short, explainable, deterministic shortlist from local task data.
 *
 * Research: the #2 request is "a short priority list, not a wall of tasks" and people freeze when choosing where to
 * start. This is deliberately a small local heuristic (no model call on the UI path): momentum (current step),
 * recency, a gentle reminder and a small effort nudge. Ties break on the stable task id so the result is reproducible.
 * [ideal] is at most three; [baseline] is the one small thing that still counts as a good day. With low energy only
 * the baseline survives, so the card never becomes a wall of tasks on a hard day.
 */
enum class WhatNowAmbition { BASELINE_ONLY, FULL }

/** Stable keys; the UI resolves each to a fixed string from Compose resources. */
enum class WhatNowReason {
    EMPTY, NEXT_STEP_READY, GENTLE_DUE, SHORT_AND_EASY, RECENT_AND_READY, FEW_OPTIONS, LOW_ENERGY_BASELINE,
}

/** One local candidate task. Pure input to [WhatNowRecommender] so ranking is trivially testable. */
data class WhatNowCandidate(
    val id: TaskId,
    val title: String,
    val isInProgress: Boolean,
    val hasNextStep: Boolean,
    /** Remaining effort in minutes; null when unknown. Never used to shame, only to find a small first win. */
    val effortMinutes: Int?,
    val lastTouchedAt: Long,
    val createdAt: Long,
    /** A nudge exists: a gentle time-sensitivity signal, not a red "overdue" badge. */
    val hasReminder: Boolean,
    val isRoutine: Boolean = false,
)

data class RecommendedTask(val id: TaskId, val title: String, val reason: WhatNowReason)

data class WhatNowRecommendation(
    val ideal: List<RecommendedTask>,
    val baseline: RecommendedTask?,
    val reason: WhatNowReason,
    val ambition: WhatNowAmbition,
    /** Optional on-device AI phrasing; null shows only the fixed [reason] string. Never blocks the recommendation. */
    val rationale: String? = null,
) {
    val isEmpty: Boolean get() = baseline == null && ideal.isEmpty()
}

object WhatNowRecommender {
    private const val DAY_MS = 86_400_000L
    private const val MAX_IDEAL = 3

    /**
     * Deterministic ranking. [now] is passed in (not read from a clock) so tests are exact. [checkIn] only changes the
     * ambition: LOW keeps the baseline and drops the ideal list; other levels (and no check-in) show the ideal first.
     */
    fun recommend(
        candidates: List<WhatNowCandidate>,
        checkIn: BrainWeatherCheckIn?,
        now: Long,
    ): WhatNowRecommendation {
        if (candidates.isEmpty()) {
            return WhatNowRecommendation(emptyList(), null, WhatNowReason.EMPTY, WhatNowAmbition.FULL)
        }
        val ambition = if (checkIn?.energy == EnergyLevel.LOW) WhatNowAmbition.BASELINE_ONLY else WhatNowAmbition.FULL

        // Easiest genuinely actionable task: has a next step, small effort, recently touched. Ties on stable id.
        val baselineSource = candidates.minWith(
            compareBy<WhatNowCandidate> { if (it.hasNextStep) 0 else 1 }
                .thenBy { it.effortMinutes ?: Int.MAX_VALUE }
                .thenByDescending { it.lastTouchedAt }
                .thenBy { it.id.value },
        )
        val baseline = RecommendedTask(baselineSource.id, baselineSource.title, reasonFor(baselineSource))

        if (ambition == WhatNowAmbition.BASELINE_ONLY) {
            return WhatNowRecommendation(emptyList(), baseline, WhatNowReason.LOW_ENERGY_BASELINE, ambition)
        }

        val ranked = candidates
            .map { it to score(it, now) }
            .sortedWith(compareByDescending<Pair<WhatNowCandidate, Int>> { it.second }.thenBy { it.first.id.value })
            .map { (candidate, _) -> RecommendedTask(candidate.id, candidate.title, reasonFor(candidate)) }

        val top = ranked.first()
        val overallReason = when {
            candidates.size <= 2 -> WhatNowReason.FEW_OPTIONS
            else -> top.reason
        }
        return WhatNowRecommendation(ranked.take(MAX_IDEAL), baseline, overallReason, ambition)
    }

    /** Maps the local Home model to candidates. Resting and done tasks are intentionally excluded. */
    fun candidatesFrom(model: HomeModel): List<WhatNowCandidate> =
        (listOfNotNull(model.now) + model.todaysRoutines + model.ready + model.toBreakDown)
            .filterNot { it.task.archivedAt != null }
            .map(::candidateFrom)

    private fun candidateFrom(item: DomainTaskItem) = WhatNowCandidate(
        id = item.task.id,
        title = item.task.title,
        isInProgress = item.task.status == TaskStatus.IN_PROGRESS,
        hasNextStep = item.nextStep != null,
        effortMinutes = item.remaining.minutes.takeIf { it > 0 } ?: item.finishMinutes,
        lastTouchedAt = item.task.lastTouchedAt,
        createdAt = item.task.createdAt,
        hasReminder = item.hasReminder,
        isRoutine = item.task.routineId != null,
    )

    /** Higher is a better "start here". All inputs are local, bounded and explainable. */
    private fun score(c: WhatNowCandidate, now: Long): Int {
        var value = when {
            c.isInProgress && c.hasNextStep -> 45 // already moving: the kindest place to resume
            c.hasNextStep -> 18
            c.isInProgress -> 10
            else -> 0
        }
        val daysSinceTouch = ((now - c.lastTouchedAt).coerceAtLeast(0L) / DAY_MS).toInt()
        value += (21 - daysSinceTouch).coerceIn(0, 20)
        if (c.hasReminder) value += 14
        when {
            c.effortMinutes == null -> Unit
            c.effortMinutes <= 10 -> value += 8
            c.effortMinutes <= 25 -> value += 5
            c.effortMinutes <= 60 -> value += 2
            else -> value -= 2
        }
        if (c.isRoutine) value += 3
        return value
    }

    private fun reasonFor(c: WhatNowCandidate): WhatNowReason = when {
        c.isInProgress && c.hasNextStep -> WhatNowReason.NEXT_STEP_READY
        c.hasReminder -> WhatNowReason.GENTLE_DUE
        (c.effortMinutes ?: Int.MAX_VALUE) <= 15 -> WhatNowReason.SHORT_AND_EASY
        else -> WhatNowReason.RECENT_AND_READY
    }
}
