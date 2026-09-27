plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "dev.kriscarta.vibe.tinyphone.shell"
    compileSdk = 35

    defaultConfig {
        applicationId = "dev.kriscarta.vibe.tinyphone.shell"
        // Android 8.0. The floor for "legacy phone": anything newer than this goes behind
        // a Build.VERSION.SDK_INT check, and lint's NewApi (an error) enforces that.
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "1.0"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }
}

dependencies {
    // Test-only — never enters the APK. Runtime dependencies stay forbidden (CLAUDE.md).
    testImplementation("junit:junit:4.13.2")
}
