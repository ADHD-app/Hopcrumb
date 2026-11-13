package app.hopcrumb.buildlogic

import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.configure
import org.gradle.kotlin.dsl.dependencies
import org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension

/**
 * `hopcrumb.kmp.compose`: `hopcrumb.kmp.library` + Compose Multiplatform + Compose compiler.
 * Android resources on (Compose resources need them with the Android-KMP plugin), also in host tests (Robolectric
 * Compose UI tests need the R classes and the test manifest), device tests on,
 * Compose tooling on `androidRuntimeClasspath`.
 */
class KmpComposeConventionPlugin : Plugin<Project> {
    override fun apply(target: Project) = with(target) {
        extensions.extraProperties.set(HOST_TEST_RESOURCES, true)
        pluginManager.apply(KmpLibraryConventionPlugin::class.java)
        pluginManager.apply("org.jetbrains.compose")
        pluginManager.apply("org.jetbrains.kotlin.plugin.compose")
        extensions.configure<KotlinMultiplatformExtension> {
            androidLibrary {
                androidResources { enable = true }
                withDeviceTest {
                    instrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
                }
            }
            sourceSets.getByName("commonMain").dependencies {
                implementation(libs.lib("compose-runtime"))
                implementation(libs.lib("compose-foundation"))
                implementation(libs.lib("compose-ui"))
                implementation(libs.lib("compose-material3"))
                implementation(libs.lib("compose-resources"))
                implementation(libs.lib("compose-ui-tooling-preview"))
            }
        }
        dependencies {
            "androidRuntimeClasspath"(libs.lib("compose-ui-tooling"))
        }
    }
}
