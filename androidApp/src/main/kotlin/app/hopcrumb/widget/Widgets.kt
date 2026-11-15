package app.hopcrumb.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.SizeF
import android.view.View
import android.widget.RemoteViews
import app.hopcrumb.R as AppR
import app.hopcrumb.core.domain.model.StepId
import app.hopcrumb.core.domain.model.TaskId
import app.hopcrumb.core.domain.usecase.NextStepWidgetState
import app.hopcrumb.core.domain.usecase.ObserveNextStep
import app.hopcrumb.core.domain.usecase.WidgetDone
import app.hopcrumb.platform.LaunchTarget
import app.hopcrumb.platform.PlatformScope
import app.hopcrumb.platform.R
import app.hopcrumb.platform.notifications.NotificationIntents
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.koin.core.component.KoinComponent
import org.koin.core.component.get

private const val FLAGS = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT

private fun openPending(context: Context, target: LaunchTarget, requestCode: Int): PendingIntent =
    PendingIntent.getActivity(context, requestCode, NotificationIntents.openAppIntent(context, target, null), FLAGS)

/**
 * The next-step widget (docs/plans/WIDGETS.md W1–W3, W8): Home's Now task, its next step and "Step 2 of 6". Small: the
 * step and Start. Medium (wide) adds the task title and Done. Large (wide and tall) adds the next three steps, never
 * actionable. Empty: "All clear. Tap to dump what's in your head." Plain RemoteViews: no WorkManager, no permission.
 */
class NextStepWidgetProvider : AppWidgetProvider(), KoinComponent {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val pending = goAsync()
        get<PlatformScope>().scope.launch {
            try {
                render(context, manager, ids, get<ObserveNextStep>()().first())
            } finally {
                pending.finish()
            }
        }
    }

    companion object {

        /** Redraws every placed next-step widget with [state]. */
        fun renderAll(context: Context, state: NextStepWidgetState) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, NextStepWidgetProvider::class.java))
            if (ids.isNotEmpty()) render(context, manager, ids, state)
        }

        private fun render(context: Context, manager: AppWidgetManager, ids: IntArray, state: NextStepWidgetState) {
            val views = when (state) {
                NextStepWidgetState.Empty -> RemoteViews(context.packageName, AppR.layout.hc_widget_next_empty).apply {
                    setOnClickPendingIntent(AppR.id.widget_root, openPending(context, LaunchTarget.BrainDump, 1))
                }
                is NextStepWidgetState.Step -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    RemoteViews(
                        mapOf(
                            SizeF(110f, 110f) to stepViews(context, state, wide = false, tall = false),
                            SizeF(250f, 110f) to stepViews(context, state, wide = true, tall = false),
                            SizeF(250f, 250f) to stepViews(context, state, wide = true, tall = true),
                        ),
                    )
                } else {
                    stepViews(context, state, wide = true, tall = false)
                }
            }
            ids.forEach { manager.updateAppWidget(it, views) }
        }

        private fun stepViews(context: Context, s: NextStepWidgetState.Step, wide: Boolean, tall: Boolean): RemoteViews =
            RemoteViews(context.packageName, AppR.layout.hc_widget_next_step).apply {
                val start = openPending(context, LaunchTarget.Focus(s.taskId.value), 2)
                setTextViewText(AppR.id.widget_title, s.taskTitle)
                setViewVisibility(AppR.id.widget_title, if (wide) View.VISIBLE else View.GONE)
                setTextViewText(AppR.id.widget_progress, context.getString(R.string.hc_widget_progress, s.stepNumber, s.stepCount))
                setTextViewText(AppR.id.widget_step, s.stepText)
                val upcoming = if (tall && s.upcoming.isNotEmpty()) {
                    context.getString(R.string.hc_widget_next_up) + "\n" + s.upcoming.joinToString("\n") { "· $it" }
                } else {
                    null
                }
                setTextViewText(AppR.id.widget_upcoming, upcoming.orEmpty())
                setViewVisibility(AppR.id.widget_upcoming, if (upcoming != null) View.VISIBLE else View.GONE)
                setOnClickPendingIntent(AppR.id.widget_root, start)
                setOnClickPendingIntent(AppR.id.widget_start, start)
                val showDone = wide && s.canComplete
                setViewVisibility(AppR.id.widget_done, if (showDone) View.VISIBLE else View.GONE)
                if (showDone) {
                    val done = Intent(context, WidgetDoneReceiver::class.java)
                        .setAction(WidgetDoneReceiver.ACTION_DONE)
                        .putExtra(WidgetDoneReceiver.EXTRA_TASK, s.taskId.value)
                        .putExtra(WidgetDoneReceiver.EXTRA_STEP, s.stepId.value)
                    setOnClickPendingIntent(AppR.id.widget_done, PendingIntent.getBroadcast(context, 3, done, FLAGS))
                }
            }
    }
}

/**
 * Done on the next-step widget (AC-V2-4-2). Not exported: only the widget's own PendingIntent reaches it. Guarded by
 * the step the widget showed; the refresher redraws the widget on the change.
 */
class WidgetDoneReceiver : BroadcastReceiver(), KoinComponent {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_DONE) return
        val task = intent.getStringExtra(EXTRA_TASK) ?: return
        val step = intent.getStringExtra(EXTRA_STEP) ?: return
        val pending = goAsync()
        get<PlatformScope>().scope.launch {
            try {
                get<WidgetDone>()(TaskId(task), StepId(step))
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val ACTION_DONE = "app.hopcrumb.widget.action.DONE"
        const val EXTRA_TASK = "task"
        const val EXTRA_STEP = "step"
    }
}

/** The 1×1 "Dump" widget: opens Brain dump with the keyboard up (AC-F2-5). */
class DumpWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val views = RemoteViews(context.packageName, AppR.layout.hc_widget_dump).apply {
            setOnClickPendingIntent(AppR.id.widget_root, openPending(context, LaunchTarget.BrainDump, 4))
        }
        ids.forEach { manager.updateAppWidget(it, views) }
    }
}
