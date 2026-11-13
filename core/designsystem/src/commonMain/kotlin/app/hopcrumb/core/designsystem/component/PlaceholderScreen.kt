package app.hopcrumb.core.designsystem.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import app.hopcrumb.core.designsystem.resources.Res
import app.hopcrumb.core.designsystem.resources.action_back
import app.hopcrumb.core.designsystem.resources.action_next
import app.hopcrumb.core.designsystem.theme.Spacing
import org.jetbrains.compose.resources.stringResource

/**
 * Scaffold used by every placeholder screen until its feature lands (debug only): Cream page, a crumb and a Fredoka
 * title, pill buttons. Test tags: `<tag>_screen`, `<tag>_title`, `<tag>_back_button`, `<tag>_next_button`.
 */
@Composable
fun PlaceholderScreen(
    title: String,
    tag: String,
    onBack: (() -> Unit)?,
    onNext: (() -> Unit)?,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit = {},
) {
    Surface(modifier = modifier.fillMaxSize().testTag("${tag}_screen"), color = MaterialTheme.colorScheme.background) {
        Column(
            modifier = Modifier.fillMaxSize().safeDrawingPadding().padding(Spacing.lg),
            verticalArrangement = Arrangement.spacedBy(Spacing.lg),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
                CrumbDot()
                Text(
                    text = title,
                    style = MaterialTheme.typography.headlineMedium,
                    modifier = Modifier.testTag("${tag}_title").semantics { heading() },
                )
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.sm), content = content)
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.md), modifier = Modifier.fillMaxWidth()) {
                if (onBack != null) {
                    SecondaryButton(
                        text = stringResource(Res.string.action_back),
                        onClick = onBack,
                        minHeight = androidx.compose.ui.unit.Dp(56f),
                        modifier = Modifier.weight(1f).testTag("${tag}_back_button"),
                    )
                }
                if (onNext != null) {
                    PrimaryButton(
                        text = stringResource(Res.string.action_next),
                        onClick = onNext,
                        fillWidth = false,
                        modifier = Modifier.weight(1f).testTag("${tag}_next_button"),
                    )
                }
            }
        }
    }
}
