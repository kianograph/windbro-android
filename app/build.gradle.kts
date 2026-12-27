plugins {
    id("com.android.application") version "8.7.3"
    kotlin("android") version "2.1.0"
}
android {
    namespace = "app.windbro"
    compileSdk = 35
    defaultConfig { applicationId = "app.windbro.tv"; minSdk = 26; targetSdk = 35; versionCode = 1; versionName = "0.1" }
    signingConfigs {
        create("release") {
            System.getenv("KEYSTORE_PATH")?.let { storeFile = file(it) }
            storePassword = System.getenv("KEYSTORE_PASSWORD")
            keyAlias = "windbro"
            keyPassword = System.getenv("KEYSTORE_PASSWORD")
        }
    }
    buildTypes { getByName("release") { signingConfig = signingConfigs.getByName("release") } }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    kotlinOptions { jvmTarget = "17" }
}
dependencies { implementation(files("libs/libbox.aar")) }