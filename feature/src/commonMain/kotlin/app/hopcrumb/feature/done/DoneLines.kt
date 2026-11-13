package app.hopcrumb.feature.done

import androidx.compose.runtime.Composable
import app.hopcrumb.core.designsystem.resources.Res
import app.hopcrumb.core.designsystem.resources.done_lines
import app.hopcrumb.core.designsystem.resources.snackbar_task_done
import org.jetbrains.compose.resources.stringArrayResource
import org.jetbrains.compose.resources.stringResource

/** One of the 12 done-moment lines of plan §7.5; the ViewModel owns the no-repeat rotation and passes the index. */
@Composable
fun doneLine(lineIndex: Int): String {
    val lines = stringArrayResource(Res.array.done_lines)
    return if (lines.isEmpty()) "" else lines[((lineIndex % lines.size) + lines.size) % lines.size]
}

/**
 * Snackbar text of the F7 snackbar variant (AC-F7-6: marking done from Home or T1) and of celebration "Off"
 * (AC-F7-2: "Done: {task}").
 */
@Composable
fun doneSnackbarMessage(taskTitle: String, lineIndex: Int?): String =
    if (lineIndex == null) stringResource(Res.string.snackbar_task_done, taskTitle)
    else doneLine(lineIndex) + " " + stringResource(Res.string.snackbar_task_done, taskTitle)
