package com.example.steps.feature.home

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.steps.core.designsystem.component.PlaceholderScreen
import com.example.steps.core.designsystem.resources.Res
import com.example.steps.core.designsystem.resources.action_settings
import com.example.steps.core.designsystem.resources.home_empty
import com.example.steps.core.designsystem.resources.screen_home
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

/** H1 placeholder. Shows open tasks read from Room (S0 PASS criterion). */
@Composable
fun HomeScreen(
    onOpenTask: (taskId: String) -> Unit,
    onBrainDump: () -> Unit,
    onSettings: () -> Unit,
    viewModel: HomeViewModel = koinViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    PlaceholderScreen(
        title = stringResource(Res.string.screen_home),
        tag = "home",
        onBack = null,
        onNext = onBrainDump,
    ) {
        OutlinedButton(
            onClick = onSettings,
            modifier = Modifier.heightIn(min = 48.dp).testTag("home_settings_button"),
        ) { Text(stringResource(Res.string.action_settings)) }
        if (!state.loading && state.tasks.isEmpty()) {
            Text(stringResource(Res.string.home_empty), modifier = Modifier.testTag("home_empty_text"))
        }
        state.tasks.forEach { task ->
            Text(
                text = task.title,
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clickable { onOpenTask(task.id.value) }
                    .padding(vertical = 12.dp)
                    .testTag("home_task_row"),
            )
        }
    }
}
