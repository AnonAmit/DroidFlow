plugins {
    id("com.android.application")
    kotlin("android")
}
android {
    namespace = "dev.droidflow.lab"
    compileSdk = 36
    defaultConfig {
        applicationId = "dev.droidflow.lab"
        minSdk = 29
        targetSdk = 36
        versionCode = 3
        versionName = "0.3.0"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }
}
