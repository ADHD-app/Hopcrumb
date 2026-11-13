package com.example.steps.buildlogic

import com.android.build.api.dsl.ApplicationExtension
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.configure

/**
 * `steps.android.app`: `com.android.application` with built-in Kotlin (AGP 9; no kotlin-android plugin).
 * compileSdk 37, targetSdk 36, minSdk 26; R8 on for release; versionCode/versionName from gradle.properties (plan §13.3).
 */
class AndroidAppConventionPlugin : Plugin<Project> {
    override fun apply(target: Project) = with(target) {
        pluginManager.apply("com.android.application")
        val versionName = providers.gradleProperty("app.versionName").get()
        val build = providers.gradleProperty("app.build").get().toInt()
        extensions.configure<ApplicationExtension> {
            compileSdk = libs.int("android-compileSdk")
            defaultConfig {
                minSdk = libs.int("android-minSdk")
                targetSdk = libs.int("android-targetSdk")
                this.versionName = versionName
                versionCode = versionCode(versionName, build)
            }
            buildTypes {
                getByName("release") {
                    isMinifyEnabled = true
                    isShrinkResources = true
                    proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
                }
            }
            compileOptions {
                sourceCompatibility = org.gradle.api.JavaVersion.VERSION_17
                targetCompatibility = org.gradle.api.JavaVersion.VERSION_17
            }
        }
    }
}

/** versionCode = major × 1,000,000 + minor × 10,000 + patch × 100 + build (plan §13.3). */
internal fun versionCode(semver: String, build: Int): Int {
    require(build in 0..99) { "app.build must be 0..99, was $build" }
    val (major, minor, patch) = semver.split('.').map { it.toInt() }
    return major * 1_000_000 + minor * 10_000 + patch * 100 + build
}
