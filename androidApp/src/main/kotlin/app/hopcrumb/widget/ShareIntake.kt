package app.hopcrumb.widget

import android.content.Context
import android.content.Intent
import app.hopcrumb.core.domain.usecase.AddToDumpDraft
import app.hopcrumb.core.domain.usecase.ObserveNextStep
import app.hopcrumb.platform.LaunchTarget
import app.hopcrumb.platform.PendingNavigation
import app.hopcrumb.platform.PlatformScope
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch

/**
 * `ACTION_SEND` text/plain (docs/plans/WIDGETS.md W5): the text joins the end of the brain-dump draft and Brain dump
 * opens with it. Never processed by itself (AC-V2-4-3).
 */
class ShareIntake(
    private val addToDumpDraft: AddToDumpDraft,
    private val pending: PendingNavigation,
    private val scope: PlatformScope,
) {
    fun handle(intent: Intent?): Boolean {
        if (intent?.action != Intent.ACTION_SEND || intent.type?.startsWith("text/") != true) return false
        val text = listOfNotNull(intent.getStringExtra(Intent.EXTRA_SUBJECT), intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString())
            .filter { it.isNotBlank() }
            .distinct()
            .joinToString("\n")
        scope.scope.launch {
            addToDumpDraft(text)
            pending.post(LaunchTarget.BrainDump)
        }
        return true
    }
}

/**
 * Keeps placed widgets in step with the app (AC-V2-4-1): every change to Home's next step redraws them. Started from
 * `HopcrumbApplication`, so it also runs when a receiver (lock-screen Done, a reminder) wakes the process.
 */
class WidgetRefresher(
    private val context: Context,
    private val observeNextStep: ObserveNextStep,
    private val scope: PlatformScope,
) {
    fun start() {
        scope.scope.launch {
            observeNextStep().drop(1).collect { state -> runCatching { NextStepWidgetProvider.renderAll(context, state) } }
        }
    }
}
