import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    id("org.jetbrains.kotlin.jvm")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.compose")
}

kotlin {
    jvmToolchain(17)
}

dependencies {
    implementation(project(":core"))
    implementation(compose.desktop.currentOs)
    implementation(compose.material3)
    implementation("org.apache.pdfbox:pdfbox:3.0.5")
    testImplementation("junit:junit:4.13.2")
}

val appVersion = (findProperty("inkwaveVersion") as String?) ?: "1.0.0"

compose.desktop {
    application {
        mainClass = "com.inkwave.desktop.MainKt"
        nativeDistributions {
            targetFormats(TargetFormat.Msi)
            packageName = "InkWave"
            packageVersion = appVersion
            description = "InkWave: PDF tools and scanner"
            vendor = "InkWave"
            windows {
                menuGroup = "InkWave"
                perUserInstall = true
            }
        }
    }
}
