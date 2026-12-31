plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.unreel.standin"
    compileSdk = 35

    defaultConfig {
        minSdk = 26
        targetSdk = 34
        versionCode = 1
        versionName = "1"
    }

    // The same tiny app under the package names Unreel looks for.
    flavorDimensions += "app"
    productFlavors {
        create("instagram") { applicationId = "com.instagram.android" }
        create("tiktok") { applicationId = "com.zhiliaoapp.musically" }
        create("other") { applicationId = "com.example.other" }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }
}
