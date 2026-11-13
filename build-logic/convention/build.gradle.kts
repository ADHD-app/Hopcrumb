plugins {
    `kotlin-dsl`
}

group = "com.example.steps.buildlogic"

kotlin {
    jvmToolchain(17)
}

dependencies {
    // compileOnly: the root build puts the real plugins on the classpath with `apply false`.
    compileOnly(libs.android.gradlePlugin)
    compileOnly(libs.kotlin.gradlePlugin)
    compileOnly(libs.compose.gradlePlugin)
    compileOnly(libs.compose.compiler.gradlePlugin)
}

gradlePlugin {
    plugins {
        register("kmpPure") {
            id = libs.plugins.steps.kmp.pure.get().pluginId
            implementationClass = "com.example.steps.buildlogic.KmpPureConventionPlugin"
        }
        register("kmpLibrary") {
            id = libs.plugins.steps.kmp.library.get().pluginId
            implementationClass = "com.example.steps.buildlogic.KmpLibraryConventionPlugin"
        }
        register("kmpCompose") {
            id = libs.plugins.steps.kmp.compose.get().pluginId
            implementationClass = "com.example.steps.buildlogic.KmpComposeConventionPlugin"
        }
        register("androidApp") {
            id = libs.plugins.steps.android.app.get().pluginId
            implementationClass = "com.example.steps.buildlogic.AndroidAppConventionPlugin"
        }
    }
}
