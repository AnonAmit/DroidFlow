pluginManagement {
    repositories {
        google { content { includeGroupByRegex("com\\.android.*|androidx.*|com.google.testing.*") } }
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google { content { includeGroupByRegex("com\\.android.*|androidx.*|com.google.testing.*") } }
        mavenCentral()
    }
}
rootProject.name = "DroidFlow"
include(":app", ":core", ":lab", ":calculator")
