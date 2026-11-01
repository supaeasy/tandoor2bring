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
        versionCode = 11
        versionName = "1.4.0"
    }

    // "personal": unbegrenzte Variante für den Eigengebrauch (bisherige App-ID,
    // Updates funktionieren weiter). "play": Play-Store-Variante mit 30
    // Gratis-Übertragungen und einmaligem In-App-Kauf für unbegrenzte Nutzung.
    flavorDimensions += "dist"
    productFlavors {
        create("personal") {
            dimension = "dist"
        }
        create("play") {
            dimension = "dist"
            applicationIdSuffix = ".play"
            versionNameSuffix = "-play"
        }
    }

    // Gemeinsamer Signierschlüssel (liegt im Repo), damit jede CI-APK dieselbe
    // Signatur trägt und Updates ohne Neuinstallation möglich sind.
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
    implementation("androidx.core:core-ktx:1.13.1") // FileProvider
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.datastore:datastore-preferences:1.1.1")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    // HTML-Parsing für Aligro-Produktseiten und aktionis.ch (Einkaufs-Optimierer)
    implementation("org.jsoup:jsoup:1.18.3")

    testImplementation("junit:junit:4.13.2")
    testImplementation("com.squareup.okhttp3:mockwebserver:4.12.0")

    // Google Play Billing nur in der Play-Store-Variante
    "playImplementation"("com.android.billingclient:billing-ktx:7.1.1")
}
