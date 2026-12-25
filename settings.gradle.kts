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
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("androidx.*")
                includeGroupByRegex("com\\.google\\.android.*")
                includeGroupByRegex("com\\.google\\.firebase.*")
            }
        }
        mavenCentral()
    }
}

rootProject.name = "BedrockCraftLauncher"

include(":app")
include(":minecraft")
include(":core:model")
include(":core:common")
include(":core:database")
include(":core:network")
include(":feature:versions")
include(":feature:launcher")
include(":feature:servers")
include(":feature:addons")
include(":feature:voice")
include(":feature:social")
include(":feature:settings")
