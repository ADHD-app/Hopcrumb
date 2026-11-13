plugins {
    alias(libs.plugins.hopcrumb.kmp.pure)
}

// Rule 1 (plan §4.3): no project dependencies, no library other than kotlinx-coroutines-core.
// Test source sets may use :core:testing (shared fakes); checkModuleRules ignores test configurations.
kotlin {
    sourceSets {
        commonMain.dependencies {
            api(libs.kotlinx.coroutines.core)
        }
        commonTest.dependencies {
            implementation(projects.core.testing)
            implementation(libs.kotlinx.coroutines.test)
            implementation(libs.turbine)
        }
    }
}
