plugins {
    alias(libs.plugins.hopcrumb.kmp.compose)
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
    packageOfResClass = "app.hopcrumb.core.designsystem.resources"
    generateResClass = always
}
