plugins {
    alias(libs.plugins.hopcrumb.kmp.library)
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            implementation(projects.ai.core)
            implementation(projects.core.domain)
            implementation(projects.core.common)
            implementation(libs.okio)
            implementation(libs.koin.core)
            implementation(libs.llamatik.core)
        }
        commonTest.dependencies {
            implementation(libs.kotlinx.coroutines.test)
            implementation(libs.turbine)
            implementation("com.squareup.okio:okio-fakefilesystem:${libs.versions.okio.get()}")
        }
    }
}
