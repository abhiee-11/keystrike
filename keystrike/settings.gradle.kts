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

rootProject.name = "Keystrike"
include(
    ":app",
    ":editor",
    ":language",
    ":typing",
    ":execution",
    ":hid",
    ":hid-testing",
    ":debugger",
    ":console",
    ":library",
    ":compatibility",
    ":host-registry",
    ":validation",
    ":projects",
    ":extensions",
    ":storage",
    ":documentation",
)
