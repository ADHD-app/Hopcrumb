package app.hopcrumb.core.designsystem.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import app.hopcrumb.core.designsystem.a11y.screenRoot
import app.hopcrumb.core.designsystem.icon.HopcrumbIcons
import app.hopcrumb.core.designsystem.resources.Res
import app.hopcrumb.core.designsystem.resources.action_close
import app.hopcrumb.core.designsystem.theme.Spacing
import org.jetbrains.compose.resources.stringResource

/**
 * Content of a bottom sheet: heading title, a close button (visible from the first frame) and scrollable content
 * (so it works at 200 % font scale). Usable on its own in tests and previews.
 * Test tags: `<tag>` (root), `<tag>_title`, `<tag>_close_button`.
 */
@Composable
fun SheetContent(
    tag: String,
    title: String?,
    onClose: (() -> Unit)?,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .screenRoot(tag)
            .verticalScroll(rememberScrollState())
            .padding(start = Spacing.screenGutter, end = Spacing.screenGutter, bottom = Spacing.xl),
        verticalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        if (title != null || onClose != null) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = title.orEmpty(),
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.weight(1f).semantics { heading() }.testTag("${tag}_title"),
                )
                if (onClose != null) {
                    LabeledIconButton(
                        icon = HopcrumbIcons.Close,
                        contentDescription = stringResource(Res.string.action_close),
                        onClick = onClose,
                        modifier = Modifier.testTag("${tag}_close_button"),
                    )
                }
            }
        }
        content()
    }
}

/**
 * Modal bottom sheet with [SheetContent]: opens fully expanded, traps focus while open and returns it on close
 * (Material behaviour). Owned by the host screen's state (plan §7.3).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SheetScaffold(
    tag: String,
    title: String?,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    showClose: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        SheetContent(tag = tag, title = title, onClose = if (showClose) onDismiss else null, content = content)
    }
}
