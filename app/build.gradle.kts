plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.nexoracloud.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.nexoracloud.app"
        minSdk = 26
        targetSdk = 35
        versionCode = 3
        versionName = "6.0.0-native"
        // libtdjni.so hanya tersedia untuk arm64-v8a (lihat scripts/fetch-tdlib.sh)
        ndk { abiFilters += "arm64-v8a" }
    }

    buildTypes {
        release {
            // Skeleton: R8 dimatikan dulu. Aktifkan setelah semua layar stabil.
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("debug")
        }
        debug {
            signingConfig = signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures { compose = true }
    packaging { resources { excludes += "/META-INF/{AL2.0,LGPL2.1}" } }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.animation:animation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    debugImplementation("androidx.compose.ui:ui-tooling")

    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.fragment:fragment-ktx:1.8.5")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.biometric:biometric:1.1.0")
    implementation("com.google.android.material:material:1.12.0") // tema XML Material3 saja

    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    implementation("com.google.zxing:core:3.5.3") // render QR login Telegram
    implementation("androidx.work:work-runtime-ktx:2.10.0") // auto-backup terjadwal
    implementation("androidx.media3:media3-exoplayer:1.5.0") // pratinjau video/audio
    implementation("androidx.media3:media3-ui:1.5.0")

    // TDLib prebuilt: app/libs/classes3.jar  +  app/src/main/jniLibs/arm64-v8a/libtdjni.so
    // Unduh dengan:  ./scripts/fetch-tdlib.sh
    implementation(fileTree(mapOf("dir" to "libs", "include" to listOf("*.jar"))))
}
