package app.hopcrumb.feature.onboarding

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.hopcrumb.core.designsystem.brand.enterStagger
import app.hopcrumb.core.designsystem.component.HopcrumbTopBar
import app.hopcrumb.core.designsystem.component.Paragraph
import app.hopcrumb.core.designsystem.component.PrimaryButton
import app.hopcrumb.core.designsystem.component.TertiaryButton
import app.hopcrumb.core.designsystem.resources.Res
import app.hopcrumb.core.designsystem.resources.action_skip
import app.hopcrumb.core.designsystem.resources.dump_example_text
import app.hopcrumb.core.designsystem.resources.dump_preview_example_label
import app.hopcrumb.core.designsystem.resources.dump_preview_eyebrow
import app.hopcrumb.core.designsystem.resources.dump_preview_intro
import app.hopcrumb.core.designsystem.resources.dump_preview_next
import app.hopcrumb.core.designsystem.resources.dump_preview_next_hint
import app.hopcrumb.core.designsystem.resources.dump_preview_template_step_1
import app.hopcrumb.core.designsystem.resources.dump_preview_template_step_2
import app.hopcrumb.core.designsystem.resources.dump_preview_template_step_3
import app.hopcrumb.core.designsystem.resources.dump_preview_template_task
import app.hopcrumb.core.designsystem.resources.dump_preview_template_title
import app.hopcrumb.core.designsystem.resources.screen_brain_dump
import app.hopcrumb.core.designsystem.theme.Spacing
import app.hopcrumb.core.domain.port.SettingsRepository
import app.hopcrumb.feature.navigation.HowItWorks
import app.hopcrumb.feature.navigation.NavAction
import app.hopcrumb.feature.navigation.NavEffects
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

sealed interface DumpPreviewEvent {
    /** [Brain dump] → O2 with "Download your helper" highlighted. */
    data object Continue : DumpPreviewEvent

    /** Skip → D1, sets `onboardingCompleted` (same as O1 / O2). */
    data object Skip : DumpPreviewEvent
    data object Back : DumpPreviewEvent
}

/**
 * O1b, first launch on a phone **without built-in AI** only: the Brain dump screen as a read-only example (the user
 * cannot type here) with a template's steps, then O2 with the helper highlighted. Phones with built-in AI go O1 → O2.
 */
class DumpPreviewViewModel(private val settings: SettingsRepository) : ViewModel() {
    private val nav = NavEffects()
    val navigation: Flow<NavAction> = nav.actions

    fun onEvent(event: DumpPreviewEvent) {
        when (event) {
            DumpPreviewEvent.Continue -> nav.send(NavAction.Push(HowItWorks(highlightHelper = true)))
            DumpPreviewEvent.Skip -> viewModelScope.launch {
                settings.update { it.copy(onboardingCompleted = true) }
                nav.send(OnboardingEnd)
            }
            DumpPreviewEvent.Back -> nav.send(NavAction.Back)
        }
    }
}

/**
 * Tags: `dump_preview_screen`, `dump_preview_skip_button`, `dump_preview_field` (read-only example), `dump_preview_template`,
 * `dump_preview_continue_button`.
 */
@Composable
fun DumpPreviewScreen(onEvent: (DumpPreviewEvent) -> Unit, modifier: Modifier = Modifier) {
    OnboardingFrame(
        tag = "dump_preview_screen",
        modifier = modifier,
        topBar = {
            HopcrumbTopBar(title = stringResource(Res.string.screen_brain_dump), onBack = { onEvent(DumpPreviewEvent.Back) }, tagPrefix = "dump_preview") {
                TertiaryButton(
                    text = stringResource(Res.string.action_skip),
                    onClick = { onEvent(DumpPreviewEvent.Skip) },
                    modifier = Modifier.testTag("dump_preview_skip_button"),
                )
            }
        },
        bottomBar = {
            Paragraph(stringResource(Res.string.dump_preview_next_hint), muted = true)
            PrimaryButton(
                text = stringResource(Res.string.dump_preview_next),
                onClick = { onEvent(DumpPreviewEvent.Continue) },
                modifier = Modifier.testTag("dump_preview_continue_button"),
            )
        },
    ) {
        Column(
            modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = Spacing.xl, vertical = Spacing.sm),
            verticalArrangement = Arrangement.spacedBy(Spacing.lg),
        ) {
            OnboardingProgress(filled = 2)
            Text(
                stringResource(Res.string.dump_preview_eyebrow),
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.semantics { heading() }.enterStagger(0),
            )
            Paragraph(stringResource(Res.string.dump_preview_intro), modifier = Modifier.enterStagger(1))
            // The example dump: text only, never a text field, so nothing can be typed here.
            OnboardingCard(Modifier.enterStagger(2).testTag("dump_preview_field")) {
                Column(Modifier.padding(Spacing.lg), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                    Text(
                        stringResource(Res.string.dump_preview_example_label),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(stringResource(Res.string.dump_example_text), style = MaterialTheme.typography.bodyLarge)
                }
            }
            OnboardingCard(Modifier.enterStagger(3).testTag("dump_preview_template")) {
                Column(Modifier.padding(Spacing.lg), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    Text(
                        stringResource(Res.string.dump_preview_template_title),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(stringResource(Res.string.dump_preview_template_task), style = MaterialTheme.typography.titleMedium)
                    listOf(
                        Res.string.dump_preview_template_step_1,
                        Res.string.dump_preview_template_step_2,
                        Res.string.dump_preview_template_step_3,
                    ).forEachIndexed { i, step ->
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                            CrumbBullet(size = 10.dp, tilt = if (i % 2 == 0) -12f else 10f)
                            Text(stringResource(step), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.fillMaxWidth())
                        }
                    }
                }
            }
        }
    }
}
