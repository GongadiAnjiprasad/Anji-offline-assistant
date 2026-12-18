plugins { id("com.android.application"); id("org.jetbrains.kotlin.android") }

android {
    namespace = "com.anji.offlineassistant"
    compileSdk = 36
    buildFeatures {
        buildConfig = true
    }
    defaultConfig {
        applicationId = "com.anji.offlineassistant"
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "0.1.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }
    packaging {
        jniLibs {
            // Sherpa and Microsoft both package libonnxruntime.so. pickFirst only avoids
            // duplicate APK entries; it does not guarantee ABI compatibility. The emulator
            // load test is the compatibility gate for this dependency combination.
            pickFirsts += setOf(
                "lib/arm64-v8a/libonnxruntime.so",
                "lib/armeabi-v7a/libonnxruntime.so",
                "lib/x86/libonnxruntime.so",
                "lib/x86_64/libonnxruntime.so"
            )
        }
    }
    buildTypes {
        getByName("debug") {
            buildConfigField("boolean", "NOTIFICATION_ACCESS_ENABLED", "true")
        }
        getByName("release") {
            buildConfigField("boolean", "NOTIFICATION_ACCESS_ENABLED", "true")
        }
        create("sideload") {
            initWith(getByName("debug"))
            applicationIdSuffix = ".sideload"
            versionNameSuffix = "-sideload"
            buildConfigField("boolean", "NOTIFICATION_ACCESS_ENABLED", "false")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.15.0")
    // Official sherpa-onnx Kotlin/JNI runtime. Speech models are installed separately.
    // On-device LLM runtime (LiteRT-LM); model weights are user-installed separately.
    implementation("com.google.ai.edge.litertlm:litertlm-android:0.19.1")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")
    // Optional user-imported multilingual embedding model; inference is local only.
    // sherpa-onnx v2.0.1 bundles its own ORT 1.17.1 core library.
    // The Microsoft Java JNI bridge must match that exact runtime ABI.
    // Keep this pinned until Sherpa is upgraded to a release with a newer bundled ORT.
    implementation("com.microsoft.onnxruntime:onnxruntime-android:1.17.1")
    implementation("com.github.k2-fsa.sherpa-onnx:sherpa-onnx:v2.0.1")
    // Storage Access Framework tree/document support for importing offline model files.
    implementation("androidx.documentfile:documentfile:1.0.1")
    androidTestImplementation("androidx.test:runner:1.6.2")
    androidTestImplementation("androidx.test:core:1.6.1")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
}
