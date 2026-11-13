plugins {
    alias(libs.plugins.hopcrumb.kmp.pure)
    alias(libs.plugins.kotlin.serialization)
}

/** Kotlin string-literal body of [text]. */
fun kotlinLiteral(text: String): String = buildString {
    text.forEach { c ->
        when (c) {
            '\\' -> append("\\\\")
            '"' -> append("\\\"")
            '$' -> append("\\$")
            '\n' -> append("\\n")
            '\r' -> Unit
            '\t' -> append("\\t")
            else -> append(c)
        }
    }
}

// The eval set (plan §6.9.1) lives as JSON in src/commonMain/resources/eval/tasks.json. Common code (and the iOS test
// run) has no resource API, so the file is also compiled in as a string constant.
val evalSetJson = layout.projectDirectory.file("src/commonMain/resources/eval/tasks.json")
val generatedEvalDir = layout.buildDirectory.dir("generated/evalset/commonMain/kotlin")
val generateEvalSetSource = tasks.register("generateEvalSetSource") {
    description = "Compiles eval/tasks.json into EvalSetJson.kt."
    inputs.file(evalSetJson)
    outputs.dir(generatedEvalDir)
    doLast {
        val literal = kotlinLiteral(evalSetJson.asFile.readText())
        val out = generatedEvalDir.get().file("app/hopcrumb/ai/core/eval/EvalSetJson.kt").asFile
        out.parentFile.mkdirs()
        out.writeText(
            "// Generated from src/commonMain/resources/eval/tasks.json by :ai:core:generateEvalSetSource. Do not edit.\n" +
                "package app.hopcrumb.ai.core.eval\n\n" +
                "internal const val EVAL_SET_JSON: String = \"" + literal + "\"\n",
        )
    }
}

// Prompt golden files (plan §10.1) live in src/commonTest/resources/golden/*.txt and are compiled into a map for the same
// reason. Re-record them with `RECORD_GOLDENS=1 ./gradlew :ai:core:jvmTest --tests '*GoldenRecorder*'`.
val goldenDir = layout.projectDirectory.dir("src/commonTest/resources/golden")
val generatedGoldenDir = layout.buildDirectory.dir("generated/goldens/commonTest/kotlin")
val generateGoldenSource = tasks.register("generateGoldenSource") {
    description = "Compiles the prompt golden files into Goldens.kt."
    inputs.dir(goldenDir).optional()
    outputs.dir(generatedGoldenDir)
    doLast {
        val files = goldenDir.asFile.listFiles { f -> f.extension == "txt" }.orEmpty().sortedBy { it.name }
        val entries = files.joinToString(",\n") { f -> "        \"${f.nameWithoutExtension}\" to \"${kotlinLiteral(f.readText())}\"" }
        val out = generatedGoldenDir.get().file("app/hopcrumb/ai/core/Goldens.kt").asFile
        out.parentFile.mkdirs()
        out.writeText(
            "// Generated from src/commonTest/resources/golden by :ai:core:generateGoldenSource. Do not edit.\n" +
                "package app.hopcrumb.ai.core\n\n" +
                "internal object Goldens {\n    val FILES: Map<String, String> = mapOf(\n" + entries +
                    (if (files.isEmpty()) "" else ",") + "\n    )\n}\n",
        )
    }
}

// Rule 3 (plan §4.3): depends only on :core:domain and :core:common.
kotlin {
    sourceSets {
        commonMain {
            kotlin.srcDir(generateEvalSetSource)
            dependencies {
                api(projects.core.domain)
                implementation(projects.core.common)
                api(libs.kotlinx.serialization.json)
                implementation(libs.koin.core)
            }
        }
        commonTest {
            kotlin.srcDir(generateGoldenSource)
        }
        commonTest.dependencies {
            implementation(projects.core.testing)
            implementation(libs.kotlinx.coroutines.test)
            implementation(libs.turbine)
            implementation(libs.koin.test)
        }
    }
}
