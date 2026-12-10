pluginManagement {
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
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "FilmCraftAndroid"
include(":app")
include(":core:common")
include(":core:model")
include(":core:ui")
include(":data")
include(":engine")
include(":feature:home")
include(":feature:editor")
include(":feature:export")
include(":feature:settings")
