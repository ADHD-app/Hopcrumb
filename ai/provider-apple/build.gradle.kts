plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.kotlin.serialization)
}

// iOS-only KMP module: FoundationModelsProvider, an adapter over NativeLlmBridge (plan §6.4.2).
kotlin {
    jvmToolchain(17)
    iosArm64()
    iosSimulatorArm64()
    sourceSets {
        iosMain.dependencies {
            implementation(projects.ai.core)
            implementation(projects.core.domain)
            implementation(projects.core.common)
            implementation(projects.bridge)
            implementation(libs.koin.core)
            implementation(libs.kotlinx.serialization.json)
        }
        iosTest.dependencies {
            implementation(libs.kotlin.test)
            implementation(libs.kotlinx.coroutines.test)
            implementation(libs.turbine)
        }
    }
}
