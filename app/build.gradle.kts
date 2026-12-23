plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}
android {
    namespace = "com.example.jarvis"
    compileSdk = 35
    flavorDimensions += "assistant"
    productFlavors {
        create("jarvis") {
            dimension = "assistant"
            applicationId = "com.example.jarvis"
            resValue("string", "app_name", "JARVIS AI")
        }
        create("ultron") {
            dimension = "assistant"
            applicationId = "com.example.ultron"
            resValue("string", "app_name", "ULTRON")
        }
        create("maya") {
            dimension = "assistant"
            applicationId = "com.example.maya"
            resValue("string", "app_name", "MAYA")
        }
        create("bijli") {
            dimension = "assistant"
            applicationId = "com.example.bijli"
            resValue("string", "app_name", "BIJLI")
        }
        create("bookmycar") {
            dimension = "assistant"
            applicationId = "com.example.bookmycar"
            resValue("string", "app_name", "BOOK MY CAR")
        }
    }
    defaultConfig {
        applicationId = "com.example.jarvis"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "0.1.0"
    }
    signingConfigs {
        create("stable") {
            storeFile = file(System.getenv("ANDROID_KEYSTORE_PATH") ?: error("ANDROID_KEYSTORE_PATH is required"))
            storePassword = System.getenv("ANDROID_KEYSTORE_PASSWORD") ?: error("ANDROID_KEYSTORE_PASSWORD is required")
            keyAlias = System.getenv("ANDROID_KEY_ALIAS") ?: error("ANDROID_KEY_ALIAS is required")
            keyPassword = System.getenv("ANDROID_KEY_PASSWORD") ?: error("ANDROID_KEY_PASSWORD is required")
        }
    }
    buildTypes {
        getByName("debug") {
            signingConfig = signingConfigs.getByName("stable")
        }
        getByName("release") {
            signingConfig = signingConfigs.getByName("stable")
            isMinifyEnabled = false
        }
    }
    buildFeatures { compose = true; buildConfig = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}
dependencies {
    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.activity:activity-compose:1.10.0")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.foundation:foundation")
    implementation("com.google.ai.edge.litertlm:litertlm-android:0.18.0")
    implementation("com.github.vijaylekule1111-ops:openwakeword-android:5fe0124273c1e3f1ca65a6d200df084a525a346e")
    debugImplementation("androidx.compose.ui:ui-tooling")
}
