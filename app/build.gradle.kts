plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.felipe.descargador"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.felipe.descargador"
        minSdk = 24
        targetSdk = 34
        versionCode = 32
        versionName = "5.11.1"
    }

    // La llave de firma NO está en el proyecto: GitHub la recrea en cada compilación
    // a partir de los "Secrets" del repositorio (KEYSTORE_B64 y KEYSTORE_PASSWORD).
    val llave = file("kitsu.jks")
    val claveLlave = System.getenv("KEYSTORE_PASSWORD")
    signingConfigs {
        create("propia") {
            storeFile = llave
            storePassword = claveLlave
            keyAlias = "kitsu"
            keyPassword = claveLlave
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            if (llave.exists() && claveLlave != null) {
                signingConfig = signingConfigs.getByName("propia")
            } else if (System.getenv("CI") != null) {
                // En GitHub nunca se publica un APK sin firmar
                throw GradleException("Falta la llave de firma: revisa los Secrets KEYSTORE_B64 y KEYSTORE_PASSWORD")
            }
        }
    }

    // Un APK por tipo de procesador (más ligero)
    splits {
        abi {
            isEnable = true
            reset()
            include("arm64-v8a", "armeabi-v7a", "x86_64")
            isUniversalApk = false
        }
    }

    packaging {
        jniLibs { useLegacyPackaging = true }
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
    }

    lint {
        checkReleaseBuilds = false
        abortOnError = false
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}

dependencies {
    val ytdl = "0.17.4"
    implementation("io.github.junkfood02.youtubedl-android:library:$ytdl")
    implementation("io.github.junkfood02.youtubedl-android:ffmpeg:$ytdl")

    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("com.google.android.material:material:1.12.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.4")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")

    // Pruebas automáticas
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")

    // Reproductor integrado (video y música en segundo plano)
    val media3 = "1.4.1"
    implementation("androidx.media3:media3-exoplayer:$media3")
    implementation("androidx.media3:media3-ui:$media3")
    implementation("androidx.media3:media3-session:$media3")
}
