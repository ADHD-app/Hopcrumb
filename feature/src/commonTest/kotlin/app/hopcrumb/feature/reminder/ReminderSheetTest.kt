@file:Suppress("UnusedImport")

package app.hopcrumb.feature.reminder

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import app.hopcrumb.feature.testing.EventRecorder
import app.hopcrumb.feature.testing.UiTest
import app.hopcrumb.feature.testing.setThemedContent
import app.hopcrumb.feature.testing.uiTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class ReminderSheetTest : UiTest() {

    @Test
    fun none_fourChoicesAndPermissionLine() = uiTest {
        val events = EventRecorder<ReminderEvent>()
        setThemedContent { ReminderSheetContent(ReminderSamples.none, events) }

        onNodeWithTag("reminder_sheet").assertIsDisplayed()
        onNodeWithTag("reminder_permission_line").assertIsDisplayed()
        onNodeWithTag("reminder_option_in_one_hour").performClick()
        onNodeWithTag("reminder_option_this_evening").performClick()
        onNodeWithTag("reminder_option_tomorrow_morning").performClick()
        onNodeWithTag("reminder_option_pick_time").performClick()

        assertEquals(ReminderChoice.entries.map<ReminderChoice, ReminderEvent> { ReminderEvent.Choose(it) }, events.events)
    }

    @Test
    fun set_showsCurrentAndRemove() = uiTest {
        val events = EventRecorder<ReminderEvent>()
        setThemedContent { ReminderSheetContent(ReminderSamples.set, events) }

        onNodeWithText("Reminder set: tomorrow at 09:00").assertIsDisplayed()
        onNodeWithTag("reminder_remove_button").performClick()

        assertEquals(listOf<ReminderEvent>(ReminderEvent.Remove), events.events)
    }

    @Test
    fun notificationsOff_turnOnEmits() = uiTest {
        val events = EventRecorder<ReminderEvent>()
        setThemedContent { ReminderSheetContent(ReminderSamples.notificationsOff, events) }

        onNodeWithTag("reminder_notifications_off").assertIsDisplayed()
        onNodeWithTag("reminder_notifications_off_action").performClick()

        assertEquals(listOf<ReminderEvent>(ReminderEvent.TurnOnNotifications), events.events)
    }

    @Test
    fun picker_adjustAndSet() = uiTest {
        val events = EventRecorder<ReminderEvent>()
        setThemedContent { ReminderSheetContent(ReminderSamples.picking, events) }

        onNodeWithTag("reminder_picker_time").assertIsDisplayed()
        onNodeWithText("17:30").assertIsDisplayed()
        onNodeWithTag("reminder_picker_tomorrow").performClick()
        onNodeWithTag("reminder_picker_hour_up").performClick()
        onNodeWithTag("reminder_picker_minute_up").performClick()
        onNodeWithTag("reminder_picker_set_button").performClick()
        onNodeWithTag("reminder_picker_cancel_button").performClick()

        assertEquals(
            listOf<ReminderEvent>(
                ReminderEvent.PickerDayChanged(true),
                ReminderEvent.PickerHourChanged(18),
                ReminderEvent.PickerMinuteChanged(45),
                ReminderEvent.ConfirmPickedTime,
                ReminderEvent.CancelPicker,
            ),
            events.events,
        )
    }
}
