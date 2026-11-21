package app.hopcrumb.ai.provider.local

import android.app.Activity
import android.app.Application
import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import app.hopcrumb.core.domain.model.ModelFailure
import com.google.android.gms.tasks.Task
import com.google.android.play.core.aipacks.AiPackManager
import com.google.android.play.core.aipacks.AiPackManagerFactory
import com.google.android.play.core.aipacks.AiPackState
import com.google.android.play.core.aipacks.AiPackStateUpdateListener
import com.google.android.play.core.aipacks.model.AiPackErrorCode
import com.google.android.play.core.aipacks.model.AiPackStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.lang.ref.WeakReference
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Channel A (plan §6.8): the model comes from Google Play as an on-demand AI pack (`:aipack-helper-primary`,
 * `:aipack-helper-small`), so the base download stays small and no server of ours is involved. Play keeps the file in
 * the app's internal storage; [locate] returns `<pack assets>/<fileName>`, which llama.cpp reads like any other file.
 * Release builds wrap it in [DetachingStoreDelivery], which moves the file out of the pack and removes the pack, so app
 * updates do not download it again.
 *
 * - Wi-Fi only on: Play's WAITING_FOR_WIFI is reported as [DeliveryEvent.WaitingForWifi] and Play continues on Wi-Fi.
 * - Wi-Fi only off: above 200 MB on mobile data Play asks for consent; the delivery shows Play's dialog from the resumed
 *   Activity ([DeliveryEvent.NeedsUserConfirmation]).
 * - Pause cancels the Play request; Resume fetches again (ModelManager calls [fetch] again).
 * - Packs exist only in installs from Play (or `bundletool --local-testing`); a sideloaded APK gets an error, so debug
 *   builds keep the side-load / HTTP channels (DeliveryChoice).
 */
class PlayAiPackDelivery(
    context: Context,
    private val manager: AiPackManager = AiPackManagerFactory.getInstance(context.applicationContext),
) : ModelDelivery {

    private val activities = ResumedActivityTracker(context.applicationContext as Application)

    @Volatile private var activePack: String? = null

    /** Play installs and updates the pack itself (also with each app update). */
    override val storeManaged: Boolean get() = true

    override fun fetch(entry: ModelManifestEntry, wifiOnly: Boolean): Flow<DeliveryEvent> {
        val pack = entry.packName() ?: return flowOf(DeliveryEvent.Failed(ModelFailure.UNKNOWN))
        return callbackFlow {
            activePack = pack
            var done = false
            var confirmationShown = false

            fun finish(event: DeliveryEvent) {
                if (done) return
                done = true
                trySend(event)
                channel.close()
            }

            val lock = Any()

            // Play calls the listener on the main thread; the fetch result arrives on the collector's dispatcher.
            fun handle(state: AiPackState): Unit = synchronized(lock) {
                if (done || state.name() != pack) return
                when (state.status()) {
                    AiPackStatus.PENDING -> trySend(DeliveryEvent.Progress(0L, entry.sizeBytes))
                    AiPackStatus.DOWNLOADING, AiPackStatus.TRANSFERRING ->
                        trySend(DeliveryEvent.Progress(scaled(state, entry.sizeBytes), entry.sizeBytes))
                    AiPackStatus.COMPLETED -> finish(
                        locateSync(entry)?.let { DeliveryEvent.Delivered(it) } ?: DeliveryEvent.Failed(ModelFailure.UNKNOWN),
                    )
                    AiPackStatus.WAITING_FOR_WIFI -> if (wifiOnly) {
                        trySend(DeliveryEvent.WaitingForWifi)
                    } else {
                        trySend(DeliveryEvent.NeedsUserConfirmation)
                        if (!confirmationShown) confirmationShown = true.also { launch { askForConfirmation() } }
                    }
                    AiPackStatus.REQUIRES_USER_CONFIRMATION -> {
                        trySend(DeliveryEvent.NeedsUserConfirmation)
                        if (!confirmationShown) confirmationShown = true.also { launch { askForConfirmation() } }
                    }
                    AiPackStatus.FAILED -> finish(DeliveryEvent.Failed(failureOf(state.errorCode())))
                    // Cancelled outside a pause (for example from Play): retryable like a lost network.
                    AiPackStatus.CANCELED -> finish(DeliveryEvent.Failed(ModelFailure.NO_NETWORK))
                    else -> Unit // UNKNOWN, NOT_INSTALLED: wait for the next update
                }
            }

            locateSync(entry)?.let { path ->
                finish(DeliveryEvent.Delivered(path))
                awaitClose { }
                return@callbackFlow
            }

            val listener = AiPackStateUpdateListener { state -> handle(state) }
            manager.registerListener(listener)
            try {
                val states = manager.fetch(listOf(pack)).await()
                states.packStates()[pack]?.let(::handle)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Throwable) {
                synchronized(lock) { finish(DeliveryEvent.Failed(failureOf(e))) }
            }
            awaitClose { manager.unregisterListener(listener) }
        }
    }

    override suspend fun pause() {
        activePack?.let { runCatching { manager.cancel(listOf(it)) } }
    }

    override suspend fun resume() = Unit

    override suspend fun cancel() {
        activePack?.let { runCatching { manager.cancel(listOf(it)) } }
        activePack = null
    }

    override suspend fun remove(entry: ModelManifestEntry) {
        val pack = entry.packName() ?: return
        runCatching { manager.cancel(listOf(pack)) }
        runCatching { manager.removePack(pack).await() }
    }

    override suspend fun locate(entry: ModelManifestEntry): String? = locateSync(entry)

    private fun locateSync(entry: ModelManifestEntry): String? {
        val pack = entry.packName() ?: return null
        val assets = runCatching { manager.getPackLocation(pack)?.assetsPath() }.getOrNull() ?: return null
        return File(assets, entry.fileName).takeIf { it.isFile }?.absolutePath
    }

    /** Play's mobile-data / unrecognised-install dialog, shown from the resumed Activity. False when there is none. */
    private suspend fun askForConfirmation(): Boolean = withContext(Dispatchers.Main.immediate) {
        val activity = activities.resumed as? ComponentActivity ?: return@withContext false
        var launcher: ActivityResultLauncher<IntentSenderRequest>? = null
        launcher = activity.activityResultRegistry.register(
            CONFIRM_KEY,
            ActivityResultContracts.StartIntentSenderForResult(),
        ) { launcher?.unregister() }
        runCatching { manager.showConfirmationDialog(launcher) }.getOrDefault(false).also { shown ->
            if (!shown) launcher.unregister()
        }
    }

    internal companion object {
        private const val CONFIRM_KEY = "hopcrumb.aiPackConfirmation"

        fun ModelManifestEntry.packName(): String? =
            sources.firstNotNullOfOrNull { (it as? ModelSource.PlayAiPack)?.packName }

        /** Play reports compressed transfer bytes; the UI shows MB of the model file, so scale to [size]. */
        fun scaled(state: AiPackState, size: Long): Long {
            val total = state.totalBytesToDownload()
            if (total <= 0L) return 0L
            return (state.bytesDownloaded().coerceIn(0L, total).toDouble() / total * size).toLong()
        }

        fun failureOf(code: Int): ModelFailure = when (code) {
            AiPackErrorCode.INSUFFICIENT_STORAGE -> ModelFailure.NO_SPACE
            AiPackErrorCode.NETWORK_ERROR -> ModelFailure.NO_NETWORK
            else -> ModelFailure.UNKNOWN
        }

        private fun failureOf(error: Throwable): ModelFailure {
            // AiPackException carries the error code; read it reflectively to stay off the obfuscated internals.
            val code = runCatching { error.javaClass.getMethod("getErrorCode").invoke(error) as Int }.getOrNull()
            return code?.let(::failureOf) ?: ModelFailure.UNKNOWN
        }
    }
}

/** The resumed Activity, weakly held, for Play's confirmation dialog. */
private class ResumedActivityTracker(application: Application) : Application.ActivityLifecycleCallbacks {
    private var current: WeakReference<Activity>? = null
    val resumed: Activity? get() = current?.get()

    init {
        application.registerActivityLifecycleCallbacks(this)
    }

    override fun onActivityResumed(activity: Activity) {
        current = WeakReference(activity)
    }

    override fun onActivityPaused(activity: Activity) {
        if (current?.get() === activity) current = null
    }

    override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
    override fun onActivityStarted(activity: Activity) = Unit
    override fun onActivityStopped(activity: Activity) = Unit
    override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
    override fun onActivityDestroyed(activity: Activity) = Unit
}

private suspend fun <T> Task<T>.await(): T = suspendCancellableCoroutine { cont ->
    addOnSuccessListener { cont.resume(it) }
    addOnFailureListener { cont.resumeWithException(it) }
    addOnCanceledListener { cont.cancel() }
}
