plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
}

val envVersionCode = System.getenv("KM_VERSION_CODE")?.toIntOrNull()
val resolvedVersionCode = envVersionCode?.coerceAtLeast(2) ?: 2
val resolvedVersionName = System.getenv("KM_VERSION_NAME")?.takeIf { it.isNotBlank() }
    ?: "1.1.$resolvedVersionCode"

android {
    namespace = "com.kamaje122.kmknow"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.kamaje122.kmknow"
        minSdk = 26
        targetSdk = 35
        versionCode = resolvedVersionCode
        versionName = resolvedVersionName

        buildConfigField("String", "GITHUB_REPO", "\"kamaJe122/KMKnow\"")

        vectorDrawables {
            useSupportLibrary = true
        }
    }

    val secretKeystoreFile = rootProject.file("kmknow-release.jks")
    val hasSecretKeystore = secretKeystoreFile.exists() &&
        !System.getenv("KMKNOW_STORE_PASS").isNullOrBlank()

    signingConfigs {
        // 固定簽章金鑰：確保本機與每次 GitHub Actions 建置出的 APK 簽章完全一致，App 內建更新可直接覆蓋安裝
        create("kmFixed") {
            storeFile = file("km-know.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
        if (hasSecretKeystore) {
            create("releaseSecret") {
                storeFile = secretKeystoreFile
                storePassword = System.getenv("KMKNOW_STORE_PASS")
                keyAlias = System.getenv("KMKNOW_KEY_ALIAS") ?: "kmknow"
                keyPassword = System.getenv("KMKNOW_KEY_PASS")
                    ?: System.getenv("KMKNOW_STORE_PASS")
            }
        }
    }

    buildTypes {
        debug {
            signingConfig = signingConfigs.getByName("kmFixed")
        }
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            signingConfig = if (hasSecretKeystore) {
                signingConfigs.getByName("releaseSecret")
            } else {
                signingConfigs.getByName("kmFixed")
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
        buildConfig = true
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.09.03")
    implementation(composeBom)

    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.6")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.6")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.6")
    implementation("androidx.savedstate:savedstate-ktx:1.2.1")
    implementation("androidx.activity:activity-compose:1.9.2")

    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")

    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")
    implementation("io.coil-kt:coil-compose:2.7.0")

    debugImplementation("androidx.compose.ui:ui-tooling")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
}
