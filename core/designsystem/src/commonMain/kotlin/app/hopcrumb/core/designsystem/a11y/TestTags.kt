package app.hopcrumb.core.designsystem.a11y

import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag

/**
 * Exposes test tags as Android resource ids inside a separate window (bottom sheets, dialogs, menus), where the
 * `testTagsAsResourceId` set at the app root does not reach. No-op on iOS.
 */
expect fun Modifier.exposeTestTagsInWindow(): Modifier

/** Root of a screen or sheet: test tag plus resource-id exposure for e2e (tag naming `screen_element`). */
fun Modifier.screenRoot(tag: String): Modifier = this.exposeTestTagsInWindow().testTag(tag)
