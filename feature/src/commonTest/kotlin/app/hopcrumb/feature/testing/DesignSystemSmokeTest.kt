package app.hopcrumb.feature.testing

import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import app.hopcrumb.core.designsystem.component.PrimaryButton
import app.hopcrumb.core.designsystem.resources.Res
import app.hopcrumb.core.designsystem.resources.action_continue
import org.jetbrains.compose.resources.stringResource
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class DesignSystemSmokeTest : UiTest() {
    @Test
    fun primaryButtonShowsResourceTextAndClicks() = uiTest {
        var clicks = 0
        setThemedContent {
            PrimaryButton(stringResource(Res.string.action_continue), onClick = { clicks++ }, modifier = Modifier.testTag("btn"))
        }
        onNodeWithText("Continue").assertIsDisplayed()
        onNodeWithTag("btn").performClick()
        assertEquals(1, clicks)
    }
}
