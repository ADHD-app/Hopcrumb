package app.hopcrumb.feature.routines

import androidx.compose.runtime.Composable
import app.hopcrumb.core.designsystem.resources.Res
import app.hopcrumb.core.designsystem.resources.routine_at
import app.hopcrumb.core.designsystem.resources.routine_day_1
import app.hopcrumb.core.designsystem.resources.routine_day_2
import app.hopcrumb.core.designsystem.resources.routine_day_3
import app.hopcrumb.core.designsystem.resources.routine_day_4
import app.hopcrumb.core.designsystem.resources.routine_day_5
import app.hopcrumb.core.designsystem.resources.routine_day_6
import app.hopcrumb.core.designsystem.resources.routine_day_7
import app.hopcrumb.core.designsystem.resources.routine_every_day
import app.hopcrumb.core.designsystem.resources.routine_every_weeks
import app.hopcrumb.core.designsystem.resources.routine_weekdays
import app.hopcrumb.core.designsystem.resources.routine_weekend
import app.hopcrumb.core.domain.model.RecurrenceRule
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** Short day names, Monday first (RecurrenceRule bit order). */
internal val DayNames: List<StringResource> = listOf(
    Res.string.routine_day_1, Res.string.routine_day_2, Res.string.routine_day_3, Res.string.routine_day_4,
    Res.string.routine_day_5, Res.string.routine_day_6, Res.string.routine_day_7,
)

/** "Every day", "Weekdays", "Mon, Wed · every 2 weeks", "… · at 7:30" ([clock] already formatted). */
@Composable
fun routineSummary(days: Int, everyWeeks: Int, clock: String? = null): String {
    val base = when (days) {
        RecurrenceRule.ALL -> stringResource(Res.string.routine_every_day)
        RecurrenceRule.WEEKDAYS -> stringResource(Res.string.routine_weekdays)
        RecurrenceRule.WEEKEND -> stringResource(Res.string.routine_weekend)
        else -> DayNames.filterIndexed { i, _ -> days and (1 shl i) != 0 }.map { stringResource(it) }.joinToString(", ")
    }
    val parts = buildList {
        add(base)
        if (everyWeeks > 1) add(stringResource(Res.string.routine_every_weeks, everyWeeks.toString()))
        if (clock != null) add(stringResource(Res.string.routine_at, clock))
    }
    return parts.joinToString(" · ")
}
