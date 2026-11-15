package app.hopcrumb

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import app.hopcrumb.platform.CurrentActivityHolder
import app.hopcrumb.platform.notifications.NotificationLaunchHandler
import app.hopcrumb.shared.App
import app.hopcrumb.widget.ShareIntake
import org.koin.android.ext.android.inject

/**
 * Edge-to-edge and predictive back (manifest `enableOnBackInvokedCallback`; Navigation 3 handles back).
 * Registers the platform's Activity Result launchers (export picker, notification prompt) and forwards notification
 * taps to `PendingNavigation`.
 */
class MainActivity : ComponentActivity() {
    private val activityHolder: CurrentActivityHolder by inject()
    private val notificationLaunch: NotificationLaunchHandler by inject()
    private val share: ShareIntake by inject()

    @OptIn(ExperimentalComposeUiApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        activityHolder.attach(this)
        if (savedInstanceState == null) route(intent)
        setContent {
            // Test tags become resource ids so UI Automator / e2e tools can find them.
            App(modifier = Modifier.semantics { testTagsAsResourceId = true })
        }
    }

    private fun route(intent: Intent?) {
        if (!share.handle(intent)) notificationLaunch.handle(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        route(intent)
    }
}
