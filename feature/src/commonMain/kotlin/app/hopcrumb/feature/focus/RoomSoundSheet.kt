package app.hopcrumb.feature.focus

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import app.hopcrumb.core.designsystem.component.ChoiceGroup
import app.hopcrumb.core.designsystem.component.ChoiceRow
import app.hopcrumb.core.designsystem.component.Paragraph
import app.hopcrumb.core.designsystem.component.PrimaryButton
import app.hopcrumb.core.designsystem.component.SheetScaffold
import app.hopcrumb.core.designsystem.resources.Res
import app.hopcrumb.core.designsystem.resources.room_sound_brown
import app.hopcrumb.core.designsystem.resources.room_sound_cafe
import app.hopcrumb.core.designsystem.resources.room_sound_done
import app.hopcrumb.core.designsystem.resources.room_sound_library
import app.hopcrumb.core.designsystem.resources.room_sound_note
import app.hopcrumb.core.designsystem.resources.room_sound_phone_quiet
import app.hopcrumb.core.designsystem.resources.room_sound_off
import app.hopcrumb.core.designsystem.resources.room_sound_rain
import app.hopcrumb.core.designsystem.resources.room_sound_title
import app.hopcrumb.core.designsystem.resources.room_sound_volume
import app.hopcrumb.core.domain.model.AmbientSound
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

internal fun AmbientSound?.label(): StringResource = when (this) {
    null -> Res.string.room_sound_off
    AmbientSound.RAIN -> Res.string.room_sound_rain
    AmbientSound.CAFE -> Res.string.room_sound_cafe
    AmbientSound.BROWN_NOISE -> Res.string.room_sound_brown
    AmbientSound.LIBRARY -> Res.string.room_sound_library
}

/**
 * Focus overflow → "Room sound" (docs/plans/FOCUS_COMPANION.md C7): off or one of four CC0 loops, and a volume.
 * Choosing plays it at once so it can be heard before closing. Tags: `room_sound_sheet`, `room_sound_<off|rain|cafe|
 * brown_noise|library>`, `room_sound_volume`, `room_sound_done_button`.
 */
@Composable
internal fun RoomSoundSheet(sound: AmbientSound?, volume: Int, muted: Boolean, onEvent: (FocusEvent) -> Unit) {
    SheetScaffold(tag = "room_sound_sheet", title = stringResource(Res.string.room_sound_title), onDismiss = { onEvent(RoomSoundEvent.Close) }) {
        Paragraph(stringResource(Res.string.room_sound_note), muted = true)
        if (muted) {
            Paragraph(stringResource(Res.string.room_sound_phone_quiet), modifier = Modifier.testTag("room_sound_phone_quiet"))
        }
        ChoiceGroup {
            (listOf<AmbientSound?>(null) + AmbientSound.entries).forEach { option ->
                ChoiceRow(
                    label = stringResource(option.label()),
                    selected = option == sound,
                    onClick = { onEvent(RoomSoundEvent.Select(option)) },
                    modifier = Modifier.testTag("room_sound_${option?.name?.lowercase() ?: "off"}"),
                )
            }
        }
        if (sound != null) {
            val volumeLabel = stringResource(Res.string.room_sound_volume)
            Text(volumeLabel, style = MaterialTheme.typography.titleSmall)
            Slider(
                value = volume / 100f,
                onValueChange = { onEvent(RoomSoundEvent.Volume((it * 100).toInt())) },
                modifier = Modifier.testTag("room_sound_volume").semantics { contentDescription = volumeLabel },
            )
        }
        PrimaryButton(
            text = stringResource(Res.string.room_sound_done),
            onClick = { onEvent(RoomSoundEvent.Close) },
            modifier = Modifier.testTag("room_sound_done_button"),
        )
    }
}
