plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.inkwave.app"
    compileSdk {
        version = release(37) {
            minorApiLevel = 1
        }
    }

    defaultConfig {
        applicationId = "com.inkwave.app"
        minSdk = 26
        targetSdk = 36
        // One global version code from scripts/version.sh (see there). CI must provide it: no silent fallback.
        val envCode = System.getenv("INKWAVE_VERSION_CODE")?.toIntOrNull()
        if (envCode == null && System.getenv("GITHUB_ACTIONS") == "true")
            throw GradleException("INKWAVE_VERSION_CODE is required in CI (run scripts/version.sh).")
        versionCode = envCode ?: 2
        versionName = System.getenv("INKWAVE_VERSION_NAME") ?: "1.2.0-local"
        // -Pqa adds the emulator architecture so the robot tester can run in CI. Released APKs stay arm64 only.
        ndk { abiFilters += if (project.hasProperty("qa")) listOf("arm64-v8a", "x86_64") else listOf("arm64-v8a") }
    }

    // "full" has the optional Google Drive backup. "free" has no Google parts and no internet permission (for open source stores).
    flavorDimensions += "dist"
    productFlavors {
        create("full") { dimension = "dist" }
        create("free") { dimension = "dist" }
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
            isMinifyEnabled = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = when {
                System.getenv("KS_PATH") != null -> signingConfigs.getByName("rel")
                // Official releases set this and must never fall back to the debug key.
                System.getenv("INKWAVE_REQUIRE_RELEASE_SIGNING") == "true" ->
                    throw GradleException("Release signing credentials are required but missing.")
                else -> signingConfigs.getByName("debug")
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
    }

    androidResources {
        // The app has its own English and Russian text. This only trims the texts inside the libraries.
        localeFilters += setOf("en", "ru")
    }

    lint {
        checkReleaseBuilds = true
        abortOnError = true
    }

    packaging {
        jniLibs {
            useLegacyPackaging = true
            pickFirsts += setOf("**/libc++_shared.so", "**/libandroidx.graphics.path.so")
        }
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
    implementation("androidx.graphics:graphics-shapes:1.0.1")
    implementation(mapOf("name" to "tess", "ext" to "aar"))
    implementation(mapOf("name" to "pdfbox", "ext" to "aar"))
    implementation("com.google.ai.edge.litert:litert:1.4.0")
    implementation("org.opencv:opencv:4.12.0")
    implementation("com.google.zxing:core:3.5.3")
    implementation("org.bouncycastle:bcprov-jdk15to18:1.87")
    implementation("org.bouncycastle:bcpkix-jdk15to18:1.87")
    implementation("org.bouncycastle:bcutil-jdk15to18:1.87")
    implementation(platform("androidx.compose:compose-bom:2026.11.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.animation:animation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.9.0")
    implementation("androidx.biometric:biometric:1.1.0")
    // Newer than the one biometric brings; the Drive library used to raise it, the free version has no Drive library.
    implementation("androidx.fragment:fragment:1.8.5")
    implementation("androidx.core:core-ktx:1.13.1")
    "fullImplementation"("com.google.android.gms:play-services-auth:22.0.0")
    "fullImplementation"("com.squareup.okhttp3:okhttp:4.12.0")
    "fullImplementation"("com.google.mlkit:translate:17.0.3")
    implementation("androidx.work:work-runtime-ktx:2.9.0")
    implementation(project(":core"))
    testImplementation("junit:junit:4.13.2")
}
