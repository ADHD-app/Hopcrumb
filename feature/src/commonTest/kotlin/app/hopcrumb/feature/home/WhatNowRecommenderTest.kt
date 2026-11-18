package app.hopcrumb.feature.home

import app.hopcrumb.core.domain.model.BrainWeatherCheckIn
import app.hopcrumb.core.domain.model.EnergyLevel
import app.hopcrumb.core.domain.model.MoodLevel
import app.hopcrumb.core.domain.model.TaskId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Pure, deterministic ranking. No clock, no coroutines, no UI. */
class WhatNowRecommenderTest {
    private val now = 1_700_000_000_000L

    private fun candidate(
        id: String,
        title: String = id,
        inProgress: Boolean = false,
        nextStep: Boolean = false,
        effort: Int? = 20,
        touchedAgoDays: Long = 0,
        reminder: Boolean = false,
        routine: Boolean = false,
    ) = WhatNowCandidate(
        id = TaskId(id),
        title = title,
        isInProgress = inProgress,
        hasNextStep = nextStep,
        effortMinutes = effort,
        lastTouchedAt = now - touchedAgoDays * 86_400_000L,
        createdAt = now - touchedAgoDays * 86_400_000L,
        hasReminder = reminder,
        isRoutine = routine,
    )

    @Test
    fun emptyTaskList_yieldsNothing() {
        val rec = WhatNowRecommender.recommend(emptyList(), null, now)
        assertTrue(rec.isEmpty)
        assertTrue(rec.ideal.isEmpty())
        assertNull(rec.baseline)
        assertEquals(WhatNowReason.EMPTY, rec.reason)
        assertEquals(WhatNowAmbition.FULL, rec.ambition)
    }

    @Test
    fun allDone_noOpenCandidates_yieldsNothing() {
        // The caller passes only open tasks; an all-done Home therefore supplies an empty candidate list.
        val rec = WhatNowRecommender.recommend(emptyList(), BrainWeatherCheckIn(EnergyLevel.HIGH, MoodLevel.BRIGHT), now)
        assertTrue(rec.isEmpty)
        assertEquals(WhatNowReason.EMPTY, rec.reason)
    }

    @Test
    fun deterministic_tiesBreakOnStableId() {
        val a = candidate("a", effort = 20, touchedAgoDays = 1)
        val b = candidate("b", effort = 20, touchedAgoDays = 1)
        val first = WhatNowRecommender.recommend(listOf(b, a), null, now)
        val second = WhatNowRecommender.recommend(listOf(a, b), null, now)
        assertEquals(first.ideal.map { it.id }, second.ideal.map { it.id })
        assertEquals(TaskId("a"), first.ideal.first().id)
    }

    @Test
    fun inProgressWithNextStep_ranksFirst() {
        val moving = candidate("moving", inProgress = true, nextStep = true, effort = 60)
        val freshButIdle = candidate("idle", effort = 5, touchedAgoDays = 0)
        val rec = WhatNowRecommender.recommend(listOf(freshButIdle, moving), null, now)
        assertEquals(TaskId("moving"), rec.ideal.first().id)
        assertEquals(WhatNowReason.NEXT_STEP_READY, rec.ideal.first().reason)
    }

    @Test
    fun reminderAddsGentleUrgency() {
        val nudged = candidate("nudged", effort = 60, reminder = true, touchedAgoDays = 3)
        val sameWithout = candidate("plain", effort = 60, touchedAgoDays = 3)
        val rec = WhatNowRecommender.recommend(listOf(sameWithout, nudged), null, now)
        assertEquals(TaskId("nudged"), rec.ideal.first().id)
        assertEquals(WhatNowReason.GENTLE_DUE, rec.ideal.first().reason)
    }

    @Test
    fun recencyBreaksEqualScores_inFavourOfRecentlyTouched() {
        val older = candidate("older", touchedAgoDays = 10)
        val newer = candidate("newer", touchedAgoDays = 0)
        val rec = WhatNowRecommender.recommend(listOf(older, newer), null, now)
        assertEquals(TaskId("newer"), rec.ideal.first().id)
    }

    @Test
    fun idealIsCappedAtThree_baselineIsSmallestActionable() {
        val candidates = listOf(
            candidate("big", effort = 180),
            candidate("tiny", nextStep = true, effort = 3),
            candidate("mid", effort = 20),
            candidate("small", effort = 8),
        )
        val rec = WhatNowRecommender.recommend(candidates, null, now)
        assertEquals(3, rec.ideal.size)
        assertNotNull(rec.baseline)
        assertEquals(TaskId("tiny"), rec.baseline!!.id)
        assertEquals(WhatNowReason.SHORT_AND_EASY, rec.baseline!!.reason)
    }

    @Test
    fun lowEnergy_baselineOnly_withGentleReason() {
        val candidates = listOf(candidate("a", effort = 10), candidate("b", effort = 30))
        val rec = WhatNowRecommender.recommend(candidates, BrainWeatherCheckIn(EnergyLevel.LOW, MoodLevel.HAZY), now)
        assertEquals(WhatNowAmbition.BASELINE_ONLY, rec.ambition)
        assertTrue(rec.ideal.isEmpty())
        assertNotNull(rec.baseline)
        assertEquals(WhatNowReason.LOW_ENERGY_BASELINE, rec.reason)
    }

    @Test
    fun highEnergy_idealFirst_baselineStillPresent() {
        val candidates = listOf(candidate("a", effort = 10), candidate("b", effort = 30), candidate("c", effort = 45))
        val rec = WhatNowRecommender.recommend(candidates, BrainWeatherCheckIn(EnergyLevel.HIGH, MoodLevel.BRIGHT), now)
        assertEquals(WhatNowAmbition.FULL, rec.ambition)
        assertEquals(3, rec.ideal.size)
        assertNotNull(rec.baseline)
        assertTrue(rec.ideal.isNotEmpty())
    }

    @Test
    fun mediumEnergy_keepsFullAmbition() {
        val rec = WhatNowRecommender.recommend(listOf(candidate("a")), BrainWeatherCheckIn(EnergyLevel.MEDIUM, MoodLevel.OKAY), now)
        assertEquals(WhatNowAmbition.FULL, rec.ambition)
        assertEquals(1, rec.ideal.size)
    }
}
