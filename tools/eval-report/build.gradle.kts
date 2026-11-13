plugins {
    alias(libs.plugins.kotlin.jvm)
    application
}

kotlin {
    jvmToolchain(17)
}

application {
    mainClass = "com.example.steps.tools.evalreport.MainKt"
}

dependencies {
    implementation(projects.ai.core)
    testImplementation(libs.kotlin.test)
}
