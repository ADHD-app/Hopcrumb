package app.hopcrumb.feature.navigation

import androidx.navigation3.runtime.NavKey
import app.hopcrumb.core.domain.model.SplitMethod
import kotlinx.serialization.Serializable

/** One key per screen of plan §7.3. Sheets (T2, F2, R1, X1, P1) are not keys. */
@Serializable sealed interface Screen : NavKey

/** O1 */
@Serializable data object Welcome : Screen

/** O2. [highlightHelper]: opened from the O1b preview on a phone without built-in AI ("Download your helper" stands out). */
@Serializable data class HowItWorks(val fromSettings: Boolean = false, val highlightHelper: Boolean = false) : Screen

/** O1b Brain dump preview (read-only example), first launch on phones without built-in AI. */
@Serializable data object DumpPreview : Screen

/** H1 */
@Serializable data object Home : Screen

/** D1 */
@Serializable data object BrainDump : Screen

/**
 * D2. [proposed] / [splitMethod]: what "Sort it out" produced (AI titles or the rule splitter's), shown as they are;
 * null (the "Split into separate tasks" entry) → the rule splitter over the source text.
 */
@Serializable data class ReviewTasks(
    val dumpId: String? = null,
    val fromTaskId: String? = null,
    val proposed: List<String>? = null,
    val splitMethod: SplitMethod? = null,
) : Screen

/** T1 */
@Serializable data class TaskDetail(val taskId: String, val autoBreakdown: Boolean = false) : Screen

/** F1 */
@Serializable data class Focus(val taskId: String) : Screen

/** C1 */
@Serializable data class DoneMoment(val taskId: String) : Screen

/** R1 Routines (docs/plans/ROUTINES.md R6). */
@Serializable data object Routines : Screen

/** S1 */
@Serializable data object SettingsHome : Screen

/** S2 */
@Serializable data object SettingsAi : Screen

/** S3 */
@Serializable data object SettingsNotifications : Screen

/** S4 */
@Serializable data object SettingsAppearance : Screen

/** S5 */
@Serializable data object SettingsData : Screen

/** S6 */
@Serializable data object About : Screen

@Serializable data object Licences : Screen

/** Debug only (plan §6.9.1). */
@Serializable data object EvalRunner : Screen
