// Builds and tests only the pure core, with no Android SDK. Used by the Windows check:
//   ./gradlew -p ci-core :core:test
pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
    plugins {
        id("org.jetbrains.kotlin.jvm") version "2.2.21"
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        mavenCentral()
    }
}
rootProject.name = "InkWaveCore"
include(":core")
project(":core").projectDir = file("../core")
