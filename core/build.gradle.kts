plugins {
    id("org.jetbrains.kotlin.jvm")
}

// InkWave core: pure Kotlin logic with no Android parts. The Android app and, later, a Windows app both use it.
kotlin {
    jvmToolchain(17)
}

dependencies {
    api("com.google.zxing:core:3.5.3")
    testImplementation("junit:junit:4.13.2")
}
