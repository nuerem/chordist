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
        // The Gradle Plugin Portal proxies Maven Central plugin dependencies;
        // it is consulted after google() for artifacts Central would serve.
        maven { url = uri("https://plugins.gradle.org/m2/") }
        mavenCentral()
    }
}
rootProject.name = "FretFlow3D"
include(":app")
