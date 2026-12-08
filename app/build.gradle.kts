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
        versionCode = 51
        versionName = "0.3.6-screenshot.22"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        // Optimized for the user's arm64 phone (CMF Phone 1): dropping
        // armeabi-v7a + x86_64 native libs saves ~1.5 MB. v1 stays universal.
        ndk { abiFilters += listOf("arm64-v8a") }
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
