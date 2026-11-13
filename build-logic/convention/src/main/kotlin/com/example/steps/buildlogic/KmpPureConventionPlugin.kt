package com.example.steps.buildlogic

import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.configure
import org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension

/** `steps.kmp.pure`: pure Kotlin, targets jvm + iosArm64 + iosSimulatorArm64, no Android plugin (D-26). */
class KmpPureConventionPlugin : Plugin<Project> {
    override fun apply(target: Project) = with(target) {
        pluginManager.apply("org.jetbrains.kotlin.multiplatform")
        extensions.configure<KotlinMultiplatformExtension> {
            jvmToolchain(17)
            jvm()
            iosArm64()
            iosSimulatorArm64()
            configureCommon(this@with)
        }
    }
}

internal fun KotlinMultiplatformExtension.configureCommon(project: Project) {
    sourceSets.getByName("commonTest").dependencies {
        implementation(project.libs.lib("kotlin-test"))
    }
}
