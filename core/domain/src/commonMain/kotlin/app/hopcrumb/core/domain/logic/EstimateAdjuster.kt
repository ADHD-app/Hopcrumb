package app.hopcrumb.core.domain.logic

import app.hopcrumb.core.domain.model.Step
import app.hopcrumb.core.domain.model.StepId
import app.hopcrumb.core.domain.model.StepSource
import app.hopcrumb.core.domain.model.StepStatus
import app.hopcrumb.core.domain.model.TimingFactors
import kotlin.math.roundToInt

/**
 * A step's time as shown: [minutes] is what the chip, totals and the timer use; [guess] is what was typed or
 * generated. [learned] is true when the two differ because of the user's real times (the chip's "≈ you" marker).
 */
data class Estimate(val minutes: Int, val guess: Int, val learned: Boolean)

/** Applies [TimingFactors] to estimates (docs/plans/TIME_BLINDNESS.md D5, D6, D8). */
object EstimateAdjuster {
    const val MAX_MINUTES: Int = 180

    /** Null without a guess. Rounded: under 10 → nearest minute, 10 and over → nearest 5; 1..180 (D5). */
    fun adjust(estimateMin: Int?, source: StepSource, factors: TimingFactors): Estimate? {
        val guess = estimateMin ?: return null
        val factor = factors.factorFor(source) ?: return Estimate(guess, guess, learned = false)
        val minutes = round(guess * factor)
        return Estimate(minutes, guess, learned = minutes != guess)
    }

    fun adjust(step: Step, factors: TimingFactors): Estimate? = adjust(step.estimateMin, step.source, factors)

    /** The Focus timer length for [step]: the adjusted estimate, clamped to 2..60 min, 5 min without one (D6). */
    fun plannedSec(step: Step, factors: TimingFactors): Int = FocusTimerEngine.plannedSecFor(adjust(step, factors)?.minutes)

    /**
     * Minutes left on a task (D8): the adjusted estimates of the steps not done. A step without an estimate counts as
     * the timer default (5 min), but only when some step of the task has an estimate; with none, null. The step
     * running in Focus ([currentStepId]) counts as its live timer, 0 once in overtime.
     */
    fun remainingMinutes(
        steps: List<Step>,
        factors: TimingFactors,
        currentStepId: StepId? = null,
        currentRemainingSec: Int? = null,
    ): Int? {
        if (steps.none { it.estimateMin != null }) return null
        return steps.filter { it.status != StepStatus.DONE }.sumOf { step ->
            if (step.id == currentStepId && currentRemainingSec != null) {
                (currentRemainingSec.coerceAtLeast(0) + 59) / 60
            } else {
                adjust(step, factors)?.minutes ?: FocusTimerEngine.DEFAULT_STEP_MINUTES
            }
        }
    }

    /** Share of the task's time already done (0..1), for the Home time-left bar; null without estimates. */
    fun doneFraction(steps: List<Step>, factors: TimingFactors): Float? {
        if (steps.none { it.estimateMin != null }) return null
        val minutes = steps.map { (adjust(it, factors)?.minutes ?: FocusTimerEngine.DEFAULT_STEP_MINUTES) to it.status }
        val total = minutes.sumOf { it.first }
        if (total <= 0) return null
        return minutes.filter { it.second == StepStatus.DONE }.sumOf { it.first }.toFloat() / total
    }

    private fun round(raw: Double): Int {
        val minutes = if (raw < 10.0) raw.roundToInt() else (raw / 5.0).roundToInt() * 5
        return minutes.coerceIn(1, MAX_MINUTES)
    }
}
