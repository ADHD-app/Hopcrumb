package app.hopcrumb.feature.onboarding

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import app.hopcrumb.core.designsystem.a11y.screenRoot
import app.hopcrumb.core.designsystem.component.HopcrumbTopBar
import app.hopcrumb.core.designsystem.component.Paragraph
import app.hopcrumb.core.designsystem.component.PrimaryButton
import app.hopcrumb.core.designsystem.component.ScreenScaffold
import app.hopcrumb.core.designsystem.component.TertiaryButton
import app.hopcrumb.core.designsystem.resources.*
import app.hopcrumb.core.designsystem.theme.Spacing
import org.jetbrains.compose.resources.stringResource

/**
 * O1 Welcome: one sentence, three short lines, privacy line, disclaimer link, [Start], Skip.
 * Test tags: `welcome_screen`, `welcome_skip_button`, `welcome_back_button`, `welcome_headline`,
 * `welcome_disclaimer_link`, `welcome_disclaimer_dialog`, `welcome_disclaimer_close_button`, `welcome_start_button`.
 */
@Composable
fun WelcomeScreen(state: WelcomeUiState, onEvent: (WelcomeEvent) -> Unit, modifier: Modifier = Modifier) {
    ScreenScaffold(
        tag = "welcome_screen",
        modifier = modifier,
        topBar = {
            HopcrumbTopBar(
                title = null,
                onBack = if (state.fromSettings) ({ onEvent(WelcomeEvent.Back) }) else null,
                tagPrefix = "welcome",
            ) {
                if (!state.fromSettings) {
                    TertiaryButton(
                        text = stringResource(Res.string.action_skip),
                        onClick = { onEvent(WelcomeEvent.Skip) },
                        modifier = Modifier.testTag("welcome_skip_button"),
                    )
                }
            }
        },
        bottomBar = {
            PrimaryButton(
                text = stringResource(Res.string.onboarding_welcome_start),
                onClick = { onEvent(WelcomeEvent.Start) },
                modifier = Modifier.testTag("welcome_start_button"),
            )
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Spacing.xl, vertical = Spacing.lg),
            verticalArrangement = Arrangement.spacedBy(Spacing.lg),
        ) {
            Text(
                text = stringResource(Res.string.onboarding_welcome_headline),
                style = MaterialTheme.typography.headlineLarge,
                modifier = Modifier.semantics { heading() }.testTag("welcome_headline"),
            )
            Paragraph(stringResource(Res.string.onboarding_welcome_line_1))
            Paragraph(stringResource(Res.string.onboarding_welcome_line_2))
            Paragraph(stringResource(Res.string.onboarding_welcome_line_3))
            Paragraph(stringResource(Res.string.privacy_short), muted = true)
            Column(Modifier.fillMaxWidth()) {
                Paragraph(stringResource(Res.string.disclaimer_short), muted = true)
                TertiaryButton(
                    text = stringResource(Res.string.onboarding_disclaimer_link),
                    onClick = { onEvent(WelcomeEvent.OpenDisclaimer) },
                    modifier = Modifier.testTag("welcome_disclaimer_link"),
                )
            }
        }
    }
    if (state.disclaimerOpen) {
        AlertDialog(
            onDismissRequest = { onEvent(WelcomeEvent.CloseDisclaimer) },
            modifier = Modifier.screenRoot("welcome_disclaimer_dialog"),
            title = { Text(stringResource(Res.string.onboarding_disclaimer_title)) },
            text = {
                Text(
                    stringResource(Res.string.disclaimer_full),
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                )
            },
            confirmButton = {
                TertiaryButton(
                    text = stringResource(Res.string.action_close),
                    onClick = { onEvent(WelcomeEvent.CloseDisclaimer) },
                    modifier = Modifier.testTag("welcome_disclaimer_close_button"),
                )
            },
        )
    }
}

/** Temporary nav entry until the ViewModel agent wires WelcomeViewModel; keeps :shared compiling. */
@Composable
fun WelcomeScreen(onStart: () -> Unit) {
    var state by remember { mutableStateOf(WelcomeUiState()) }
    WelcomeScreen(state = state, onEvent = { event ->
        when (event) {
            WelcomeEvent.Start, WelcomeEvent.Skip, WelcomeEvent.Back -> onStart()
            WelcomeEvent.OpenDisclaimer -> state = state.copy(disclaimerOpen = true)
            WelcomeEvent.CloseDisclaimer -> state = state.copy(disclaimerOpen = false)
        }
    })
}
