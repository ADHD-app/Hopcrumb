plugins {
    alias(libs.plugins.hopcrumb.kmp.pure)
    alias(libs.plugins.kotlin.serialization)
}

// Rule 3 (plan §4.3): depends only on :core:domain and :core:common.
kotlin {
    sourceSets {
        commonMain.dependencies {
            api(projects.core.domain)
            implementation(projects.core.common)
            implementation(libs.kotlinx.serialization.json)
            implementation(libs.koin.core)
        }
        commonTest.dependencies {
            implementation(libs.kotlinx.coroutines.test)
        }
    }
}
