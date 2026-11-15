package app.hopcrumb.platform

import android.app.Activity
import android.app.Application
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContract
import androidx.activity.result.contract.ActivityResultContracts
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.lang.ref.WeakReference

/**
 * The resumed Activity for capabilities that need one (SAF picker, permission prompt, keep-screen-on, launching
 * settings) without holding it: a weak reference fed by `ActivityLifecycleCallbacks` (plan §8.4 `CurrentActivityHolder`).
 * `MainActivity.onCreate` calls [attach] so the Activity Result launchers are registered before STARTED; results that
 * arrive after a configuration change reach the same pending request because the keys are stable.
 */
class CurrentActivityHolder(application: Application) : Application.ActivityLifecycleCallbacks {
    private var current: WeakReference<Activity>? = null
    private var createDocument: ActivityResultLauncher<CreateDocumentRequest>? = null
    private var openDocument: ActivityResultLauncher<Array<String>>? = null
    private var requestPermission: ActivityResultLauncher<String>? = null
    private var pendingDocument: CompletableDeferred<Uri?>? = null
    private var pendingPermission: CompletableDeferred<Boolean>? = null
    private val documentMutex = Mutex()
    private val permissionMutex = Mutex()

    @Volatile private var keepScreenOn = false

    init {
        application.registerActivityLifecycleCallbacks(this)
    }

    val activity: Activity? get() = current?.get()

    /** Context to start activities from: the current Activity, or [fallback] with FLAG_ACTIVITY_NEW_TASK added. */
    fun startActivity(fallback: Context, intent: Intent) {
        val host = activity
        if (host != null) host.startActivity(intent) else fallback.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    /** Registers the Activity Result launchers. Call from `onCreate` of the single Activity. */
    fun attach(activity: ComponentActivity) {
        current = WeakReference(activity)
        val registry = activity.activityResultRegistry
        createDocument = registry.register(KEY_CREATE_DOCUMENT, activity, CreateDocumentContract) { uri ->
            pendingDocument?.complete(uri)
        }
        openDocument = registry.register(KEY_OPEN_DOCUMENT, activity, ActivityResultContracts.OpenDocument()) { uri ->
            pendingDocument?.complete(uri)
        }
        requestPermission = registry.register(KEY_PERMISSION, activity, ActivityResultContracts.RequestPermission()) { granted ->
            pendingPermission?.complete(granted)
        }
    }

    /** Shows the system "save as" picker. [Result.NoActivity] when the app has no Activity to show it from. */
    suspend fun createDocument(suggestedName: String, mimeType: String): Result<Uri?> = documentMutex.withLock {
        val deferred = CompletableDeferred<Uri?>()
        val launched = withContext(Dispatchers.Main.immediate) {
            val launcher = createDocument.takeIf { activity != null } ?: return@withContext false
            pendingDocument = deferred
            runCatching { launcher.launch(CreateDocumentRequest(suggestedName, mimeType)) }.isSuccess
        }
        if (!launched) return Result.failure(IllegalStateException("No activity"))
        try {
            Result.success(deferred.await())
        } finally {
            pendingDocument = null
        }
    }

    /** Shows the system "open" picker for one document of [mimeTypes]. Shares the pending slot with [createDocument]. */
    suspend fun openDocument(mimeTypes: Array<String>): Result<Uri?> = documentMutex.withLock {
        val deferred = CompletableDeferred<Uri?>()
        val launched = withContext(Dispatchers.Main.immediate) {
            val launcher = openDocument.takeIf { activity != null } ?: return@withContext false
            pendingDocument = deferred
            runCatching { launcher.launch(mimeTypes) }.isSuccess
        }
        if (!launched) return Result.failure(IllegalStateException("No activity"))
        try {
            Result.success(deferred.await())
        } finally {
            pendingDocument = null
        }
    }

    /** Shows a runtime permission prompt; false when there is no Activity. */
    suspend fun requestPermission(permission: String): Boolean = permissionMutex.withLock {
        val deferred = CompletableDeferred<Boolean>()
        val launched = withContext(Dispatchers.Main.immediate) {
            val launcher = requestPermission.takeIf { activity != null } ?: return@withContext false
            pendingPermission = deferred
            runCatching { launcher.launch(permission) }.isSuccess
        }
        if (!launched) return false
        try {
            deferred.await()
        } finally {
            pendingPermission = null
        }
    }

    /** Applies FLAG_KEEP_SCREEN_ON to the current window and to every window resumed later until turned off. */
    fun setKeepScreenOn(enabled: Boolean) {
        keepScreenOn = enabled
        activity?.let { host -> host.runOnUiThread { applyKeepScreenOn(host) } }
    }

    private fun applyKeepScreenOn(activity: Activity) {
        if (keepScreenOn) {
            activity.window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            activity.window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    override fun onActivityResumed(activity: Activity) {
        current = WeakReference(activity)
        applyKeepScreenOn(activity)
    }

    override fun onActivityDestroyed(activity: Activity) {
        if (current?.get() === activity) current = null
    }

    override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {
        current = WeakReference(activity)
    }

    override fun onActivityStarted(activity: Activity) = Unit
    override fun onActivityPaused(activity: Activity) = Unit
    override fun onActivityStopped(activity: Activity) = Unit
    override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit

    private companion object {
        const val KEY_CREATE_DOCUMENT = "hopcrumb.createDocument"
        const val KEY_OPEN_DOCUMENT = "hopcrumb.openDocument"
        const val KEY_PERMISSION = "hopcrumb.requestPermission"
    }
}

data class CreateDocumentRequest(val suggestedName: String, val mimeType: String)

/** ACTION_CREATE_DOCUMENT with a per-call MIME type (the stock contract fixes it at construction). */
private object CreateDocumentContract : ActivityResultContract<CreateDocumentRequest, Uri?>() {
    override fun createIntent(context: Context, input: CreateDocumentRequest): Intent =
        Intent(Intent.ACTION_CREATE_DOCUMENT)
            .addCategory(Intent.CATEGORY_OPENABLE)
            .setType(input.mimeType)
            .putExtra(Intent.EXTRA_TITLE, input.suggestedName)

    override fun parseResult(resultCode: Int, intent: Intent?): Uri? =
        intent.takeIf { resultCode == Activity.RESULT_OK }?.data
}
