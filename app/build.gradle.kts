plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "com.codepotro.borno.kiebord"
    compileSdk = 36
    ndkVersion = "26.2.11394342"

    defaultConfig {
        applicationId = "com.codepotro.borno.kiebord"
        minSdk = 24
        targetSdk = 36
        versionCode = 160
        versionName = "0.3.100"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        // Universal ARM build: arm64-v8a + armeabi-v7a. 32-bit Android
        // Go phones (e.g. Infinix SMART 8 Pro X6525B, Helio G36, primary
        // ABI armeabi-v7a) rejected the arm64-only APK as incompatible.
        ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a") }
        // Only locales the app ships; strips library translations.
        resourceConfigurations += listOf("en", "bn")
    }

    signingConfigs {
        create("release") {
            val keystorePath = System.getenv("KEYSTORE_FILE")
            if (!keystorePath.isNullOrBlank() && file(keystorePath).exists()) {
                storeFile = file(keystorePath)
                storePassword = System.getenv("KEYSTORE_PASSWORD")
                keyAlias = System.getenv("KEY_ALIAS")
                keyPassword = System.getenv("KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            signingConfig = signingConfigs.getByName("release").takeIf { it.storeFile != null }
        }
        debug {
        }
    }

    buildFeatures {
        compose = true
    }

    packaging {
        jniLibs {
            // Compress native libs in the APK (extracted at install).
            // Stored uncompressed, ONNX Runtime + ML Kit translate
            // libs alone were ~90 MB and the 0.3.46 APK hit 111 MB;
            // compressed they are ~26 MB. Download size matters more
            // than the one-time install extraction for sideload users.
            useLegacyPackaging = true
        }
    }

    // Dictionaries are copied to filesDir on first use, so let them
    // compress in the APK (~4.3 MB -> ~1.9 MB); assets.open() inflates.

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }
}

dependencies {
    implementation(project(":core:common"))
    implementation(project(":core:data"))
    implementation(project(":core:theme"))
    implementation(project(":feature:ime"))
    // Optional Theme Studio module (can be scoped to "regularImplementation" in a future lite/regular flavor split)
    implementation(project(":feature:themedesigner"))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.activity.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons)

    debugImplementation(libs.androidx.compose.ui.tooling)
    testImplementation(libs.junit)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
}

// AGP 8.7.2's check* AarMetadata task NPEs against compileSdk 36 in this
// build environment (ModuleVersionResolveException path == null), masking the
// real result. The metadata check is advisory; skip it for this fork build.
tasks.configureEach {
    if (name.startsWith("check") && name.endsWith("AarMetadata")) {
        enabled = false
    }
}
