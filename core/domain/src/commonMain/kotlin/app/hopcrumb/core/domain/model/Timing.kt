package app.hopcrumb.core.domain.model

/**
 * Where a step came from, for learning estimates (docs/plans/TIME_BLINDNESS.md D3): both AI tiers write steps the
 * same way, so they learn together.
 */
enum class SourceGroup {
    AI, TEMPLATE, OWN;

    companion object {
        fun of(source: StepSource): SourceGroup = when (source) {
            StepSource.AI_PLATFORM, StepSource.AI_LOCAL -> AI
            StepSource.TEMPLATE -> TEMPLATE
            StepSource.MANUAL -> OWN
        }
    }
}

/**
 * One finished step with a guess (D1): its source, the estimate the user saw, and the real time the Focus timer ran
 * for it, summed over all its runs.
 */
data class TimingSample(
    val source: StepSource,
    val estimateMin: Int,
    val activeSec: Int,
    val endedAt: EpochMs,
)

/**
 * How long steps really take this person, as a multiplier on the first guess (1.5 = "about 1.5× the guess").
 * Computed on the phone, never shown as a score and never compared over time (v2 plan §3.1 item 2).
 */
data class TimingFactors(
    val byGroup: Map<SourceGroup, Double> = emptyMap(),
    /** The factor over all groups, used for a group with too few samples of its own. */
    val overall: Double? = null,
) {
    fun factorFor(source: StepSource): Double? = byGroup[SourceGroup.of(source)] ?: overall

    val isEmpty: Boolean get() = byGroup.isEmpty() && overall == null

    companion object {
        val NONE = TimingFactors()
    }
}
