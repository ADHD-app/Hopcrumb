plugins {
    alias(libs.plugins.hopcrumb.android.app)
    alias(libs.plugins.kotlin.compose)
}

// D-31 / OD-3: Gemini Nano tier compiled in or out. `-Phopcrumb.includeNano=false` swaps src/nano for src/noNano
// and drops :ai:provider-mlkit (and ML Kit) from the APK.
val includeNano = providers.gradleProperty("hopcrumb.includeNano").map(String::toBoolean).getOrElse(true)
val localTierEnabled = providers.gradleProperty("hopcrumb.localTierEnabled").map(String::toBoolean).getOrElse(true)
val modelDelivery = providers.gradleProperty("hopcrumb.modelDelivery").getOrElse("aipack")

// Llamatik native libraries (whisper is DT_NEEDED by llama_jni, libomp by ggml-base: all-or-nothing per ABI).
val llamatikLibs = listOf("libllama*.so", "libggml*.so", "libwhisper.so", "libomp.so")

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
    packaging {
        jniLibs {
            // RESULTS.md "Android packaging": libparakeet.so is never loaded (not DT_NEEDED, no System.loadLibrary).
            excludes += "**/libparakeet.so"
            // LOCAL requires arm64 (§6.3.2), so 32-bit ABIs keep the app (NONE tier) but drop Llamatik (~100 MB).
            for (abi in listOf("armeabi-v7a", "x86")) {
                excludes += llamatikLibs.map { "lib/$abi/$it" }
            }
        }
    }
    sourceSets {
        getByName("main") {
            kotlin.directories += if (includeNano) "src/nano/kotlin" else "src/noNano/kotlin"
        }
    }
}

// Release only: x86_64 devices are not arm64 either; debug keeps x86_64 Llamatik for emulator tests.
androidComponents {
    onVariants(selector().withBuildType("release")) { v ->
        llamatikLibs.forEach { v.packaging.jniLibs.excludes.add("lib/x86_64/$it") }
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
