plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.inkwave.app"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.inkwave.app"
        minSdk = 26
        targetSdk = 33
        versionCode = 2
        versionName = "1.1"
        ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a") }
    }

    signingConfigs {
        create("rel") {
            val p = System.getenv("KS_PATH")
            if (p != null) {
                storeFile = file(p)
                storePassword = System.getenv("KS_PASS")
                keyAlias = System.getenv("KS_ALIAS")
                keyPassword = System.getenv("KS_PASS")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = if (System.getenv("KS_PATH") != null)
                signingConfigs.getByName("rel") else signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    lint {
        checkReleaseBuilds = false
        abortOnError = false
    }

    packaging {
        resources {
            excludes += setOf(
                "META-INF/*.SF", "META-INF/*.DSA", "META-INF/*.RSA",
                "META-INF/versions/**", "META-INF/MANIFEST.MF",
                "META-INF/DEPENDENCIES", "META-INF/LICENSE*", "META-INF/NOTICE*",
                "META-INF/INDEX.LIST", "META-INF/*.kotlin_module"
            )
        }
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

dependencies {
    implementation(mapOf("name" to "tess", "ext" to "aar"))
    implementation(mapOf("name" to "pdfbox", "ext" to "aar"))
    implementation(files("libs/bcprov-jdk15to18-1.72.jar"))
    implementation(files("libs/bcpkix-jdk15to18-1.72.jar"))
    implementation(files("libs/bcutil-jdk15to18-1.72.jar"))
}
