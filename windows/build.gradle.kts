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
    implementation("org.openpnp:opencv:4.9.0-0")
    implementation("net.sourceforge.tess4j:tess4j:5.13.0") {
        exclude(group = "org.apache.pdfbox")
        exclude(group = "com.github.jai-imageio", module = "jai-imageio-jpeg2000")
    }
    testImplementation("junit:junit:4.13.2")
}

// The same English and Russian reading files as the phone app, so reading works the first time.
sourceSets.main {
    resources {
        srcDir("../app/src/main/assets")
        include("tessdata/**")
    }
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
