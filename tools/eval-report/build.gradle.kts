plugins {
    alias(libs.plugins.kotlin.jvm)
    application
}

kotlin {
    jvmToolchain(17)
}

application {
    mainClass = "app.hopcrumb.tools.evalreport.MainKt"
}

dependencies {
    implementation(projects.ai.core)
    testImplementation(libs.kotlin.test)
}
