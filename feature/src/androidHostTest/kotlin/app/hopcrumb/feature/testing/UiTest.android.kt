package app.hopcrumb.feature.testing

import android.content.pm.ActivityInfo
import androidx.activity.ComponentActivity
import org.junit.Before
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Robolectric base for the common Compose UI tests (`@RunWith` and `@Config` are inherited).
 * The Android-KMP host tests run without merged resources, so `ComponentActivity` (which `runComposeUiTest`
 * launches) is registered with Robolectric's package manager here.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
actual abstract class UiTest actual constructor() {
    @Before
    fun registerComponentActivity() {
        val context = RuntimeEnvironment.getApplication()
        val info = ActivityInfo().apply {
            name = ComponentActivity::class.java.name
            packageName = context.packageName
        }
        shadowOf(context.packageManager).addOrUpdateActivity(info)
    }
}

actual val textFieldDialogsSupported: Boolean = false
