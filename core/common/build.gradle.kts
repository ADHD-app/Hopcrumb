plugins {
    alias(libs.plugins.steps.kmp.pure)
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            api(libs.kotlinx.coroutines.core)
            api(libs.kermit)
        }
    }
}
