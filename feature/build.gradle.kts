plugins {
    alias(libs.plugins.hopcrumb.kmp.compose)
    alias(libs.plugins.kotlin.serialization)
}

// Rule 2 (plan §4.3): never :data, :ai:core or :ai:provider-*. AI only through StepWriter / AiStatusRepository.
kotlin {
    sourceSets {
        commonMain.dependencies {
            api(projects.core.domain)
            implementation(projects.core.common)
            api(projects.core.designsystem)
            implementation(projects.platform)
            api(libs.navigation3.ui)
            implementation(libs.lifecycle.viewmodel.compose)
            implementation(libs.lifecycle.runtime.compose)
            implementation(libs.lifecycle.viewmodel.navigation3)
            implementation(libs.kotlinx.serialization.json)
            implementation(libs.koin.core)
            implementation(libs.koin.compose)
            implementation(libs.koin.compose.viewmodel)
        }
        commonTest.dependencies {
            implementation(libs.kotlinx.coroutines.test)
        }
    }
}
