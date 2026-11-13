plugins {
    alias(libs.plugins.hopcrumb.kmp.pure)
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            api(libs.kotlinx.coroutines.core)
            api(libs.kermit)
        }
    }
}
