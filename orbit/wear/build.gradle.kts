plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "app.orbit.wear"
    compileSdk = 36
    defaultConfig {
        // Uhr und Handy brauchen dieselbe applicationId, sonst finden sie sich nicht.
        applicationId = "app.orbit"
        minSdk = 30
        targetSdk = 35
        versionCode = 100 + (System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull() ?: 0)
        versionName = "0.5." + (System.getenv("GITHUB_RUN_NUMBER") ?: "lokal")
    }
    // Fester Schlüssel aus dem GitHub-Geheimnis ORBIT_KEYSTORE, damit Updates ohne Neuinstallation gehen.
    val ks = System.getenv("ORBIT_KEYSTORE_FILE")?.let { file(it) }?.takeIf { it.exists() }
    signingConfigs {
        if (ks != null) {
            create("orbit") {
                storeFile = ks
                storePassword = "orbit-signing"
                keyAlias = "orbit"
                keyPassword = "orbit-signing"
            }
        }
    }
    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = if (ks != null) signingConfigs.getByName("orbit") else signingConfigs.getByName("debug")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures { compose = true }
    // full: mit Browser-Engine für Claude. lite: klein, nur zum Nachladen der vollen Fassung über WLAN.
    flavorDimensions += "engine"
    productFlavors {
        create("full") { dimension = "engine" }
        create("lite") { dimension = "engine" }
    }
    // Native Bibliotheken gepackt ablegen: Die Browser-Engine ist sonst ein Vielfaches größer.
    packaging { jniLibs { useLegacyPackaging = true } }
    // Eine Uhr-App pro Prozessortyp, das Handy schickt nur die passende. Dazu eine für beide.
    splits {
        abi {
            isEnable = true
            reset()
            include("armeabi-v7a", "arm64-v8a")
            isUniversalApk = true
        }
    }
    lint {
        abortOnError = false
        checkReleaseBuilds = false
    }
}

kotlin {
    compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2026.02.01"))
    implementation("androidx.core:core-ktx:1.17.0")
    implementation("androidx.activity:activity-compose:1.12.4")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material:material-icons-extended:1.7.8")
    implementation("com.google.android.gms:play-services-wearable:19.0.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-play-services:1.10.2")
    implementation("androidx.wear.compose:compose-material3:1.5.6")
    implementation("androidx.wear.compose:compose-foundation:1.5.6")
    implementation("androidx.wear.compose:compose-navigation:1.5.6")
    implementation("androidx.wear:wear-input:1.2.0")
    implementation("androidx.wear.tiles:tiles:1.4.1")
    implementation("androidx.wear.protolayout:protolayout:1.2.1")
    implementation("androidx.wear.watchface:watchface-complications-data-source-ktx:1.2.1")
    implementation("com.google.guava:guava:33.3.1-android")
    "fullImplementation"("org.mozilla.geckoview:geckoview:152.0.20260713164047")
}
