plugins {
    `kotlin-dsl`
}

group = "app.hopcrumb.buildlogic"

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
            id = libs.plugins.hopcrumb.kmp.pure.get().pluginId
            implementationClass = "app.hopcrumb.buildlogic.KmpPureConventionPlugin"
        }
        register("kmpLibrary") {
            id = libs.plugins.hopcrumb.kmp.library.get().pluginId
            implementationClass = "app.hopcrumb.buildlogic.KmpLibraryConventionPlugin"
        }
        register("kmpCompose") {
            id = libs.plugins.hopcrumb.kmp.compose.get().pluginId
            implementationClass = "app.hopcrumb.buildlogic.KmpComposeConventionPlugin"
        }
        register("androidApp") {
            id = libs.plugins.hopcrumb.android.app.get().pluginId
            implementationClass = "app.hopcrumb.buildlogic.AndroidAppConventionPlugin"
        }
    }
}
