pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.PREFER_SETTINGS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "Aegis"
include(
    ":core-crypto",
    ":core-vault",
    ":core-files",
    ":core-search"
)
include(":platform-vault")
include(":platform-keyboard")
include(":platform-llm")
include(":platform-audio")
include(":feature-onboarding")
include(":feature-unlock")
include(":feature-files")
include(":feature-editor")
include(":app")
