plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
}

val ciVersionCode = providers.gradleProperty("ciVersionCode").map(String::toInt)
val ciVersionName = providers.gradleProperty("ciVersionName")

android {
    namespace = "ca.sekhrit.alarmpro.wear"
    compileSdk = 36

    defaultConfig {
        // Same application id as the phone app: the Data Layer only delivers messages
        // between apps with the same package name and signing key.
        applicationId = "ca.sekhrit.alarmpro"
        minSdk = 30
        targetSdk = 36
        versionCode = ciVersionCode.orNull ?: 39
        versionName = ciVersionName.orNull ?: "0.8.1"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    kotlinOptions {
        jvmTarget = "11"
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.play.services.wearable)
}
