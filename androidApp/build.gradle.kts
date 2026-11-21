import java.util.Properties

plugins {
    alias(libs.plugins.hopcrumb.android.app)
    alias(libs.plugins.kotlin.compose)
}

// D-31 / OD-3: Gemini Nano tier compiled in or out. `-Phopcrumb.includeNano=false` swaps src/nano for src/noNano
// and drops :ai:provider-mlkit (and ML Kit) from the APK.
val includeNano = providers.gradleProperty("hopcrumb.includeNano").map(String::toBoolean).getOrElse(true)
val localTierEnabled = providers.gradleProperty("hopcrumb.localTierEnabled").map(String::toBoolean).getOrElse(true)
val modelDelivery = providers.gradleProperty("hopcrumb.modelDelivery").getOrElse("http")
// Plan §6.8 channel A: the helper models ship as on-demand Play AI packs inside the AAB, so the base download stays
// small and the user fetches a model from Play only when they ask for the helper. Module → model file in its assets.
val aiPacks = mapOf(
    ":aipack-helper-primary" to "LFM2.5-1.2B-Instruct-Q4_K_M.gguf",
    ":aipack-helper-small" to "LFM2.5-350M-Q4_K_M.gguf",
)
// Plan §6.8 channel B: folder URL of the model files (the owner's R2 bucket). Empty → no helper download in release.
val modelBaseUrl = providers.gradleProperty("hopcrumb.modelBaseUrl").getOrElse("").trim()
require(modelBaseUrl.isEmpty() || modelBaseUrl.startsWith("https://") || modelBaseUrl.startsWith("http://127.0.0.1")) {
    "hopcrumb.modelBaseUrl must be https:// (http://127.0.0.1 only for the local test server)"
}

// Plan §13.4: the Play upload key. From the environment (CI secrets, keystore decoded from UPLOAD_KEYSTORE_B64 to a
// file) or from the git-ignored keystore.properties at the repo root (scripts/make-upload-key.sh writes it). Without
// one, release builds stay unsigned, as in CI today. Play App Signing holds the real app-signing key.
val uploadKey: Map<String, String>? = run {
    val file = rootProject.file("keystore.properties")
    val props = Properties().apply { if (file.isFile) file.inputStream().use(::load) }
    fun value(env: String, prop: String): String? = providers.environmentVariable(env).orNull?.takeIf { it.isNotBlank() }
        ?: props.getProperty(prop)?.takeIf { it.isNotBlank() }
    val keys: Map<String, String?> = mapOf(
        "storeFile" to value("UPLOAD_KEYSTORE_PATH", "storeFile"),
        "storePassword" to value("UPLOAD_KEYSTORE_PASSWORD", "storePassword"),
        "keyAlias" to value("UPLOAD_KEY_ALIAS", "keyAlias"),
        "keyPassword" to value("UPLOAD_KEY_PASSWORD", "keyPassword"),
    )
    when {
        keys.values.all { v: String? -> v == null } -> null
        keys.values.any { v: String? -> v == null } ->
            error("Upload key half configured: missing ${keys.filterValues { v: String? -> v == null }.keys} (env or keystore.properties)")
        else -> keys.mapValues { e -> e.value!! }
    }
}

// Llamatik native libraries (whisper is DT_NEEDED by llama_jni, libomp by ggml-base: all-or-nothing per ABI).
val llamatikLibs = listOf("libllama*.so", "libggml*.so", "libwhisper.so", "libomp.so")

android {
    namespace = "app.hopcrumb"
    defaultConfig {
        applicationId = "app.hopcrumb"
        buildConfigField("boolean", "INCLUDE_NANO", includeNano.toString())
        buildConfigField("boolean", "LOCAL_TIER_ENABLED", localTierEnabled.toString())
        buildConfigField("String", "MODEL_DELIVERY", "\"$modelDelivery\"")
        buildConfigField("String", "MODEL_BASE_URL", "\"$modelBaseUrl\"")
    }
    uploadKey?.let { key ->
        signingConfigs.create("upload") {
            storeFile = rootProject.file(key.getValue("storeFile"))
            storePassword = key.getValue("storePassword")
            keyAlias = key.getValue("keyAlias")
            keyPassword = key.getValue("keyPassword")
        }
    }
    buildTypes {
        // Plan §0.5: debug builds install side by side as app.hopcrumb.debug.
        getByName("debug") { applicationIdSuffix = ".debug" }
        getByName("release") { signingConfigs.findByName("upload")?.let { signingConfig = it } }
        // The release R8 output, but debuggable and debug-signed, beside the Play install as app.hopcrumb.r8. Debug
        // channels (side-load) and logs apply, so LOCAL / ML Kit paths can be run on a device before a Play upload:
        // `./gradlew :androidApp:installR8check`. Three Play builds in a row crashed on R8-only problems.
        create("r8check") {
            initWith(getByName("release"))
            applicationIdSuffix = ".r8"
            isDebuggable = true
            signingConfig = signingConfigs.getByName("debug")
            matchingFallbacks += "release"
        }
    }
    if (modelDelivery == "aipack") assetPacks += aiPacks.keys
    buildFeatures {
        compose = true
        buildConfig = true
    }
    packaging {
        jniLibs {
            // RESULTS.md "Android packaging": libparakeet.so is never loaded (not DT_NEEDED, no System.loadLibrary).
            excludes += "**/libparakeet.so"
            // LOCAL requires arm64 (§6.3.2), so 32-bit ABIs keep the app (NONE tier) but drop Llamatik (~100 MB).
            for (abi in listOf("armeabi-v7a", "x86")) {
                excludes += llamatikLibs.map { "lib/$abi/$it" }
            }
        }
    }
    sourceSets {
        getByName("main") {
            kotlin.directories += if (includeNano) "src/nano/kotlin" else "src/noNano/kotlin"
        }
    }
}

// Release only: x86_64 devices are not arm64 either; debug keeps x86_64 Llamatik for emulator tests.
androidComponents {
    onVariants(selector().withBuildType("release")) { v ->
        llamatikLibs.forEach { v.packaging.jniLibs.excludes.add("lib/x86_64/$it") }
    }
}

// A release AAB with AI-pack delivery must carry the model files, or Play would serve empty packs.
val checkAiPackModels by tasks.registering {
    group = "verification"
    description = "Fails when an AI pack module lacks its model file (run scripts/fetch-models.sh --aipacks)."
    val files = aiPacks.map { (module, file) -> rootProject.file("${module.removePrefix(":")}/src/main/assets/$file") }
    val enabled = modelDelivery == "aipack"
    doLast {
        if (!enabled) return@doLast
        val missing = files.filterNot { it.isFile && it.length() > 0L }
        if (missing.isNotEmpty()) {
            throw GradleException("AI pack model files missing: ${missing.map { it.relativeTo(rootDir) }}. Run scripts/fetch-models.sh --aipacks")
        }
    }
}
tasks.matching { it.name == "bundleRelease" }.configureEach { dependsOn(checkAiPackModels) }

dependencies {
    implementation(projects.shared)
    if (includeNano) implementation(projects.ai.providerMlkit)
    // :core:common is needed for AppConfig; :shared does not re-export it.
    implementation(projects.core.common)
    // Notification channels, CurrentActivityHolder and NotificationLaunchHandler (MainActivity, HopcrumbApplication).
    implementation(projects.platform)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.core.ktx)
    implementation(libs.compose.runtime)
    implementation(libs.compose.ui)
    implementation(libs.koin.android)
    implementation(libs.koin.core)
    // Home-screen widgets (docs/plans/WIDGETS.md W8): RemoteViews read the domain through Koin. Not Glance, which brings
    // WorkManager and with it FOREGROUND_SERVICE and WAKE_LOCK (D-23, AC-V2-4-4).
    implementation(projects.core.domain)
}
