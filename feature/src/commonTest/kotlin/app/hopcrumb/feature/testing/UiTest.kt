package app.hopcrumb.feature.testing

import androidx.compose.runtime.Composable
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.runComposeUiTest
import app.hopcrumb.core.designsystem.theme.HopcrumbTheme
import app.hopcrumb.core.domain.model.ThemeMode

/**
 * Base class of the common Compose UI tests. On the Android host it carries the Robolectric runner
 * (`@RunWith` is inherited); on iOS it is empty.
 */
expect abstract class UiTest()

/**
 * False on the Android host: under Robolectric a Material 3 `OutlinedTextField` inside an `AlertDialog` window never
 * lets Compose go idle (even a minimal dialog with one field hangs), so tests of such dialogs run on iOS only.
 */
expect val textFieldDialogsSupported: Boolean

/** Runs a Compose UI test with the app theme, light, and reduced motion on (no animations to wait for). */
@OptIn(ExperimentalTestApi::class)
fun uiTest(block: ComposeUiTest.() -> Unit) = runComposeUiTest { block() }

@OptIn(ExperimentalTestApi::class)
fun ComposeUiTest.setThemedContent(content: @Composable () -> Unit) {
    setContent { HopcrumbTheme(themeMode = ThemeMode.LIGHT, reducedMotion = true, content = content) }
}

/** Records events emitted by a stateless screen. */
class EventRecorder<E> : (E) -> Unit {
    val events = mutableListOf<E>()
    override fun invoke(event: E) {
        events += event
    }
}
