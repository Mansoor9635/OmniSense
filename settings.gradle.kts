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

rootProject.name = "OmniSense"

include(":app")
include(":core:common")
include(":core:domain")
include(":core:parser")
include(":core:designsystem")
include(":core:ui")
include(":core:permissions")
include(":core:media")
include(":core:ml")
include(":core:index")
include(":data:database")
include(":data:repository")
include(":data:workers")
include(":feature:onboarding")
include(":feature:search")
include(":feature:create")
include(":feature:visualsearch")
include(":feature:peek")
include(":feature:explore")
include(":feature:collections")
include(":feature:privacy")
include(":feature:indexing")
include(":feature:saved")
include(":feature:settings")
