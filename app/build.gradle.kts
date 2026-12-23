plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}
android {
    namespace = "cl.glowteddy.channelmanager"
    compileSdk = 35
    defaultConfig {
        applicationId = "cl.glowteddy.channelmanager"
        minSdk = 21
        targetSdk = 28
        versionCode = 2
        versionName = "0.2.0"
    }
    buildTypes {
        debug { applicationIdSuffix = ".debug"; versionNameSuffix = "-debug" }
        release { isMinifyEnabled = false }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}
