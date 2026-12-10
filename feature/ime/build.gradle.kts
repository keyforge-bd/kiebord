plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "com.codepotro.borno.feature.ime"
    compileSdk = 36
    ndkVersion = "26.2.11394342"

    defaultConfig {
        minSdk = 24
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildFeatures {
        compose = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    sourceSets {
        named("main") {
            jniLibs.srcDirs("src/main/jniLibs")
        }
    }
}

// Automated cargo-ndk bridge task to build Rust core into jniLibs
val repoRootDir = projectDir.parentFile.parentFile
val buildRustCore = tasks.register<Exec>("buildRustCore") {
    val rustProjectDir = repoRootDir.resolve("native/borno-engine")
    val jniLibsDir = file("${projectDir}/src/main/jniLibs")
    val cargoExecutable = run {
        val userHome = System.getProperty("user.home")
        val winCargo = file("$userHome/.cargo/bin/cargo.exe")
        val unixCargo = file("$userHome/.cargo/bin/cargo")
        when {
            winCargo.exists() -> winCargo.absolutePath
            unixCargo.exists() -> unixCargo.absolutePath
            else -> "cargo"
        }
    }

    workingDir = rustProjectDir

    // arm64 + 32-bit ARM (Android Go phones are armeabi-v7a only)
    commandLine(
        cargoExecutable, "ndk",
        "-t", "arm64-v8a", "-t", "armeabi-v7a",
        "-o", jniLibsDir.absolutePath,
        "build", "--release"
    )

    inputs.dir(rustProjectDir.resolve("src"))
    inputs.file(rustProjectDir.resolve("Cargo.toml"))
    outputs.dir(jniLibsDir)
}

tasks.matching { it.name.startsWith("merge") && it.name.endsWith("JniLibFolders") }.configureEach {
    dependsOn(buildRustCore)
}

// Compile .combined dictionaries into binary .dict assets
val compileDictionaries = tasks.register<Exec>("compileDictionaries") {
    val rustProjectDir = repoRootDir.resolve("native/borno-engine")
    val cargoExecutable = run {
        val userHome = System.getProperty("user.home")
        val winCargo = file("$userHome/.cargo/bin/cargo.exe")
        val unixCargo = file("$userHome/.cargo/bin/cargo")
        when {
            winCargo.exists() -> winCargo.absolutePath
            unixCargo.exists() -> unixCargo.absolutePath
            else -> "cargo"
        }
    }

    workingDir = rustProjectDir
    commandLine(cargoExecutable, "run", "--bin", "compile_dict")

    inputs.dir(repoRootDir.resolve("assets-src/dictionaries"))
    outputs.dir(file("${projectDir}/src/main/assets/dictionaries"))
}

tasks.matching { it.name.startsWith("merge") && it.name.endsWith("Assets") }.configureEach {
    dependsOn(compileDictionaries)
}

dependencies {
    implementation(project(":core:common"))
    implementation(project(":core:data"))
    implementation(project(":core:theme"))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons)
    implementation(libs.androidx.emoji2.emojipicker)
    implementation(libs.androidx.emoji2)
    // Inline autofill (password/credential chips in the toolbar row):
    // style bundle helpers for the API-30+ inline suggestions UI.
    implementation(libs.androidx.autofill)
    // On-device translation only (ML Kit); language packs download on demand.
    implementation("com.google.mlkit:translate:17.0.3")
    // On-device Bangla voice punctuation (YellowMIST int8 ONNX model,
    // Apache-2.0, optional download pack - see PunctuationPack; the
    // model itself is not in the APK). Fully offline; dictated text
    // never leaves the phone. Runtime pinned to 1.20.0: 1.32's
    // native libs are ~62 MB for the two ARM ABIs (0.3.46 APK was
    // 111 MB); 1.20 is ~32 MB and runs this opset-17 model fine
    // (verified locally with onnxruntime 1.20.1).
    implementation("com.microsoft.onnxruntime:onnxruntime-android:1.20.0")

    testImplementation(libs.junit)
}
