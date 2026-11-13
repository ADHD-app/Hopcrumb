plugins {
    alias(libs.plugins.hopcrumb.kmp.pure)
}

// Rule 1 (plan §4.3): no project dependencies, no library other than kotlinx-coroutines-core.
kotlin {
    sourceSets {
        commonMain.dependencies {
            api(libs.kotlinx.coroutines.core)
        }
        commonTest.dependencies {
            implementation(libs.kotlinx.coroutines.test)
        }
    }
}
