plugins {
    alias(libs.plugins.hopcrumb.android.app)
    alias(libs.plugins.kotlin.compose)
}

// D-31 / OD-3: Gemini Nano tier compiled in or out. `-Phopcrumb.includeNano=false` swaps src/nano for src/noNano
// and drops :ai:provider-mlkit (and ML Kit) from the APK.
val includeNano = providers.gradleProperty("hopcrumb.includeNano").map(String::toBoolean).getOrElse(true)
val localTierEnabled = providers.gradleProperty("hopcrumb.localTierEnabled").map(String::toBoolean).getOrElse(true)
val modelDelivery = providers.gradleProperty("hopcrumb.modelDelivery").getOrElse("aipack")

android {
    namespace = "app.hopcrumb"
    defaultConfig {
        applicationId = "app.hopcrumb"
        buildConfigField("boolean", "INCLUDE_NANO", includeNano.toString())
        buildConfigField("boolean", "LOCAL_TIER_ENABLED", localTierEnabled.toString())
        buildConfigField("String", "MODEL_DELIVERY", "\"$modelDelivery\"")
    }
    buildTypes {
        // Plan §0.5: debug builds install side by side as app.hopcrumb.debug.
        getByName("debug") { applicationIdSuffix = ".debug" }
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    sourceSets {
        getByName("main") {
            kotlin.directories += if (includeNano) "src/nano/kotlin" else "src/noNano/kotlin"
        }
    }
}

dependencies {
    implementation(projects.shared)
    if (includeNano) implementation(projects.ai.providerMlkit)
    // :core:common is needed for AppConfig; :shared does not re-export it.
    implementation(projects.core.common)
    // Notification channels, CurrentActivityHolder and NotificationLaunchHandler (MainActivity, HopcrumbApplication).
    implementation(projects.platform)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.core.ktx)
    implementation(libs.compose.runtime)
    implementation(libs.compose.ui)
    implementation(libs.koin.android)
    implementation(libs.koin.core)
}
