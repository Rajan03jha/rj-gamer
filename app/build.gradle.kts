plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("com.google.gms.google-services")
}

android {
    namespace = "com.rajan03jha.rjgamer"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.rajan03jha.rjgamer"
        minSdk = 34          // Android 14: single-app screen sharing (privacy)
        targetSdk = 34
        versionCode = 15
        versionName = "1.14"
        ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a") }
    }

    // public APK में USB debugging से ऐप का निजी डेटा न पढ़ा जा सके
    buildTypes {
        getByName("debug") { isDebuggable = false }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}

dependencies {
    // Google WebRTC, prebuilt by LiveKit (BSD licence)
    implementation("io.github.webrtc-sdk:android-prefixed:150.7871.10")
    // वैकल्पिक इस्तेमाल की गिनती (user की हाँ के बाद ही)
    implementation(platform("com.google.firebase:firebase-bom:34.0.0"))
    implementation("com.google.firebase:firebase-analytics")
}
