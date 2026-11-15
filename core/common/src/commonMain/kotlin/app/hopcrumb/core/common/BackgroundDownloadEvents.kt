package app.hopcrumb.core.common

/**
 * iOS: the hand-off between `application(_:handleEventsForBackgroundURLSession:completionHandler:)` (Swift AppDelegate)
 * and the background `URLSession` of the helper download (`IosBackgroundModelDelivery`). iOS relaunches the app in the
 * background when that session needs it; the app must call the completion handler once the session has delivered its
 * events, so the system can take a new snapshot and suspend it again.
 *
 * The two sides can arrive in either order: [handle] keeps the handler until [eventsDelivered], or calls it at once when
 * the events were already delivered. **Both are called on the main thread** (the delivery hops there), so no lock.
 * Pure Kotlin so `:shared` and `:ai:provider-local` both reach it; unused on Android.
 */
object BackgroundDownloadEvents {
    private var pending: (() -> Unit)? = null
    private var delivered = false

    /** From the AppDelegate, on the main thread. */
    fun handle(completion: () -> Unit) {
        if (delivered) {
            delivered = false
            completion()
        } else {
            pending = completion
        }
    }

    /** From the session delegate (`URLSessionDidFinishEventsForBackgroundURLSession`), on the main thread. */
    fun eventsDelivered() {
        val handler = pending
        pending = null
        if (handler == null) delivered = true else handler()
    }
}
