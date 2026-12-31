plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.nunay.jrscan"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.nunay.jrscan"
        minSdk = 24
        targetSdk = 34
        versionCode = 2
        versionName = "2.0"
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    buildFeatures {
        compose = true
    }
    composeOptions {
        kotlinCompilerExtensionVersion = "1.5.14"
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.activity:activity-compose:1.9.1")
    implementation(platform("androidx.compose:compose-bom:2024.06.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    // Tipografía Inter desde Google Fonts (sin inflar el APK)
    implementation("androidx.compose.ui:ui-text-google-fonts:1.6.8")
    // Sin material-icons-extended para reducir ~10 MB del APK
    // CameraX no es estrictamente necesario si usamos TakePicture / PickMultipleVisualMedia nativos,
    // pero dejamos la app ultra liviana usando el selector y cámara del sistema + nuestro editor propio rápido.
}
