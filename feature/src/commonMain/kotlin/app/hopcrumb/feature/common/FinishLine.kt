package app.hopcrumb.feature.common

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import app.hopcrumb.core.designsystem.resources.Res
import app.hopcrumb.core.designsystem.resources.timing_done_around
import app.hopcrumb.core.designsystem.resources.timing_done_around_tomorrow
import app.hopcrumb.core.domain.logic.FinishTimeCalculator
import app.hopcrumb.core.domain.model.EpochMs
import app.hopcrumb.core.domain.port.LocalTimeCalculator
import org.jetbrains.compose.resources.stringResource

/** "Done around 4:35 PM" / "Done around 00:15 tomorrow" (docs/plans/TIME_BLINDNESS.md D7). */
@Immutable
data class FinishLine(val clock: String, val tomorrow: Boolean)

/** The finish line for [remainingMinutes] from [now], in the phone's 12/24-hour format; null when nothing to show. */
internal fun LocalTimeCalculator.finishLine(now: EpochMs, remainingMinutes: Int?): FinishLine? =
    FinishTimeCalculator.of(now, remainingMinutes, this)?.let {
        FinishLine(FinishTimeCalculator.clockText(it.minuteOfDay, is24HourClock()), it.tomorrow)
    }

@Composable
fun FinishLine.text(): String =
    stringResource(if (tomorrow) Res.string.timing_done_around_tomorrow else Res.string.timing_done_around, clock)
