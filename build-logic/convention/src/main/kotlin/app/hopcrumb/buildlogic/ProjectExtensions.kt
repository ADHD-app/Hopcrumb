package app.hopcrumb.buildlogic

import org.gradle.api.Project
import org.gradle.api.artifacts.MinimalExternalModuleDependency
import org.gradle.api.artifacts.VersionCatalog
import org.gradle.api.artifacts.VersionCatalogsExtension
import org.gradle.api.provider.Provider
import org.gradle.kotlin.dsl.getByType

internal const val BASE_PACKAGE = "app.hopcrumb"

internal val Project.libs: VersionCatalog
    get() = extensions.getByType<VersionCatalogsExtension>().named("libs")

internal fun VersionCatalog.lib(alias: String): Provider<MinimalExternalModuleDependency> =
    findLibrary(alias).orElseThrow { IllegalArgumentException("No library '$alias' in libs.versions.toml") }

internal fun VersionCatalog.int(alias: String): Int =
    findVersion(alias).orElseThrow { IllegalArgumentException("No version '$alias'") }.requiredVersion.toInt()

/**
 * Package / namespace for a module: `:core:domain` -> `app.hopcrumb.core.domain`,
 * `:ai:provider-mlkit` -> `app.hopcrumb.ai.provider.mlkit`, `:tools:eval-report` -> `app.hopcrumb.tools.evalreport`.
 */
val Project.hopcrumbNamespace: String
    get() = BASE_PACKAGE + path
        .split(':')
        .filter { it.isNotEmpty() }
        .joinToString(separator = ".", prefix = ".") { segment ->
            if (segment.startsWith("provider-")) "provider." + segment.removePrefix("provider-")
            else segment.replace("-", "")
        }
