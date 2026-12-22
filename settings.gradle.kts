pluginManagement {
    repositories {
        // Local mirror first: Java TCP is blocked in this VM,
        // so artifacts are mirrored by fetch_deps.py into ~/workspace/local-maven.
        maven { url = uri("/home/hatch/workspace/local-maven") }
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        maven { url = uri("/home/hatch/workspace/local-maven") }
        google()
        mavenCentral()
    }
}
rootProject.name = "light2"
include(":app")
