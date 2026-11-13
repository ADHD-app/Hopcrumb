package app.hopcrumb.feature.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import app.hopcrumb.core.designsystem.resources.Res
import app.hopcrumb.core.designsystem.resources.tier_name_local
import app.hopcrumb.core.designsystem.resources.tier_name_none
import app.hopcrumb.core.designsystem.resources.tier_name_platform
import app.hopcrumb.core.designsystem.theme.Spacing
import app.hopcrumb.core.domain.model.AiTier
import org.jetbrains.compose.resources.stringResource

/** UI name of a tier (plan §6.5.9 item 8; the word "tier" is never shown). */
@Composable
internal fun tierName(tier: AiTier): String = stringResource(
    when (tier) {
        AiTier.PLATFORM -> Res.string.tier_name_platform
        AiTier.LOCAL -> Res.string.tier_name_local
        AiTier.NONE -> Res.string.tier_name_none
    },
)

/** Megabytes with no decimals, as shown in the UI ("1,250 MB" is shown as "1250"). */
internal fun formatMb(bytes: Long): String = ((bytes + 500_000) / 1_000_000).toString()

/** "21:00" for a minute of the day. */
internal fun formatMinuteOfDay(minuteOfDay: Int): String {
    val m = ((minuteOfDay % 1440) + 1440) % 1440
    return "${(m / 60).toString().padStart(2, '0')}:${(m % 60).toString().padStart(2, '0')}"
}

/** A card grouping related settings content. */
@Composable
internal fun SettingsCard(modifier: Modifier = Modifier, tag: String? = null, content: @Composable ColumnScope.() -> Unit) {
    Surface(
        modifier = modifier.fillMaxWidth().padding(horizontal = Spacing.screenGutter)
            .then(if (tag != null) Modifier.testTag(tag) else Modifier),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Column(Modifier.padding(vertical = Spacing.sm), content = content)
    }
}
