plugins {
    alias(libs.plugins.hopcrumb.kmp.pure)
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            api(projects.core.domain)
            api(projects.ai.core)
            api(libs.kotlinx.coroutines.test)
            api(libs.turbine)
            api(libs.kotlin.test)
        }
    }
}
