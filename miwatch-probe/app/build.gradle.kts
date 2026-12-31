plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.example.miwatchprobe"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.example.miwatchprobe"
        // Xiaomi Mi Watch (XMWT01): Wear OS 2 / Android 9, 32-bit armv7, no GMS.
        minSdk = 28
        targetSdk = 28
        versionCode = 1
        versionName = "0.1"
        ndk { abiFilters += setOf("armeabi-v7a") }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
        }
    }

    // Same AMap SDK bundle esp32_Navigation uses; pulled from Maven Central.
    packaging {
        jniLibs { useLegacyPackaging = true }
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
}

dependencies {
    implementation(files("../../refs/_amap-sdk-inspect/amap-navi-sdk.jar"))
}
