package app.hopcrumb.core.domain.logic

import app.hopcrumb.core.domain.model.RecurrenceRule
import app.hopcrumb.core.domain.model.RoutineStep
import app.hopcrumb.core.domain.model.StepSource

/** A free starter routine (docs/plans/ROUTINES.md R6): editable once added, micro-steps in the template style. */
data class StarterRoutine(val id: String, val title: String, val days: Int, val steps: List<RoutineStep>)

/**
 * The four free starter routines (v2 plan §6.1 item 4). Step text is English source copy that becomes the user's data
 * (like the built-in templates), not UI chrome.
 */
object StarterRoutines {
    private fun steps(vararg s: Pair<String, Int>) = s.map { (text, min) -> RoutineStep(text, min, StepSource.TEMPLATE) }

    val all: List<StarterRoutine> = listOf(
        StarterRoutine(
            "morning", "Morning", RecurrenceRule.ALL,
            steps(
                "Drink a glass of water" to 1,
                "Bathroom, teeth and face" to 5,
                "Get dressed, clothes you can see first" to 5,
                "Eat something small" to 10,
                "Phone, keys and wallet in one spot" to 2,
            ),
        ),
        StarterRoutine(
            "leaving", "Leaving the house", RecurrenceRule.WEEKDAYS,
            steps(
                "Shoes and jacket on" to 2,
                "Phone, keys and wallet in your hands" to 1,
                "Bag: what you need today" to 3,
                "Lights and stove off" to 1,
                "Lock the door" to 1,
            ),
        ),
        StarterRoutine(
            "evening", "Evening wind-down", RecurrenceRule.ALL,
            steps(
                "Set out tomorrow's clothes" to 3,
                "Plug in your phone away from the bed" to 1,
                "Teeth and face" to 5,
                "Dim the lights" to 1,
                "Write down tomorrow's first small thing" to 2,
            ),
        ),
        StarterRoutine(
            "weekly_reset", "Weekly reset", 1 shl 6, // Sundays
            steps(
                "Gather trash and recycling" to 5,
                "Start one load of laundry" to 3,
                "Clear old food from the fridge" to 5,
                "Look at next week: what is fixed?" to 5,
                "Pick three things for the week" to 5,
                "Clear one surface" to 5,
            ),
        ),
    )
}
