plugins {
    alias(libs.plugins.steps.android.app)
    alias(libs.plugins.kotlin.compose)
}

// D-31 / OD-3: Gemini Nano tier compiled in or out. `-Psteps.includeNano=false` swaps src/nano for src/noNano
// and drops :ai:provider-mlkit (and ML Kit) from the APK.
val includeNano = providers.gradleProperty("steps.includeNano").map(String::toBoolean).getOrElse(true)
val localTierEnabled = providers.gradleProperty("steps.localTierEnabled").map(String::toBoolean).getOrElse(true)
val modelDelivery = providers.gradleProperty("steps.modelDelivery").getOrElse("aipack")

android {
    namespace = "com.example.steps"
    defaultConfig {
        applicationId = "com.example.steps"
        buildConfigField("boolean", "INCLUDE_NANO", includeNano.toString())
        buildConfigField("boolean", "LOCAL_TIER_ENABLED", localTierEnabled.toString())
        buildConfigField("String", "MODEL_DELIVERY", "\"$modelDelivery\"")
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
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.core.ktx)
    implementation(libs.compose.runtime)
    implementation(libs.compose.ui)
    implementation(libs.koin.android)
    implementation(libs.koin.core)
}
