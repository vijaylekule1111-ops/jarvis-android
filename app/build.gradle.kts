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
    }
    defaultConfig {
        applicationId = "com.example.jarvis"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "0.1.0"
    }
    // Build #184 debug APKs use Android's standard debug keystore so CI can
    // produce installable test artifacts without requiring release signing secrets.
    // These APKs will not update installs signed with the stable key.
    buildTypes {
        getByName("debug") {
            // Keep the Android Gradle Plugin's default debug signing configuration.
        }
    }
    buildFeatures { compose = true; buildConfig = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}
dependencies {
    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.activity:activity-compose:1.10.0")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.foundation:foundation")
    implementation("com.github.vijaylekule1111-ops:openwakeword-android:5fe0124273c1e3f1ca65a6d200df084a525a346e")
    debugImplementation("androidx.compose.ui:ui-tooling")
    testImplementation("junit:junit:4.13.2")
}
