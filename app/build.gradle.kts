plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.teiker.vpn"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.teiker.vpn"
        minSdk = 26
        targetSdk = 35
        versionCode = 9
        versionName = "1.0.8"

        ndk {
            // libbox.aar весит ~80 МБ на ABI: в APK кладём только arm64-v8a (все современные телефоны),
            // чтобы файл был ~85 МБ вместо ~320 МБ.
            abiFilters += listOf("arm64-v8a")
        }
    }

    // Подпись release-сборки берётся из переменных окружения (задаются в GitHub Actions из secrets).
    // Локально без них release-APK собирается неподписанным — для проверки используйте assembleDebug.
    signingConfigs {
        val keystoreFile = System.getenv("KEYSTORE_FILE")
        if (!keystoreFile.isNullOrBlank()) {
            create("release") {
                storeFile = file(keystoreFile)
                storePassword = System.getenv("KEYSTORE_PASSWORD")
                keyAlias = System.getenv("KEY_ALIAS")
                keyPassword = System.getenv("KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.findByName("release")
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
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
        buildConfig = true
    }

    packaging {
        resources.excludes += "/META-INF/{AL2.0,LGPL2.1}"
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")

    val composeVersion = "1.7.5"
    implementation("androidx.compose.ui:ui:$composeVersion")
    implementation("androidx.compose.foundation:foundation:$composeVersion")
    implementation("androidx.compose.animation:animation:$composeVersion")
    implementation("androidx.compose.material3:material3:1.3.1")
    implementation("androidx.compose.material:material-icons-extended:$composeVersion")

    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")

    // Ядро туннеля: sing-box libbox 1.14.12 (io.nekohasekai.libbox) с JitPack.
    // AAR мульти-ABI (arm64-v8a, armeabi-v7a, x86, x86_64), minSdk 24.
    implementation("com.github.singbox-libbox:libbox-android:1.14.12")
}
