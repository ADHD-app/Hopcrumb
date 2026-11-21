import org.gradle.api.artifacts.ExternalModuleDependency
import org.gradle.api.artifacts.ProjectDependency

plugins {
    alias(libs.plugins.kotlin.multiplatform) apply false
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.compose.multiplatform) apply false
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.kmp.library) apply false
    alias(libs.plugins.android.library) apply false
    alias(libs.plugins.android.ai.pack) apply false
    alias(libs.plugins.ksp) apply false
    alias(libs.plugins.room3) apply false
}

// ─── Module dependency rules (plan §4.3), run in CI ─────────────────────────────────────────────
// Inspects the *declared* dependencies of every non-test configuration (commonMainImplementation,
// androidMainApi, implementation, …) of every module, plus forbidden imports in :core:domain and :feature.

private data class ModuleDeps(val projects: Set<String>, val libraries: Set<String>)

/** Declared (not resolved) production dependencies of a project. Test, KSP and tooling configurations are skipped. */
private fun Project.productionDeps(): ModuleDeps {
    val bucket = Regex("^(api|implementation|compileOnly|runtimeOnly|\\w+(Api|Implementation|CompileOnly|RuntimeOnly))$")
    val configs = configurations.filter { c ->
        bucket.matches(c.name) && !c.name.contains("test", ignoreCase = true) && !c.name.startsWith("ksp")
    }
    val projects = configs.flatMap { it.dependencies.withType(ProjectDependency::class.java) }.map { it.path }.toSet() - path
    val libraries = configs.flatMap { it.dependencies.withType(ExternalModuleDependency::class.java) }
        .map { "${it.group}:${it.name}" }.toSet()
    return ModuleDeps(projects, libraries)
}

/** `import` lines in the production sources of a project (every src dir except test source sets). */
private fun Project.productionImports(): List<Pair<File, String>> =
    fileTree("src") { include("**/*.kt"); exclude("*Test/**", "test/**", "androidTest/**") }.files
        .flatMap { file -> file.readLines().filter { it.startsWith("import ") }.map { file to it.removePrefix("import ").trim() } }

tasks.register("checkModuleRules") {
    group = "verification"
    description = "Fails when a module breaks the dependency rules of plan §4.3."
    notCompatibleWithConfigurationCache("Inspects the declared dependencies of every project.")
    doLast {
        val deps = subprojects.associate { it.path to it.productionDeps() }
        val errors = mutableListOf<String>()
        fun Project.rel(f: File) = f.relativeTo(rootDir).path

        // Rule 1: :core:domain has no project dependencies and no library other than kotlinx-coroutines-core.
        project(":core:domain").let { domain ->
            val d = deps.getValue(domain.path)
            if (d.projects.isNotEmpty()) errors += "R1 :core:domain must not depend on projects, found ${d.projects}"
            val allowedLibs = setOf("org.jetbrains.kotlinx:kotlinx-coroutines-core")
            val extra = d.libraries.filterNot { it in allowedLibs || it.startsWith("org.jetbrains.kotlin:kotlin-stdlib") }
            if (extra.isNotEmpty()) errors += "R1 :core:domain may only use kotlinx-coroutines-core, found $extra"
            val forbiddenPlugins = listOf("com.android.base", "org.jetbrains.compose", "org.jetbrains.kotlin.plugin.serialization",
                "org.jetbrains.kotlin.plugin.compose", "com.google.devtools.ksp", "androidx.room3")
            forbiddenPlugins.filter { domain.pluginManager.hasPlugin(it) }
                .forEach { errors += "R1 :core:domain must not apply plugin $it" }
            val forbiddenImports = listOf("android.", "androidx.", "kotlinx.serialization", "okio.", "org.jetbrains.compose", "io.ktor", "org.koin")
            domain.productionImports().filter { (_, imp) -> forbiddenImports.any { imp.startsWith(it) } }
                .forEach { (f, imp) -> errors += "R1 ${domain.rel(f)} imports $imp" }
        }

        // Rule 2: :feature never depends on :data, :ai:core or any :ai:provider-*.
        project(":feature").let { feature ->
            deps.getValue(feature.path).projects
                .filter { it == ":data" || it == ":ai:core" || it.startsWith(":ai:provider-") }
                .forEach { errors += "R2 :feature must not depend on $it" }
            feature.productionImports()
                .filter { (_, imp) -> imp.startsWith("app.hopcrumb.data.") || imp.startsWith("app.hopcrumb.ai.") }
                .forEach { (f, imp) -> errors += "R2 ${feature.rel(f)} imports $imp" }
        }

        // Rule 3: :ai:core depends only on :core:domain and :core:common.
        (deps.getValue(":ai:core").projects - setOf(":core:domain", ":core:common"))
            .forEach { errors += "R3 :ai:core must not depend on $it" }

        // Rule 4: nothing depends on :shared except :androidApp (and the Xcode project).
        deps.filter { (p, d) -> p != ":androidApp" && ":shared" in d.projects }
            .forEach { (p, _) -> errors += "R4 $p must not depend on :shared" }

        // Rule 8 (D-31): optional tier modules are wired only by their switch owners.
        deps.filter { (p, d) -> p != ":androidApp" && ":ai:provider-mlkit" in d.projects }
            .forEach { (p, _) -> errors += "R8 $p must not depend on :ai:provider-mlkit (only :androidApp, behind hopcrumb.includeNano)" }
        deps.filter { (p, d) -> p != ":shared" && ":ai:provider-local" in d.projects }
            .forEach { (p, _) -> errors += "R8 $p must not depend on :ai:provider-local (only :shared, behind hopcrumb.localTierEnabled)" }

        deps.toSortedMap().forEach { (p, d) -> logger.lifecycle("$p -> ${d.projects.sorted()}") }
        if (errors.isNotEmpty()) throw GradleException("Module rules violated:\n  " + errors.joinToString("\n  "))
        logger.lifecycle("checkModuleRules: OK (rules 1–4 and 8 of plan §4.3)")
    }
}
