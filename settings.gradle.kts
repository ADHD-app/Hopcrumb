pluginManagement {
    includeBuild("build-logic")
    repositories {
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode = RepositoriesMode.PREFER_SETTINGS
    repositories {
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
        mavenCentral()
    }
}

plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}

rootProject.name = "hopcrumb"

enableFeaturePreview("TYPESAFE_PROJECT_ACCESSORS")

include(":core:domain")
include(":core:common")
include(":core:designsystem")
include(":core:testing")
include(":data")
include(":ai:core")
include(":ai:provider-mlkit")
include(":ai:provider-local")
include(":ai:provider-apple")
include(":bridge")
include(":platform")
include(":feature")
include(":shared")
include(":androidApp")
// Plan §6.8 channel A: on-demand Play AI packs with the helper models (files placed by scripts/fetch-models.sh --aipacks).
include(":aipack-helper-primary")
include(":aipack-helper-small")
include(":tools:eval-report")
