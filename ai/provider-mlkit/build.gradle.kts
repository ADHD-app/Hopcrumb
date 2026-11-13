plugins {
    alias(libs.plugins.android.library)
}

// Android-only (com.android.library, built-in Kotlin). Gemini Nano through ML Kit Prompt API (plan §6.4.1).
// Consumed only by :androidApp when hopcrumb.includeNano=true (D-31). Host tests: :ai:provider-mlkit:testDebugUnitTest.
android {
    namespace = "app.hopcrumb.ai.provider.mlkit"
    compileSdk = libs.versions.android.compileSdk.get().toInt()
    defaultConfig {
        minSdk = libs.versions.android.minSdk.get().toInt()
        consumerProguardFiles("consumer-rules.pro")
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    implementation(projects.ai.core)
    implementation(projects.core.domain)
    implementation(projects.core.common)
    implementation(libs.mlkit.genai.prompt)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.koin.android)

    testImplementation(libs.junit4)
    testImplementation(libs.kotlin.test)
    testImplementation("org.jetbrains.kotlin:kotlin-test-junit:${libs.versions.kotlin.get()}")
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.turbine)
}
