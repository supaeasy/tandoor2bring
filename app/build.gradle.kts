plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
}

android {
    namespace = "ch.wolffson.tandoor2bring"
    compileSdk = 35

    defaultConfig {
        applicationId = "ch.wolffson.tandoor2bring"
        minSdk = 26
        targetSdk = 35
        versionCode = 13
        versionName = "1.4.0"
    }

    // Fester Signierschlüssel für die offiziellen Release-APKs, damit Updates
    // ohne Neuinstallation möglich sind. Er liegt nicht im Repo, sondern wird im
    // CI aus dem Secret KEYSTORE_B64 erzeugt. Ohne ihn (lokale Builds, Forks)
    // wird mit dem normalen Android-Debug-Schlüssel signiert.
    val sharedKeystore = rootProject.file("signing/debug.keystore")
    signingConfigs {
        create("shared") {
            storeFile = sharedKeystore
            storePassword = "android"
            keyAlias = "tandoor2bring"
            keyPassword = "android"
        }
    }

    buildTypes {
        debug {
            if (sharedKeystore.exists()) {
                signingConfig = signingConfigs.getByName("shared")
            }
        }
        release {
            isMinifyEnabled = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            if (sharedKeystore.exists()) {
                signingConfig = signingConfigs.getByName("shared")
            }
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
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.activity:activity-compose:1.9.3")
    // Sprachwahl pro App (AppCompatDelegate.setApplicationLocales), auch vor Android 13
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.datastore:datastore-preferences:1.1.1")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
}
