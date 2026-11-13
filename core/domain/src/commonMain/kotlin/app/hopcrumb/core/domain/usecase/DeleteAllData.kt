package app.hopcrumb.core.domain.usecase

import app.hopcrumb.core.domain.port.DataEraser
import app.hopcrumb.core.domain.port.FocusTimerSurface
import app.hopcrumb.core.domain.port.NotificationScheduler

/**
 * "Delete all my data" after two confirmations (AC-F11-5): cancels every scheduled notification, clears the timer
 * surface, then wipes every row and settings file through [DataEraser] (which keeps the Plus purchase and the
 * downloaded model). The UI returns to O1 afterwards.
 */
class DeleteAllData(
    private val eraser: DataEraser,
    private val scheduler: NotificationScheduler,
    private val timerSurface: FocusTimerSurface,
) {
    suspend operator fun invoke() {
        scheduler.cancelAll()
        timerSurface.clear()
        eraser.deleteAll()
    }
}
