plugins {
    alias(libs.plugins.kotlin.multiplatform)
}

// iOS-only KMP module: every interface that Swift implements (plan §12.3). No logic, no dependencies.
kotlin {
    jvmToolchain(17)
    iosArm64()
    iosSimulatorArm64()
}
