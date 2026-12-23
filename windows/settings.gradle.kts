// The Windows app is its own Gradle build, so the Android build is never touched by it.
//   ./gradlew -p windows test
//   ./gradlew -p windows createDistributable
pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
    plugins {
        id("org.jetbrains.kotlin.jvm") version "2.2.21"
        id("org.jetbrains.kotlin.plugin.compose") version "2.2.21"
        id("org.jetbrains.compose") version "1.9.0"
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.PREFER_SETTINGS)
    repositories {
        google()
        mavenCentral()
    }
}
rootProject.name = "InkWaveWindows"
include(":core")
project(":core").projectDir = file("../core")
