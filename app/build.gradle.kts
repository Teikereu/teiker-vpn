import java.io.InputStream
import java.net.URI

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
        versionCode = 21
        versionName = "1.0.20"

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

    // Ядро туннеля: Xray-core — libv2ray.aar из 2dust/AndroidLibXrayLite (v26.12.31).
    // Нужно для транспорта XHTTP (xhttpSettings), которого нет в sing-box.
    // AAR мульти-ABI (arm64-v8a, armeabi-v7a, x86, x86_64), в APK попадает только arm64-v8a.
    // Файл ~64 МБ и в git не хранится: задание downloadLibV2rayAar скачивает его при сборке.
    implementation(files("libs/libv2ray.aar"))
}

// Скачивание libv2ray.aar (Xray-core) при первой сборке, если файла нет в app/libs.
val libV2rayAar = layout.projectDirectory.file("libs/libv2ray.aar").asFile
val downloadLibV2rayAar = tasks.register("downloadLibV2rayAar") {
    outputs.file(libV2rayAar)
    onlyIf { !libV2rayAar.exists() || libV2rayAar.length() < 30_000_000L }
    doLast {
        libV2rayAar.parentFile.mkdirs()
        val url = "https://github.com/2dust/AndroidLibXrayLite/releases/download/v26.12.31/libv2ray.aar"
        val input: InputStream = URI.create(url).toURL().openStream()
        try {
            libV2rayAar.outputStream().use { output -> input.copyTo(output) }
        } finally {
            input.close()
        }
        require(libV2rayAar.length() == 64_021_219L) { "libv2ray.aar скачан не полностью: ${libV2rayAar.length()} байт" }
    }
}
tasks.named("preBuild") { dependsOn(downloadLibV2rayAar) }
