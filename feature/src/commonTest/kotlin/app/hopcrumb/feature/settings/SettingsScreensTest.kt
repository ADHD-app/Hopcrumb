@file:Suppress("UnusedImport")

package app.hopcrumb.feature.settings

import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import app.hopcrumb.core.domain.model.AiPreference
import app.hopcrumb.core.domain.model.CelebrationLevel
import app.hopcrumb.core.domain.model.DetailLevel
import app.hopcrumb.core.domain.model.ThemeMode
import app.hopcrumb.feature.testing.EventRecorder
import app.hopcrumb.feature.testing.UiTest
import app.hopcrumb.feature.testing.setThemedContent
import app.hopcrumb.feature.testing.uiTest
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class SettingsScreensTest : UiTest() {

    @Test
    fun home_everyRowEmits() = uiTest {
        val events = EventRecorder<SettingsHomeEvent>()
        setThemedContent { SettingsHomeScreen(SettingsSamples.home, events) }

        onNodeWithTag("settings_screen").assertIsDisplayed()
        listOf("ai", "notifications", "appearance", "data", "plus", "how_it_works", "about").forEach {
            onNodeWithTag("settings_row_$it").performScrollTo().performClick()
        }
        onNodeWithTag("settings_back_button").performClick()

        assertEquals(
            listOf<SettingsHomeEvent>(
                SettingsHomeEvent.OpenAi,
                SettingsHomeEvent.OpenNotifications,
                SettingsHomeEvent.OpenAppearance,
                SettingsHomeEvent.OpenData,
                SettingsHomeEvent.OpenPlus,
                SettingsHomeEvent.OpenHowItWorks,
                SettingsHomeEvent.OpenAbout,
                SettingsHomeEvent.Back,
            ),
            events.events,
        )
    }

    @Test
    fun ai_noneState_disabledModesWithReasons() = uiTest {
        val events = EventRecorder<SettingsAiEvent>()
        setThemedContent { SettingsAiScreen(SettingsSamples.aiNone, events) }

        onNodeWithTag("settings_ai_screen").assertIsDisplayed()
        onNodeWithTag("settings_ai_current").assertIsDisplayed()
        onNodeWithTag("settings_ai_mode_platform").assertIsNotEnabled()
        onNodeWithTag("settings_ai_mode_off").performScrollTo().performClick()
        onNodeWithTag("settings_ai_builtin_card").performScrollTo().assertIsDisplayed()
        onNodeWithTag("settings_ai_helper_card").performScrollTo().assertIsDisplayed()

        assertEquals(listOf<SettingsAiEvent>(SettingsAiEvent.SelectMode(AiPreference.OFF)), events.events)
    }

    @Test
    fun ai_downloading_pauseEmits() = uiTest {
        val events = EventRecorder<SettingsAiEvent>()
        setThemedContent { SettingsAiScreen(SettingsSamples.aiDownloading, events) }

        onNodeWithTag("settings_ai_pause_button").performScrollTo().performClick()

        assertEquals(listOf<SettingsAiEvent>(SettingsAiEvent.PauseHelper), events.events)
    }

    @Test
    fun notifications_switchesAndTimesEmit() = uiTest {
        val events = EventRecorder<SettingsNotificationsEvent>()
        setThemedContent { SettingsNotificationsScreen(SettingsSamples.notificationsOff, events) }

        onNodeWithTag("settings_notifications_screen").assertIsDisplayed()
        onNodeWithTag("settings_notifications_off_notice").assertIsDisplayed()
        onNodeWithTag("settings_checkin_switch").performScrollTo().performClick()
        onNodeWithTag("settings_quiet_start_row").performScrollTo().performClick()
        onNodeWithTag("settings_vibration_switch").performScrollTo().performClick()

        assertEquals(
            listOf<SettingsNotificationsEvent>(
                SettingsNotificationsEvent.SetDailyCheckIn(false),
                SettingsNotificationsEvent.EditTime(NotificationTimeField.QUIET_START),
                SettingsNotificationsEvent.SetVibration(false),
            ),
            events.events,
        )
    }

    @Test
    fun appearance_choicesEmit() = uiTest {
        val events = EventRecorder<SettingsAppearanceEvent>()
        setThemedContent { SettingsAppearanceScreen(SettingsSamples.appearance, events) }

        onNodeWithTag("settings_appearance_screen").assertIsDisplayed()
        onNodeWithTag("settings_theme_dark").performScrollTo().performClick()
        onNodeWithTag("settings_celebration_subtle").performScrollTo().performClick()
        onNodeWithTag("settings_timer_digits_switch").performScrollTo().performClick()
        onNodeWithTag("settings_real_times_switch").performScrollTo().performClick()
        onNodeWithTag("settings_time_cues_switch").performScrollTo().performClick()
        onNodeWithTag("settings_reset_timing_button").performScrollTo().performClick()
        onNodeWithTag("settings_detail_tinier").performScrollTo().performClick()
        onNodeWithTag("settings_locked_themes").performScrollTo().performClick()

        assertEquals(
            listOf<SettingsAppearanceEvent>(
                SettingsAppearanceEvent.SetTheme(ThemeMode.DARK),
                SettingsAppearanceEvent.SetCelebration(CelebrationLevel.SUBTLE),
                SettingsAppearanceEvent.SetShowTimerDigits(false),
                SettingsAppearanceEvent.SetUseRealTimes(false),
                SettingsAppearanceEvent.SetTimeCues(true),
                SettingsAppearanceEvent.ResetTiming,
                SettingsAppearanceEvent.SetDefaultDetail(DetailLevel.TINIER),
                SettingsAppearanceEvent.OpenLocked(LockedAppearanceItem.THEMES),
            ),
            events.events,
        )
    }

    @Test
    fun data_exportsNumbersAndDelete() = uiTest {
        val events = EventRecorder<SettingsDataEvent>()
        setThemedContent { SettingsDataScreen(SettingsSamples.data, events) }

        onNodeWithTag("settings_data_screen").assertIsDisplayed()
        onNodeWithTag("settings_export_json_button").performScrollTo().performClick()
        onNodeWithTag("settings_export_markdown_button").performScrollTo().performClick()
        onNodeWithTag("settings_import_button").performScrollTo().performClick()
        onNodeWithTag("settings_storage").performScrollTo().assertIsDisplayed()
        onNodeWithTag("settings_numbers").performScrollTo().assertIsDisplayed()
        onNodeWithTag("settings_copy_summary_button").performScrollTo().performClick()
        onNodeWithTag("settings_delete_all_button").performScrollTo().performClick()

        assertEquals(
            listOf<SettingsDataEvent>(
                SettingsDataEvent.ExportJson,
                SettingsDataEvent.ExportMarkdown,
                SettingsDataEvent.Import,
                SettingsDataEvent.CopySummary,
                SettingsDataEvent.DeleteAll,
            ),
            events.events,
        )
    }

    @Test
    fun data_importShowsWhatWasAdded_andDisablesTheButtonWhileReading() = uiTest {
        var state by mutableStateOf(SettingsSamples.data.copy(import = ImportStatus.Importing))
        setThemedContent { SettingsDataScreen(state, EventRecorder()) }
        onNodeWithTag("settings_import_button").performScrollTo().assertIsNotEnabled()
        onNodeWithTag("settings_import_status").assertTextEquals("Reading your file…")

        state = state.copy(import = ImportStatus.Done(tasks = 12, brainDumps = 3, templates = 1))
        onNodeWithTag("settings_import_button").assertIsEnabled()
        onNodeWithTag("settings_import_status").assertTextEquals("Imported. New tasks: 12 · Brain dumps: 3 · Templates: 1")

        state = state.copy(import = ImportStatus.NotAnExport)
        onNodeWithTag("settings_import_status")
            .assertTextEquals("That isn't a Hopcrumb JSON export. Pick the .json file from “Export everything”.")
    }

    @Test
    fun data_deleteNeedsTwoConfirmations() = uiTest {
        val events = EventRecorder<SettingsDataEvent>()
        setThemedContent { SettingsDataScreen(SettingsSamples.dataConfirmFirst, events) }
        onNodeWithTag("settings_delete_confirm_1_button").performClick()
        onNodeWithTag("settings_delete_cancel_button").performClick()
        assertEquals(listOf<SettingsDataEvent>(SettingsDataEvent.ConfirmDeleteFirst, SettingsDataEvent.CancelDelete), events.events)
    }

    @Test
    fun data_secondConfirmation() = uiTest {
        val events = EventRecorder<SettingsDataEvent>()
        setThemedContent { SettingsDataScreen(SettingsSamples.dataConfirmSecond, events) }
        onNodeWithTag("settings_delete_confirm_2_button").performClick()
        assertEquals(listOf<SettingsDataEvent>(SettingsDataEvent.ConfirmDeleteSecond), events.events)
    }

    @Test
    fun about_rowsEmit() = uiTest {
        val events = EventRecorder<AboutEvent>()
        setThemedContent { AboutScreen(SettingsSamples.about, events) }

        onNodeWithTag("about_screen").assertIsDisplayed()
        onNodeWithTag("about_privacy").assertIsDisplayed()
        onNodeWithTag("about_disclaimer").performScrollTo().assertIsDisplayed()
        onNodeWithTag("about_crisis_button").performScrollTo().performClick()
        onNodeWithTag("about_how_it_works_row").performScrollTo().performClick()
        onNodeWithTag("about_licences_row").performScrollTo().performClick()
        onNodeWithTag("about_feedback_row").performScrollTo().performClick()
        onNodeWithTag("about_rate_row").performScrollTo().performClick()
        onNodeWithTag("about_version").performScrollTo().assertIsDisplayed()

        assertEquals(
            listOf<AboutEvent>(
                AboutEvent.OpenCrisisResources,
                AboutEvent.OpenHowItWorks,
                AboutEvent.OpenLicences,
                AboutEvent.SendFeedback,
                AboutEvent.RateApp,
            ),
            events.events,
        )
    }

    @Test
    fun licences_toggleEntry() = uiTest {
        val events = EventRecorder<LicencesEvent>()
        setThemedContent { LicencesScreen(SettingsSamples.licencesExpanded, events) }

        onNodeWithTag("licences_screen").assertIsDisplayed()
        onNodeWithTag("licences_text_1").assertIsDisplayed()
        onNodeWithTag("licences_row_0").performClick()

        assertEquals(listOf<LicencesEvent>(LicencesEvent.ToggleEntry("compose")), events.events)
    }
}
