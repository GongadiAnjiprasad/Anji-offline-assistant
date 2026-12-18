plugins { id("com.android.application"); id("org.jetbrains.kotlin.android") }

android {
    namespace = "com.anji.offlineassistant"
    compileSdk = 36
    defaultConfig {
        applicationId = "com.anji.offlineassistant"
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "0.1.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }
    buildFeatures { buildConfig = true }
    packaging {
        jniLibs {
            // sherpa-onnx v2.0.1 and the Java ONNX Runtime API both ship this
            // native library. Keep one copy; both dependencies use the 1.28 API line.
            pickFirsts += "**/libonnxruntime.so"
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
    implementation("com.github.k2-fsa.sherpa-onnx:sherpa-onnx:v2.0.1")
    // Optional user-imported multilingual embedding model; inference is local only.
    implementation("com.microsoft.onnxruntime:onnxruntime-android:1.28.0")
    // Storage Access Framework tree/document support for importing offline model files.
    implementation("androidx.documentfile:documentfile:1.0.1")
    androidTestImplementation("androidx.test:runner:1.6.2")
    androidTestImplementation("androidx.test:core:1.6.1")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
}
