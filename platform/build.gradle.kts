// Robolectric tests read the notification strings, the chime and the small icon from the merged resources. The
// convention plugin reads this flag when it is applied (same switch as hopcrumb.kmp.compose), so set it first.
buildscript { project.extensions.extraProperties["hopcrumb.hostTestAndroidResources"] = true }

plugins {
    alias(libs.plugins.hopcrumb.kmp.library)
}

kotlin {
    android {
        androidResources { enable = true }
    }
    listOf(iosArm64(), iosSimulatorArm64()).forEach { target ->
        // os_proc_available_memory() (plan §8.8, §12.7) is not in the Kotlin/Native platform libraries.
        target.compilations.getByName("main").cinterops.create("osproc") {
            definitionFile.set(project.file("src/nativeInterop/cinterop/osproc.def"))
        }
    }
    sourceSets {
        commonMain.dependencies {
            api(projects.core.domain)
            implementation(projects.core.common)
            implementation(libs.koin.core)
            implementation(libs.kotlinx.coroutines.core)
            implementation(libs.kotlinx.datetime)
        }
        androidMain.dependencies {
            implementation(libs.koin.android)
            implementation(libs.androidx.core.ktx)
            implementation(libs.lifecycle.process)
            implementation(libs.kotlinx.coroutines.android)
            // ComponentActivity + Activity Result API (SAF create-document, POST_NOTIFICATIONS); same pin as activity-compose.
            implementation("androidx.activity:activity:${libs.versions.activity.compose.get()}")
        }
        iosMain.dependencies {
            implementation(projects.bridge)
            // The Live Activity payload (LiveActivityJson); builder API only, no serialization plugin.
            implementation(libs.kotlinx.serialization.json)
        }
        commonTest.dependencies {
            implementation(projects.core.testing)
            implementation(libs.kotlinx.coroutines.test)
        }
        getByName("androidHostTest").dependencies {
            implementation(libs.robolectric)
            implementation(libs.junit4)
            implementation(libs.koin.test)
        }
    }
}
