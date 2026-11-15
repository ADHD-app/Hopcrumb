package app.hopcrumb.core.domain.logic

import app.hopcrumb.core.domain.model.EpochMs
import app.hopcrumb.core.domain.model.SourceGroup
import app.hopcrumb.core.domain.model.TimingFactors
import app.hopcrumb.core.domain.model.TimingSample

/**
 * Learns how long steps really take (docs/plans/TIME_BLINDNESS.md D1–D4). Pure: samples in, factors out.
 *
 * - A sample's ratio is `activeSec / (estimateMin × 60)`. Samples under [MIN_ACTIVE_SEC] are "I already did this"
 *   taps and are ignored (D2).
 * - Per source group: the median ratio of the newest [WINDOW] samples, clamped to [MIN_FACTOR]..[MAX_FACTOR], only
 *   with at least [MIN_SAMPLES]. `overall` is the same over the newest [WINDOW] samples of every group (D3).
 */
object TimingModel {
    const val WINDOW: Int = 30
    const val MIN_SAMPLES: Int = 8
    const val MIN_ACTIVE_SEC: Int = 20
    const val MIN_FACTOR: Double = 0.5
    const val MAX_FACTOR: Double = 3.0

    /** [samples] in any order; [since] drops samples that ended at or before "Reset my timing". */
    fun factors(samples: List<TimingSample>, since: EpochMs = 0L): TimingFactors {
        val usable = samples
            .filter { it.endedAt > since && it.estimateMin > 0 && it.activeSec >= MIN_ACTIVE_SEC }
            .sortedByDescending { it.endedAt }
        val byGroup = usable.groupBy { SourceGroup.of(it.source) }
            .mapNotNull { (group, list) -> factorOf(list)?.let { group to it } }
            .toMap()
        return TimingFactors(byGroup = byGroup, overall = factorOf(usable))
    }

    /** Median of an unsorted list; the mean of the two middle values for an even count. */
    fun median(values: List<Double>): Double {
        require(values.isNotEmpty()) { "median of nothing" }
        val sorted = values.sorted()
        val mid = sorted.size / 2
        return if (sorted.size % 2 == 1) sorted[mid] else (sorted[mid - 1] + sorted[mid]) / 2
    }

    private fun factorOf(newestFirst: List<TimingSample>): Double? {
        val window = newestFirst.take(WINDOW)
        if (window.size < MIN_SAMPLES) return null
        val ratios = window.map { it.activeSec / (it.estimateMin * 60.0) }
        return median(ratios).coerceIn(MIN_FACTOR, MAX_FACTOR)
    }
}
