// PlaylistLoader – von FGSeRaser (https://github.com/FGSeRaser)
plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// Fester Schlüssel aus dem GitHub-Secret -> Updates lassen sich über die alte Version installieren
val schluessel: String? = System.getenv("KEYSTORE_FILE")?.takeIf { file(it).exists() }

android {
    namespace = "de.fgseraser.playlistloader"
    compileSdk = 35

    defaultConfig {
        applicationId = "de.fgseraser.playlistloader"
        minSdk = 29          // MediaStore-Ordner ohne Speicher-Berechtigung
        targetSdk = 35
        versionCode = (System.getenv("BUILD_NUMBER") ?: "1").toInt()
        versionName = "2.1.0"
        ndk { abiFilters += listOf("arm64-v8a") }
    }

    signingConfigs {
        create("fest") {
            if (schluessel != null) {
                storeFile = file(schluessel)
                storePassword = System.getenv("KEYSTORE_PASSWORD")
                keyAlias = System.getenv("KEY_ALIAS") ?: "wosfarm"
                keyPassword = System.getenv("KEYSTORE_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = if (schluessel != null) signingConfigs.getByName("fest") else signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    // Release-Lint aus: Media3 markiert einige Funktionen als „unstable“, das soll den Build nicht stoppen
    lint {
        checkReleaseBuilds = false
        abortOnError = false
    }
    packaging {
        // yt-dlp bringt Python und ffmpeg als .so mit – die müssen entpackt werden
        jniLibs { useLegacyPackaging = true }
        resources { excludes += "/META-INF/{AL2.0,LGPL2.1}" }
    }
}

dependencies {
    val bom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(bom)
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    // yt-dlp + ffmpeg für Android (wie in der App Seal)
    implementation("io.github.junkfood02.youtubedl-android:library:0.17.2")
    implementation("io.github.junkfood02.youtubedl-android:ffmpeg:0.17.2")
    // Hörbuch-Player
    implementation("androidx.media3:media3-exoplayer:1.5.1")
    implementation("androidx.media3:media3-session:1.5.1")
}
