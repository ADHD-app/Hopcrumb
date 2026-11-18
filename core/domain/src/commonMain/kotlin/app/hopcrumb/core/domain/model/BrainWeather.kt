package app.hopcrumb.core.domain.model

/**
 * A gentle, non-judgmental read on how someone is doing right now (research: CSCW 2026 "Brain Weather" concepts).
 *
 * SENSITIVE: mood/energy is health-adjacent data. This type is deliberately tiny, local-only, opt-in and deletable.
 * It is never sent anywhere, never scored against a target and never used to punish absence. Words only: no numbers,
 * no red badges, no streaks.
 */
enum class EnergyLevel { LOW, MEDIUM, HIGH }

/** Calm metaphor labels, not clinical categories. */
enum class MoodLevel { HAZY, OKAY, BRIGHT }

/**
 * The one-tap check-in. [pauseDay] is a guilt-free "nothing is expected of me today" switch; it never breaks a streak
 * because there are no breakable streaks.
 */
data class BrainWeatherCheckIn(
    val energy: EnergyLevel,
    val mood: MoodLevel,
    val pauseDay: Boolean = false,
)
