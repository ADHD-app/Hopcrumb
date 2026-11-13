package app.hopcrumb.feature.task

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import app.hopcrumb.core.designsystem.theme.HopcrumbTheme
import app.hopcrumb.core.domain.model.ThemeMode

@Composable
private fun PreviewFrame(dark: Boolean, content: @Composable () -> Unit) {
    HopcrumbTheme(themeMode = if (dark) ThemeMode.DARK else ThemeMode.LIGHT, reducedMotion = true, content = content)
}

@Composable
private fun TaskPreview(state: TaskDetailUiState, dark: Boolean) {
    // Sheets are previewed through their content composables; the modal window does not render in previews.
    PreviewFrame(dark) { TaskDetailScreen(state.copy(templatePicker = null, estimatePicker = null), onEvent = {}) }
}

@Preview(name = "T1 no steps (NONE) · light", showBackground = true, heightDp = 800)
@Composable
private fun NoStepsNoneLight() = TaskPreview(TaskDetailSamples.noStepsNone, dark = false)

@Preview(name = "T1 no steps (NONE) · dark", showBackground = true, heightDp = 800)
@Composable
private fun NoStepsNoneDark() = TaskPreview(TaskDetailSamples.noStepsNone, dark = true)

@Preview(name = "T1 no steps (AI) · light", showBackground = true, heightDp = 800)
@Composable
private fun NoStepsAiLight() = TaskPreview(TaskDetailSamples.noStepsAi, dark = false)

@Preview(name = "T1 generating · light", showBackground = true, heightDp = 800)
@Composable
private fun GeneratingLight() = TaskPreview(TaskDetailSamples.generatingStreaming, dark = false)

@Preview(name = "T1 generating · dark", showBackground = true, heightDp = 800)
@Composable
private fun GeneratingDark() = TaskPreview(TaskDetailSamples.generatingStreaming, dark = true)

@Preview(name = "T1 paused · light", showBackground = true, heightDp = 800)
@Composable
private fun PausedLight() = TaskPreview(TaskDetailSamples.paused, dark = false)

@Preview(name = "T1 has steps (template) · light", showBackground = true, heightDp = 900)
@Composable
private fun HasStepsLight() = TaskPreview(TaskDetailSamples.hasStepsTemplate, dark = false)

@Preview(name = "T1 has steps (template) · dark", showBackground = true, heightDp = 900)
@Composable
private fun HasStepsDark() = TaskPreview(TaskDetailSamples.hasStepsTemplate, dark = true)

@Preview(name = "T1 AI fallback · light", showBackground = true, heightDp = 900)
@Composable
private fun FallbackLight() = TaskPreview(TaskDetailSamples.hasStepsFallback, dark = false)

@Preview(name = "T1 editing · light", showBackground = true, heightDp = 900)
@Composable
private fun EditingLight() = TaskPreview(TaskDetailSamples.editing, dark = false)

@Preview(name = "T1 make smaller (NONE) · light", showBackground = true, heightDp = 900)
@Composable
private fun MakeSmallerLight() = TaskPreview(TaskDetailSamples.makeSmallerNone, dark = false)

@Preview(name = "T1 all done · dark", showBackground = true, heightDp = 900)
@Composable
private fun AllDoneDark() = TaskPreview(TaskDetailSamples.allDone, dark = true)

@Preview(name = "T1 200% font · light", showBackground = true, heightDp = 900, fontScale = 2f)
@Composable
private fun LargeFontLight() = TaskPreview(TaskDetailSamples.hasStepsTemplate, dark = false)

@Preview(name = "T2 template picker · light", showBackground = true, heightDp = 800)
@Composable
private fun TemplatePickerLight() = PreviewFrame(dark = false) {
    Surface(color = MaterialTheme.colorScheme.surfaceContainerLow) {
        TemplatePickerSheetContent(TaskDetailSamples.templatePicker, onEvent = {})
    }
}

@Preview(name = "T2 template picker · dark", showBackground = true, heightDp = 800)
@Composable
private fun TemplatePickerDark() = PreviewFrame(dark = true) {
    Surface(color = MaterialTheme.colorScheme.surfaceContainerLow) {
        TemplatePickerSheetContent(TaskDetailSamples.templatePicker, onEvent = {})
    }
}

@Preview(name = "Estimate picker · light", showBackground = true)
@Composable
private fun EstimateLight() = PreviewFrame(dark = false) {
    Surface(color = MaterialTheme.colorScheme.surfaceContainerLow) {
        EstimatePickerSheetContent(TaskDetailSamples.estimatePicker, onEvent = {})
    }
}

@Preview(name = "Estimate picker · dark", showBackground = true)
@Composable
private fun EstimateDark() = PreviewFrame(dark = true) {
    Surface(color = MaterialTheme.colorScheme.surfaceContainerLow) {
        EstimatePickerSheetContent(TaskDetailSamples.estimatePicker, onEvent = {})
    }
}
