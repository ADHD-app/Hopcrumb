plugins {
    alias(libs.plugins.hopcrumb.kmp.library)
}

kotlin {
    android {
        androidResources { enable = true }
    }
    sourceSets {
        commonMain.dependencies {
            api(projects.core.domain)
            implementation(projects.core.common)
            implementation(libs.koin.core)
        }
        androidMain.dependencies {
            implementation(libs.koin.android)
            implementation(libs.androidx.core.ktx)
            implementation(libs.lifecycle.process)
        }
        iosMain.dependencies {
            implementation(projects.bridge)
        }
    }
}
