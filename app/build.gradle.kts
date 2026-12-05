import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

val releaseVersionName = providers.gradleProperty("releaseVersionName").orNull
    ?.also { require(it.isNotBlank()) { "releaseVersionName must not be blank" } }
val releaseVersionCode = providers.gradleProperty("releaseVersionCode").orNull
    ?.let { value ->
        value.toIntOrNull()?.takeIf { it > 0 }
            ?: error("releaseVersionCode must be a positive integer")
    }

android {
    namespace = "ru.projectworkout.kinetimer"
    compileSdk = 35
    buildToolsVersion = "35.0.0"

    defaultConfig {
        applicationId = "ru.projectworkout.kneetempo"
        minSdk = 26
        targetSdk = 35
        versionCode = releaseVersionCode ?: 1
        versionName = releaseVersionName ?: "1.0"
    }

    signingConfigs {
        create("release") {
            val properties = Properties()
            val propertiesFile = rootDir.resolve("local.properties")
            if (propertiesFile.exists()) {
                properties.load(propertiesFile.inputStream())
            }
            val keyPath = providers.environmentVariable("RELEASE_KEYSTORE_PATH").orNull
                ?: properties.getProperty("keystore.path")
            storeFile = keyPath?.takeIf { it.isNotBlank() }?.let(::file)
            storePassword = providers.environmentVariable("RELEASE_KEYSTORE_PASSWORD").orNull
                ?: properties.getProperty("keystore.password")
            keyAlias = providers.environmentVariable("RELEASE_KEY_ALIAS").orNull
                ?: properties.getProperty("keystore.keyalias").orEmpty()
            keyPassword = providers.environmentVariable("RELEASE_KEY_PASSWORD").orNull
                ?: properties.getProperty("key.password")
        }
    }



    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
        }
        release {
            isMinifyEnabled = false // поставьте true, если хотите включить ProGuard/R8
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            // Связываем релизный билд с нашей подписью
            signingConfig = signingConfigs.getByName("release")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
    }
}

kotlin {
    jvmToolchain(17)
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.09.03")
    implementation(composeBom)
    androidTestImplementation(composeBom)

    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("androidx.core:core:1.15.0")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")

    testImplementation("junit:junit:4.13.2")

    debugImplementation("androidx.compose.ui:ui-tooling")
}
