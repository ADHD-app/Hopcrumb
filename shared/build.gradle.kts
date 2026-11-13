plugins {
    alias(libs.plugins.hopcrumb.kmp.compose)
}

// D-31 / OD-9: LOCAL tier compiled in or out. `-Phopcrumb.localTierEnabled=false` swaps src/localOn for src/localOff
// and drops :ai:provider-local (and Llamatik's native code) from the build.
val localTierEnabled = providers.gradleProperty("hopcrumb.localTierEnabled").map(String::toBoolean).getOrElse(true)

kotlin {
    listOf(iosArm64(), iosSimulatorArm64()).forEach { target ->
        target.binaries.framework {
            baseName = "Shared" // what Swift imports
            isStatic = true
            binaryOption("bundleId", "app.hopcrumb.shared")
            export(projects.bridge) // Swift sees the bridge interfaces with clean names
        }
    }

    sourceSets {
        commonMain {
            kotlin.srcDir(if (localTierEnabled) "src/localOn/kotlin" else "src/localOff/kotlin")
            dependencies {
                implementation(projects.core.domain)
                implementation(projects.core.common)
                implementation(projects.core.designsystem)
                implementation(projects.data)
                implementation(projects.ai.core)
                implementation(projects.platform)
                implementation(projects.feature)
                if (localTierEnabled) implementation(projects.ai.providerLocal)
                implementation(libs.navigation3.ui)
                implementation(libs.lifecycle.viewmodel.navigation3)
                implementation(libs.lifecycle.runtime.compose)
                implementation(libs.lifecycle.viewmodel.compose)
                implementation(libs.koin.core)
                implementation(libs.koin.compose)
                implementation(libs.koin.compose.viewmodel)
            }
        }
        androidMain.dependencies {
            implementation(libs.koin.android)
        }
        commonTest.dependencies {
            implementation(projects.core.testing)
            implementation(libs.kotlinx.datetime) // NoOpCapabilities: LocalTimeCalculator
            implementation(libs.kotlinx.coroutines.test)
            implementation(libs.koin.test)
        }
        getByName("androidHostTest").dependencies {
            implementation(libs.junit4)
        }
        iosMain.dependencies {
            api(projects.bridge)
            implementation(projects.ai.providerApple)
        }
    }
}
