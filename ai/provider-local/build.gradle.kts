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
            // Plan §6.8 channel B: the resumable HTTP model download (HttpModelDelivery; iOS uses a background URLSession).
            implementation(libs.ktor.client.core)
        }
        androidMain.dependencies {
            implementation(libs.ktor.client.okhttp)
            // Plan §6.8 channel A: Play AI packs (PlayAiPackDelivery). Its confirmation dialog takes an Activity Result
            // launcher, so androidx.activity is on the compile classpath (same pin as activity-compose).
            implementation(libs.play.ai.delivery)
            implementation("androidx.activity:activity:${libs.versions.activity.compose.get()}")
        }
        commonTest.dependencies {
            implementation(libs.kotlinx.coroutines.test)
            implementation(libs.turbine)
            implementation(libs.ktor.client.mock)
            implementation("com.squareup.okio:okio-fakefilesystem:${libs.versions.okio.get()}")
        }
    }
}
