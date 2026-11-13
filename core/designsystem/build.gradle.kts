plugins {
    alias(libs.plugins.steps.kmp.compose)
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            // Enums only (plan §4.2).
            implementation(projects.core.domain)
        }
    }
}

compose.resources {
    publicResClass = true
    packageOfResClass = "com.example.steps.core.designsystem.resources"
    generateResClass = always
}
