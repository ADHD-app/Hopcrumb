package app.hopcrumb.core.domain.logic

import app.hopcrumb.core.domain.model.SourceGroup
import app.hopcrumb.core.domain.model.StepId
import app.hopcrumb.core.domain.model.StepSource
import app.hopcrumb.core.domain.model.StepStatus.DONE
import app.hopcrumb.core.domain.model.StepStatus.SKIPPED
import app.hopcrumb.core.domain.model.StepStatus.TODO
import app.hopcrumb.core.domain.model.TimingFactors
import app.hopcrumb.core.domain.model.TimingSample
import app.hopcrumb.core.testing.FakeLocalTimeCalculator
import app.hopcrumb.core.testing.Fixtures
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

private fun sample(ratio: Double, at: Long, source: StepSource = StepSource.AI_PLATFORM, estimate: Int = 10) =
    TimingSample(source, estimate, (estimate * 60 * ratio).toInt(), endedAt = at)

private fun samples(n: Int, ratio: Double, source: StepSource = StepSource.AI_PLATFORM, from: Long = 1) =
    (0 until n).map { sample(ratio, from + it, source) }

class TimingModelTest {
    @Test
    fun sevenSamples_giveNoFactor_eightDo() {
        assertTrue(TimingModel.factors(samples(7, 1.5)).isEmpty)
        val f = TimingModel.factors(samples(8, 1.5))
        assertEquals(1.5, f.byGroup[SourceGroup.AI]!!, 1e-9)
        assertEquals(1.5, f.overall!!, 1e-9)
    }

    @Test
    fun samplesUnderTwentySeconds_areIgnored() {
        val quickTaps = (0 until 8).map { TimingSample(StepSource.TEMPLATE, 10, 5, endedAt = 100L + it) }
        assertTrue(TimingModel.factors(quickTaps).isEmpty)
    }

    @Test
    fun theMedian_ignoresOutliers() {
        val list = samples(7, 1.2) + sample(25.0, 50) + sample(0.01, 51)
        assertEquals(1.2, TimingModel.factors(list).overall!!, 0.01)
    }

    @Test
    fun theFactor_isClampedAtBothEnds() {
        assertEquals(3.0, TimingModel.factors(samples(8, 6.0)).overall!!, 1e-9)
        assertEquals(0.5, TimingModel.factors(samples(8, 0.2)).overall!!, 1e-9)
    }

    @Test
    fun onlyTheNewestThirty_count() {
        val old = samples(30, 3.0, from = 1)
        val recent = samples(30, 1.0, from = 1_000)
        assertEquals(1.0, TimingModel.factors(old + recent).overall!!, 1e-9)
    }

    @Test
    fun aGroupWithTooFewSamples_fallsBackToTheOverallFactor() {
        val list = samples(8, 2.0, StepSource.TEMPLATE) + samples(3, 1.0, StepSource.MANUAL, from = 100)
        val f = TimingModel.factors(list)
        assertEquals(2.0, f.factorFor(StepSource.TEMPLATE)!!, 1e-9)
        assertNull(f.byGroup[SourceGroup.OWN])
        assertEquals(f.overall, f.factorFor(StepSource.MANUAL))
    }

    @Test
    fun bothAiTiers_learnTogether() {
        val list = samples(4, 1.5, StepSource.AI_PLATFORM) + samples(4, 1.5, StepSource.AI_LOCAL, from = 50)
        assertEquals(1.5, TimingModel.factors(list).byGroup[SourceGroup.AI]!!, 1e-9)
    }

    @Test
    fun samplesBeforeAReset_areIgnored() {
        val list = samples(8, 2.0, from = 1) + samples(3, 1.0, from = 500)
        assertTrue(TimingModel.factors(list, since = 100).isEmpty)
    }
}

class EstimateAdjusterTest {
    private val f15 = TimingFactors(overall = 1.5)

    @Test
    fun aTenMinuteStep_withFactor1_5_showsFifteen() {
        assertEquals(Estimate(15, 10, learned = true), EstimateAdjuster.adjust(10, StepSource.TEMPLATE, f15))
    }

    @Test
    fun rounding_isToTheMinuteUnderTen_andToFiveFromTen() {
        assertEquals(6, EstimateAdjuster.adjust(4, StepSource.MANUAL, f15)!!.minutes) // 6.0
        assertEquals(10, EstimateAdjuster.adjust(7, StepSource.MANUAL, TimingFactors(overall = 1.4))!!.minutes) // 9.8 → 10
        assertEquals(20, EstimateAdjuster.adjust(12, StepSource.MANUAL, f15)!!.minutes) // 18 → 20
        assertEquals(180, EstimateAdjuster.adjust(150, StepSource.MANUAL, TimingFactors(overall = 3.0))!!.minutes)
        assertEquals(1, EstimateAdjuster.adjust(1, StepSource.MANUAL, TimingFactors(overall = 0.5))!!.minutes)
    }

    @Test
    fun noFactor_orTheSameValue_hasNoMarker() {
        assertEquals(Estimate(10, 10, learned = false), EstimateAdjuster.adjust(10, StepSource.MANUAL, TimingFactors.NONE))
        assertFalse(EstimateAdjuster.adjust(10, StepSource.MANUAL, TimingFactors(overall = 1.1))!!.learned) // 11 → 10
        assertNull(EstimateAdjuster.adjust(null, StepSource.MANUAL, f15))
    }

    @Test
    fun theTimer_usesTheAdjustedEstimate_stillClamped() {
        assertEquals(15 * 60, EstimateAdjuster.plannedSec(Fixtures.step(estimateMin = 10), f15))
        assertEquals(60 * 60, EstimateAdjuster.plannedSec(Fixtures.step(estimateMin = 50), f15))
        assertEquals(5 * 60, EstimateAdjuster.plannedSec(Fixtures.step(estimateMin = null), f15))
    }

    @Test
    fun remaining_countsMissingEstimatesAsFive_onlyWhenSomeStepHasOne() {
        val mixed = listOf(
            Fixtures.step(position = 0, status = DONE, estimateMin = 10),
            Fixtures.step(position = 1, estimateMin = 10),
            Fixtures.step(position = 2, estimateMin = null),
            Fixtures.step(position = 3, status = SKIPPED, estimateMin = 4),
        )
        assertEquals(15 + 5 + 6, EstimateAdjuster.remainingMinutes(mixed, f15))
        val none = listOf(Fixtures.step(position = 0, estimateMin = null))
        assertNull(EstimateAdjuster.remainingMinutes(none, f15))
    }

    @Test
    fun remaining_usesTheLiveTimerForTheCurrentStep_andZeroInOvertime() {
        val steps = listOf(Fixtures.step(position = 0, estimateMin = 10), Fixtures.step(position = 1, estimateMin = 10))
        val current = StepId("t1-s0")
        assertEquals(4 + 10, EstimateAdjuster.remainingMinutes(steps, TimingFactors.NONE, current, currentRemainingSec = 200))
        assertEquals(0 + 10, EstimateAdjuster.remainingMinutes(steps, TimingFactors.NONE, current, currentRemainingSec = -90))
    }

    @Test
    fun doneFraction_weighsStepsByTheirTime() {
        val steps = listOf(
            Fixtures.step(position = 0, status = DONE, estimateMin = 10),
            Fixtures.step(position = 1, status = TODO, estimateMin = 30),
        )
        assertEquals(0.25f, EstimateAdjuster.doneFraction(steps, TimingFactors.NONE)!!, 1e-6f)
    }

    @Test
    fun stepTotals_useTheLearnedMinutes() {
        val steps = listOf(Fixtures.step(position = 0, estimateMin = 10, source = StepSource.TEMPLATE), Fixtures.step(position = 1, estimateMin = null))
        assertEquals(RemainingTime(15, hasUnknown = true, learned = true), StepRules.totalMinutes(steps, f15))
        assertEquals(RemainingTime(10, hasUnknown = true, learned = false), StepRules.totalMinutes(steps))
    }
}

class FinishTimeTest {
    private val clock = FakeLocalTimeCalculator()

    @Test
    fun roundsToTheNearestFiveMinutes() {
        val now = FakeLocalTimeCalculator.at(hour = 16, minute = 11)
        val t = FinishTimeCalculator.of(now, 23, clock)!! // 16:34 → 16:35
        assertEquals(16 * 60 + 35, t.minuteOfDay)
        assertFalse(t.tomorrow)
    }

    @Test
    fun pastMidnight_isTomorrow() {
        val now = FakeLocalTimeCalculator.at(hour = 23, minute = 50)
        val t = FinishTimeCalculator.of(now, 25, clock)!!
        assertEquals(15, t.minuteOfDay)
        assertTrue(t.tomorrow)
        assertEquals("00:15", FinishTimeCalculator.clockText(t.minuteOfDay, is24Hour = true))
        assertEquals("12:15 AM", FinishTimeCalculator.clockText(t.minuteOfDay, is24Hour = false))
    }

    @Test
    fun clockText_in12And24Hours() {
        assertEquals("16:35", FinishTimeCalculator.clockText(16 * 60 + 35, is24Hour = true))
        assertEquals("4:35 PM", FinishTimeCalculator.clockText(16 * 60 + 35, is24Hour = false))
        assertEquals("12:00 PM", FinishTimeCalculator.clockText(12 * 60, is24Hour = false))
        assertEquals("09:05", FinishTimeCalculator.clockText(9 * 60 + 5, is24Hour = true))
    }

    @Test
    fun unknown_zero_orOverEightHours_showsNothing() {
        val now = FakeLocalTimeCalculator.at(hour = 9)
        assertNull(FinishTimeCalculator.of(now, null, clock))
        assertNull(FinishTimeCalculator.of(now, 0, clock))
        assertNull(FinishTimeCalculator.of(now, 8 * 60 + 1, clock))
        assertEquals(17 * 60, FinishTimeCalculator.of(now, 8 * 60, clock)!!.minuteOfDay)
    }
}
