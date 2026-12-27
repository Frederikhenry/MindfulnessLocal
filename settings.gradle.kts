pluginManagement {
    repositories {
        google()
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

rootProject.name = "MindfulnessLocal"

include(":app")
include(":core:data")
include(":core:database")
include(":core:domain")
include(":core:model")
include(":core:testing")
include(":core:backup")
include(":core:legacyimport")
include(":core:sync")
