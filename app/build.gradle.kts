plugins {
    id("com.android.application")
}

android {
    namespace = "com.dongyi.mir2"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.dongyi.mir2"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "0.1.0"
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    testImplementation("junit:junit:4.13.2")
}
