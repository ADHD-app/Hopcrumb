package com.example.steps.core.designsystem.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.steps.core.designsystem.resources.Res
import com.example.steps.core.designsystem.resources.action_back
import com.example.steps.core.designsystem.resources.action_next
import org.jetbrains.compose.resources.stringResource

/**
 * Scaffold used by every placeholder screen until its feature lands.
 * Test tags: `<tag>_screen`, `<tag>_title`, `<tag>_back_button`, `<tag>_next_button`.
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
    Surface(modifier = modifier.fillMaxSize().testTag("${tag}_screen")) {
        Column(
            modifier = Modifier.fillMaxSize().safeDrawingPadding().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.headlineMedium,
                modifier = Modifier.testTag("${tag}_title").semantics { heading() },
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                if (onBack != null) {
                    OutlinedButton(
                        onClick = onBack,
                        modifier = Modifier.weight(1f).heightIn(min = 56.dp).testTag("${tag}_back_button"),
                    ) { Text(stringResource(Res.string.action_back)) }
                }
                if (onNext != null) {
                    Button(
                        onClick = onNext,
                        modifier = Modifier.weight(1f).heightIn(min = 56.dp).testTag("${tag}_next_button"),
                    ) { Text(stringResource(Res.string.action_next)) }
                }
            }
        }
    }
}
