package app.hopcrumb.core.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.hopcrumb.core.designsystem.a11y.screenRoot
import app.hopcrumb.core.designsystem.icon.HopcrumbIcons
import app.hopcrumb.core.designsystem.resources.Res
import app.hopcrumb.core.designsystem.resources.action_close
import app.hopcrumb.core.designsystem.theme.HopcrumbTheme
import app.hopcrumb.core.designsystem.theme.Palette
import app.hopcrumb.core.designsystem.theme.PillShape
import app.hopcrumb.core.designsystem.theme.Spacing
import org.jetbrains.compose.resources.stringResource

/** Top corners of every bottom sheet. */
val SheetShape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)

/** The brand drag handle: a soft Peach pill (Mist outline in the dark theme). Decorative. */
@Composable
fun SheetDragHandle(modifier: Modifier = Modifier) {
    val ext = HopcrumbTheme.extendedColors
    Box(
        modifier = modifier.fillMaxWidth().padding(top = Spacing.md, bottom = Spacing.sm).clearAndSetSemantics { },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .size(width = 44.dp, height = 5.dp)
                .background(if (ext.isDark) MaterialTheme.colorScheme.outline else Palette.Peach, PillShape),
        )
    }
}

/**
 * Content of a bottom sheet: Fredoka heading title, a round close button (visible from the first frame) and
 * scrollable content (so it works at 200 % font scale). Usable on its own in tests and previews.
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
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f).semantics { heading() }.testTag("${tag}_title"),
                )
                if (onClose != null) {
                    CircleIconButton(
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
 * The brand modal bottom sheet: opens fully expanded, 28 dp top corners, the brand drag handle and the Cream page
 * colour. Traps focus while open and returns it on close (Material behaviour). Owned by the host's state (plan §7.3).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HopcrumbBottomSheet(
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.background,
    content: @Composable ColumnScope.() -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        modifier = modifier,
        shape = SheetShape,
        containerColor = containerColor,
        contentColor = MaterialTheme.colorScheme.onSurface,
        dragHandle = { SheetDragHandle() },
        content = content,
    )
}

/** Modal bottom sheet ([HopcrumbBottomSheet]) with [SheetContent]. */
@Composable
fun SheetScaffold(
    tag: String,
    title: String?,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    showClose: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    HopcrumbBottomSheet(onDismissRequest = onDismiss, modifier = modifier) {
        SheetContent(tag = tag, title = title, onClose = if (showClose) onDismiss else null, content = content)
    }
}
