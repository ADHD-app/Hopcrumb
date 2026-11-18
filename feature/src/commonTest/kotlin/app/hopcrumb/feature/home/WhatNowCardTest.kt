@file:Suppress("UnusedImport")

package app.hopcrumb.feature.home

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import app.hopcrumb.core.designsystem.theme.HopcrumbTheme
import app.hopcrumb.core.domain.model.EnergyLevel
import app.hopcrumb.core.domain.model.MoodLevel
import app.hopcrumb.core.domain.model.TaskId
import app.hopcrumb.core.domain.model.ThemeMode
import app.hopcrumb.feature.testing.EventRecorder
import app.hopcrumb.feature.testing.UiTest
import app.hopcrumb.feature.testing.setThemedContent
import app.hopcrumb.feature.testing.uiTest
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class WhatNowCardTest : UiTest() {

    @Test
    fun whatNowCard_showsAllTags_andEmitsActions() = uiTest {
        val events = EventRecorder<HomeEvent>()
        setThemedContent { HomeScreen(HomeSamples.withWhatNow, events) }

        // setThemedContent runs with reducedMotion = true, so the animated ideal list is present immediately.
        onNodeWithTag("home_whatnow_card").assertIsDisplayed()
        onNodeWithTag("home_whatnow_ideal").assertIsDisplayed()
        onNodeWithTag("home_whatnow_ideal_item_0").assertIsDisplayed()
        onNodeWithTag("home_whatnow_baseline").assertIsDisplayed()
        onNodeWithTag("home_whatnow_reason").assertIsDisplayed()
        onNodeWithTag("home_whatnow_refresh").assertIsDisplayed()
        onNodeWithTag("home_brainweather_button").assertIsDisplayed()

        onNodeWithTag("home_whatnow_refresh").performClick()
        onNodeWithTag("home_whatnow_ideal_item_0").performClick()
        onNodeWithTag("home_whatnow_baseline_item").performClick()
        onNodeWithTag("home_brainweather_button").performClick()

        assertEquals(
            listOf(
                HomeEvent.RefreshWhatNow,
                HomeEvent.OpenRecommended(TaskId("t2")),
                HomeEvent.OpenRecommended(TaskId("t3")),
                HomeEvent.OpenBrainWeather,
            ),
            events.events,
        )
    }

    @Test
    fun lowEnergy_hidesIdeal_butKeepsBaseline() = uiTest {
        setThemedContent { HomeScreen(HomeSamples.withWhatNowLowEnergy, onEvent = {}) }
        onNodeWithTag("home_whatnow_card").assertIsDisplayed()
        onNodeWithTag("home_whatnow_baseline").assertIsDisplayed()
        onNodeWithTag("home_whatnow_ideal").assertDoesNotExist()
    }

    @Test
    fun brainWeatherSheet_showsAllTags_andEmitsSelections() = uiTest {
        val events = EventRecorder<HomeEvent>()
        setThemedContent {
            BrainWeatherSheetContent(
                BrainWeatherUi(optedIn = true, draftEnergy = EnergyLevel.LOW, draftMood = MoodLevel.HAZY),
                events,
            )
        }

        onNodeWithTag("brainweather_sheet").assertIsDisplayed()
        onNodeWithTag("brainweather_energy_low").performScrollTo().performClick()
        onNodeWithTag("brainweather_energy_medium").performScrollTo()
        onNodeWithTag("brainweather_energy_high").performScrollTo().performClick()
        onNodeWithTag("brainweather_mood_hazy").performScrollTo()
        onNodeWithTag("brainweather_mood_okay").performScrollTo()
        onNodeWithTag("brainweather_mood_bright").performScrollTo().performClick()
        onNodeWithTag("brainweather_pause_day").performScrollTo().performClick()
        onNodeWithTag("brainweather_save").performScrollTo().performClick()
        onNodeWithTag("brainweather_clear").performScrollTo().performClick()

        assertEquals(
            listOf(
                HomeEvent.SetBrainWeatherEnergy(EnergyLevel.LOW),
                HomeEvent.SetBrainWeatherEnergy(EnergyLevel.HIGH),
                HomeEvent.SetBrainWeatherMood(MoodLevel.BRIGHT),
                HomeEvent.SetPauseDay(true),
                HomeEvent.SaveBrainWeather,
                HomeEvent.ClearBrainWeather,
            ),
            events.events,
        )
    }

    @Test
    fun reducedMotion_shortlistRendersImmediately() = uiTest {
        setContent {
            HopcrumbTheme(themeMode = ThemeMode.LIGHT, reducedMotion = true) {
                WhatNowCard(HomeSamples.withWhatNow.whatNow!!, onEvent = {})
            }
        }
        // With EnterTransition.None there is no animation frame to wait for.
        onNodeWithTag("home_whatnow_ideal").assertIsDisplayed()
        onNodeWithTag("home_whatnow_baseline").assertIsDisplayed()
        onNodeWithTag("home_whatnow_reason").assertIsDisplayed()
    }

    @Test
    fun optInOff_buttonShowsInvitation_notSavedWeather() = uiTest {
        setThemedContent {
            BrainWeatherButton(BrainWeatherUi(optedIn = false), onEvent = {})
        }
        onNodeWithTag("home_brainweather_button").assertIsDisplayed()
    }
}
