plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.mir2.android"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.mir2.android"
        minSdk = 26
        targetSdk = 28
        versionCode = 13
        versionName = "0.0.13"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}
