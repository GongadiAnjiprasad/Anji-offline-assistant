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
    // Local embedding inference uses a separate TFLite runtime, avoiding ONNX native library collisions.
    implementation("org.tensorflow:tensorflow-lite:2.16.1")
    implementation("com.github.k2-fsa.sherpa-onnx:sherpa-onnx:v2.0.1")
    // Storage Access Framework tree/document support for importing offline model files.
    implementation("androidx.documentfile:documentfile:1.0.1")
    androidTestImplementation("androidx.test:runner:1.6.2")
    androidTestImplementation("androidx.test:core:1.6.1")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
}
