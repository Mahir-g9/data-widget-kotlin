plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    signingConfigs {
        getByName("debug") {
            storeFile = file("widcat.p12")
            storeType = "pkcs12"
            storePassword = "widcat123"
            keyAlias = "widcat"
            keyPassword = "widcat123"
        }
    }
    namespace = "com.example.datawidget"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.example.datawidget"
        minSdk = 24
        targetSdk = 34
        versionCode = 14
        versionName = "2.10.0"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
}
