plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.example.miwatchnav"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.example.miwatchnav"
        // Xiaomi Mi Watch (XMWT01): Wear OS 2 / Android 9, 32-bit armv7, no GMS.
        minSdk = 28
        targetSdk = 28
        versionCode = 1
        versionName = "0.1"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    lint {
        checkReleaseBuilds = false
        abortOnError = false
    }

    // Protocol round-trip tests run on the JVM; android.graphics stubs return defaults.
    testOptions {
        unitTests.isReturnDefaultValues = true
    }
}

dependencies {
    // No libraries beyond the platform: the renderer is plain Canvas.
    testImplementation("junit:junit:4.13.2")
}
