plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

import java.util.Properties
import java.io.File

android {
    namespace = "com.bedrock.addonsmanager"
    compileSdk = 35

    // Read curseforge.api_key from local.properties or environment variable (GitHub Actions)
    val localProperties = Properties()
    val localPropertiesFile = rootProject.file("local.properties")
    var curseForgeApiKey = System.getenv("CURSEFORGE_API_KEY") ?: ""
    if (curseForgeApiKey.isEmpty() && localPropertiesFile.exists()) {
        localPropertiesFile.inputStream().use { localProperties.load(it) }
        curseForgeApiKey = localProperties.getProperty("curseforge.api_key", "")
    }
    if (curseForgeApiKey.isEmpty()) {
        val rootGradlePropertiesFile = rootProject.file("gradle.properties")
        if (rootGradlePropertiesFile.exists()) {
            val gradleProperties = Properties()
            rootGradlePropertiesFile.inputStream().use { gradleProperties.load(it) }
            curseForgeApiKey = gradleProperties.getProperty("curseforge.api_key", "")
        }
    }

    defaultConfig {
        applicationId = "com.bedrock.addonsmanager"
        minSdk = 26
        targetSdk = 35
        // Release workflow injects these from the git tag (see release.yml);
        // local/debug builds keep the 1.0.0 defaults.
        versionCode = System.getenv("APP_VERSION_CODE")?.toIntOrNull() ?: 1
        versionName = System.getenv("APP_VERSION_NAME")?.takeIf { it.isNotBlank() } ?: "1.0.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        buildConfigField("String", "CURSEFORGE_API_KEY", "\"$curseForgeApiKey\"")
    }

    signingConfigs {
        val keystorePath = System.getenv("KEYSTORE_FILE")
        if (!keystorePath.isNullOrEmpty() && file(keystorePath).exists()) {
            create("release") {
                storeFile = file(keystorePath)
                storePassword = System.getenv("KEYSTORE_PASSWORD") ?: ""
                keyAlias = System.getenv("KEY_ALIAS") ?: ""
                keyPassword = System.getenv("KEY_PASSWORD") ?: ""
            }
        }
    }

    buildTypes {
        release {
            signingConfig = signingConfigs.findByName("release")
            isMinifyEnabled = true
            isShrinkResources = true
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
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.material3)
    implementation(libs.androidx.material.icons.extended)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.androidx.navigation.compose)

    // Libsu for Root shell and I/O
    implementation(libs.libsu.core)
    implementation(libs.libsu.io)

    // Shizuku for non-root shell / run-as access
    implementation(libs.shizuku.api)
    implementation(libs.shizuku.provider)

    // Image loading with Coil
    implementation(libs.coil.compose)

    // JSON handling & Coroutines
    implementation(libs.gson)
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.kotlinx.coroutines.android)

    // Network (CurseForge)
    implementation(libs.okhttp)
    implementation(libs.okio)

    testImplementation("junit:junit:4.13.2")
    debugImplementation(libs.androidx.ui.tooling)
    debugImplementation(libs.androidx.ui.tooling.preview)
}
