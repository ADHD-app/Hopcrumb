package app.hopcrumb.core.designsystem.component

import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import app.hopcrumb.core.designsystem.icon.HopcrumbIcons
import app.hopcrumb.core.designsystem.resources.Res
import app.hopcrumb.core.designsystem.resources.action_back
import app.hopcrumb.core.designsystem.theme.HopcrumbTheme
import app.hopcrumb.core.designsystem.theme.Palette
import app.hopcrumb.core.designsystem.theme.Sizes
import app.hopcrumb.core.designsystem.theme.Spacing
import org.jetbrains.compose.resources.stringResource

/**
 * Screen frame used by every screen: Cream background, safe-drawing insets (edge-to-edge, IME included so the bottom
 * bar rides above the keyboard), optional top bar, content, optional fixed bottom bar (where the primary action lives,
 * plan §7.1) and an overlay slot for the snackbar host, laid over the content above the bottom bar so it never
 * covers the primary action. The root carries the screen's test tag.
 *
 * @param backdrop drawn full-bleed behind everything (under the status bar too), e.g. the brand hero gradient.
 * @param containerColor the page colour behind the content and the bottom bar.
 */
@Composable
fun ScreenScaffold(
    tag: String,
    modifier: Modifier = Modifier,
    topBar: (@Composable () -> Unit)? = null,
    bottomBar: (@Composable ColumnScope.() -> Unit)? = null,
    overlay: (@Composable BoxScope.() -> Unit)? = null,
    backdrop: (@Composable BoxScope.() -> Unit)? = null,
    containerColor: Color = MaterialTheme.colorScheme.background,
    content: @Composable BoxScope.() -> Unit,
) {
    Surface(modifier = modifier.fillMaxSize().testTag(tag), color = containerColor) {
        Box(Modifier.fillMaxSize()) {
            backdrop?.invoke(this)
            Box(Modifier.fillMaxSize().safeDrawingPadding()) {
                Column(Modifier.fillMaxSize()) {
                    topBar?.invoke()
                    Box(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        contentAlignment = Alignment.TopCenter,
                    ) {
                        Box(Modifier.widthIn(max = Sizes.maxContentWidth).fillMaxSize(), content = content)
                        // Over the content but above the bottom bar, so a snackbar never hides the primary action.
                        overlay?.invoke(this)
                    }
                    if (bottomBar != null) BottomActionBar(color = containerColor, content = bottomBar)
                }
            }
        }
    }
}

/**
 * Top bar: optional back button (a soft round button), a Fredoka heading title (wraps at large font sizes) and
 * trailing actions. When there is no back button, [navigationIcon] can show a small decoration (Home shows the bird).
 * Test tags: `<tagPrefix>_back_button`, `<tagPrefix>_title`.
 */
@Composable
fun HopcrumbTopBar(
    title: String?,
    onBack: (() -> Unit)?,
    tagPrefix: String,
    modifier: Modifier = Modifier,
    navigationIcon: (@Composable () -> Unit)? = null,
    titleStyle: TextStyle? = null,
    actions: @Composable RowScope.() -> Unit = {},
) {
    Row(
        modifier = modifier.fillMaxWidth().heightIn(min = 64.dp).padding(horizontal = Spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        when {
            onBack != null -> CircleIconButton(
                icon = HopcrumbIcons.ArrowBack,
                contentDescription = stringResource(Res.string.action_back),
                onClick = onBack,
                modifier = Modifier.testTag("${tagPrefix}_back_button"),
            )
            navigationIcon != null -> Box(Modifier.padding(start = Spacing.md, end = Spacing.xs)) { navigationIcon() }
            else -> Spacer(Modifier.padding(start = Spacing.md))
        }
        if (title != null) {
            Text(
                text = title,
                style = titleStyle ?: MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f).padding(horizontal = Spacing.xs).semantics { heading() }
                    .testTag("${tagPrefix}_title"),
            )
        } else {
            Spacer(Modifier.weight(1f))
        }
        Row(verticalAlignment = Alignment.CenterVertically, content = actions)
    }
}

/**
 * Icon-only button drawn as a soft round chip (card colour, hairline border) inside a 48 dp target. Used for back,
 * settings and close. Requires a label for screen readers.
 */
@Composable
fun CircleIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    containerColor: Color = HopcrumbTheme.extendedColors.card,
    contentColor: Color = MaterialTheme.colorScheme.onSurface,
) {
    val border = HopcrumbTheme.extendedColors.cardBorder
    IconButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.size(Sizes.minTouch),
        colors = IconButtonDefaults.iconButtonColors(contentColor = contentColor),
    ) {
        Box(
            modifier = Modifier.size(40.dp).background(containerColor, CircleShape).border(1.dp, border, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = contentDescription, modifier = Modifier.size(22.dp))
        }
    }
}

/**
 * Fixed bottom bar holding the primary action (and at most one more control). Instead of a hard divider, the content
 * above softly fades into the page colour as it scrolls under the bar.
 */
@Composable
fun BottomActionBar(
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.background,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shade = if (HopcrumbTheme.extendedColors.isDark) Color.Black.copy(alpha = 0.22f) else Palette.Ink.copy(alpha = 0.05f)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .drawBehind {
                // Drawn above the bar's own bounds, over the content that scrolls under it.
                val fade = 28.dp.toPx()
                drawRect(
                    brush = Brush.verticalGradient(
                        0f to color.copy(alpha = 0f),
                        0.55f to color.copy(alpha = 0.85f),
                        1f to color,
                        startY = -fade,
                        endY = 0f,
                    ),
                    topLeft = Offset(0f, -fade),
                    size = Size(size.width, fade),
                )
                // A whisper of shade cast upward from the bar's edge gives it a little lift without a line.
                val lift = 10.dp.toPx()
                drawRect(
                    brush = Brush.verticalGradient(listOf(Color.Transparent, shade), startY = -lift, endY = 0f),
                    topLeft = Offset(0f, -lift),
                    size = Size(size.width, lift),
                )
                drawRect(color)
            }
            .padding(start = Spacing.screenGutter, end = Spacing.screenGutter, top = Spacing.md, bottom = Spacing.md),
        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
        horizontalAlignment = Alignment.CenterHorizontally,
        content = content,
    )
}
