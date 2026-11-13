package app.hopcrumb.buildlogic

import com.android.build.api.dsl.KotlinMultiplatformAndroidLibraryTarget
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.plugins.ExtensionAware
import org.gradle.kotlin.dsl.configure
import org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension

/**
 * `hopcrumb.kmp.library`: Kotlin Multiplatform + `com.android.kotlin.multiplatform.library`.
 * Targets: android (namespace from the module path, compileSdk 37, minSdk 26, host tests on), iosArm64, iosSimulatorArm64.
 */
class KmpLibraryConventionPlugin : Plugin<Project> {
    override fun apply(target: Project) = with(target) {
        pluginManager.apply("org.jetbrains.kotlin.multiplatform")
        pluginManager.apply("com.android.kotlin.multiplatform.library")
        extensions.configure<KotlinMultiplatformExtension> {
            jvmToolchain(17)
            androidLibrary {
                namespace = hopcrumbNamespace
                compileSdk = libs.int("android-compileSdk")
                minSdk = libs.int("android-minSdk")
                withHostTest {}
            }
            iosArm64()
            iosSimulatorArm64()
            configureCommon(this@with)
        }
    }
}

/** Configures the Android target created by the Android-KMP plugin (`kotlin { android { … } }` in build scripts). */
fun KotlinMultiplatformExtension.androidLibrary(block: KotlinMultiplatformAndroidLibraryTarget.() -> Unit) {
    (this as ExtensionAware).extensions.configure<KotlinMultiplatformAndroidLibraryTarget>("android", block)
}
