
import java.io.File
import java.net.URL
import java.security.MessageDigest

val bundledWakeWordAssets = layout.buildDirectory.dir("generated/wakeWordAssets")
val prepareBundledWakeWordModel by tasks.registering {
    outputs.dir(bundledWakeWordAssets)
    doLast {
        val root = layout.buildDirectory.dir("wake-word-model-download").get().asFile
        delete(root)
        val extractDir = File(root, "extract").apply { mkdirs() }
        val archive = File(root, "sherpa-onnx-kws-gigaspeech.tar.bz2")
        val modelUrl = URL("https://github.com/k2-fsa/sherpa-onnx/releases/download/kws-models/sherpa-onnx-kws-zipformer-gigaspeech-3.3M-2024-01-01.tar.bz2")
        modelUrl.openConnection().apply {
            connectTimeout = 30_000
            readTimeout = 180_000
        }.getInputStream().use { input ->
            archive.outputStream().use { output -> input.copyTo(output, 64 * 1024) }
        }

        val digest = MessageDigest.getInstance("SHA-256")
            .digest(archive.readBytes())
            .joinToString("") { "%02x".format(it) }
        check(digest == "f170013b4716e41b62b9bfd809687c207cef798ef9bc6534d524e17af9b6561a") {
            "The downloaded sherpa-onnx wake-word archive failed SHA-256 verification."
        }

        project.exec {
            workingDir = root
            commandLine("tar", "-xjf", archive.absolutePath, "-C", extractDir.absolutePath)
        }
        val modelDir = File(extractDir, "sherpa-onnx-kws-zipformer-gigaspeech-3.3M-2024-01-01")
        val files = listOf(
            "encoder-epoch-12-avg-2-chunk-16-left-64.int8.onnx",
            "decoder-epoch-12-avg-2-chunk-16-left-64.onnx",
            "joiner-epoch-12-avg-2-chunk-16-left-64.int8.onnx",
            "tokens.txt",
            "bpe.model"
        )
        val assetDir = File(bundledWakeWordAssets.get().asFile, "wake-word")
        delete(assetDir)
        check(assetDir.mkdirs()) { "Could not create generated wake-word asset directory." }
        files.forEach { name ->
            val source = File(modelDir, name)
            check(source.isFile && source.length() > 0L) { "The upstream archive is missing required file: $name" }
            source.copyTo(File(assetDir, name), overwrite = true)
        }
    }
}


val bundledTtsAssets = layout.buildDirectory.dir("generated/bundledTtsAssets")
val prepareBundledTtsModel by tasks.registering {
    outputs.dir(bundledTtsAssets)
    doLast {
        val assetDir = File(bundledTtsAssets.get().asFile, "speech-model/tts-vits")
        delete(assetDir)
        check(assetDir.mkdirs()) { "Could not create generated Telugu TTS asset directory." }
        val files = mapOf(
            "model.onnx" to "https://huggingface.co/codebucketsolutions/bolo-syspin-telugu-male/resolve/6650e4c/model.onnx?download=true",
            "tokens.txt" to "https://huggingface.co/codebucketsolutions/bolo-syspin-telugu-male/resolve/6650e4c/tokens.txt?download=true"
        )
        files.forEach { (name, sourceUrl) ->
            URL(sourceUrl).openConnection().apply {
                connectTimeout = 30_000
                readTimeout = 300_000
            }.getInputStream().use { input ->
                File(assetDir, name).outputStream().use { output -> input.copyTo(output, 64 * 1024) }
            }
            check(File(assetDir, name).isFile && File(assetDir, name).length() > 100L) {
                "Official Telugu VITS download is missing or truncated: $name"
            }
        }
        File(assetDir, "mitra-tts.properties").writeText(
            "language=te\nengine=sherpa-onnx-vits\n",
            Charsets.UTF_8
        )
    }
}

val bundledEnglishTtsAssets = layout.buildDirectory.dir("generated/bundledEnglishTtsAssets")
val bundledEnglishTtsLiteAssets = layout.buildDirectory.dir("generated/bundledEnglishTtsLiteAssets")

fun Project.registerEnglishTtsModelPreparation(
    taskName: String,
    outputDirectory: org.gradle.api.provider.Provider<org.gradle.api.file.Directory>,
    archiveName: String,
    archiveUrl: String,
    archiveSha256: String
) : org.gradle.api.tasks.TaskProvider<org.gradle.api.Task> {
    val gradleProject = this
    return tasks.register(taskName) {
        outputs.dir(outputDirectory)
        doLast {
            val root = gradleProject.layout.buildDirectory.dir("$taskName-download").get().asFile
            gradleProject.delete(root)
            check(root.mkdirs()) { "Could not create English TTS model download directory." }
            val archive = File(root, archiveName)
            URL(archiveUrl)
                .openConnection().apply { connectTimeout = 30_000; readTimeout = 300_000 }
                .getInputStream().use { input -> archive.outputStream().use { output -> input.copyTo(output, 64 * 1024) } }
            check(archive.length() > 10_000_000L) { "English Piper TTS archive is missing or truncated." }
            val digest = MessageDigest.getInstance("SHA-256")
                .digest(archive.readBytes())
                .joinToString("") { "%02x".format(it) }
            check(digest == archiveSha256) {
                "The downloaded English Piper TTS archive failed SHA-256 verification."
            }
            val extracted = File(root, "extract").apply { mkdirs() }
            gradleProject.exec {
                workingDir = root
                commandLine("tar", "-xjf", archive.absolutePath, "-C", extracted.absolutePath)
            }
            // FP16 and FP32 releases may use different top-level directory names.
            val sources = extracted.walkTopDown().filter { candidate ->
                candidate.isDirectory &&
                    File(candidate, "tokens.txt").isFile &&
                    candidate.listFiles()?.any { file -> file.isFile && file.extension == "onnx" } == true
            }.toList()
            val source = sources.singleOrNull()
                ?: error("English Piper archive must contain exactly one ONNX voice directory; found ${sources.size}.")
            val onnx = source.listFiles()?.firstOrNull { it.isFile && it.extension == "onnx" }
                ?: error("English Piper archive does not contain its ONNX voice.")
            val tokens = File(source, "tokens.txt")
            check(tokens.isFile && tokens.length() > 100L) {
                "English Piper archive is missing tokens.txt."
            }
            // sherpa-onnx 2.x removed its built-in Piper phonemizer. Supply the official
            // English lexicon so ordinary text is converted into model tokens.
            val lexicon = File(root, "lexicon-en-us.txt")
            URL("https://github.com/k2-fsa/sherpa-onnx/releases/download/tts-models/lexicon-en-us.txt")
                .openConnection().apply { connectTimeout = 30_000; readTimeout = 180_000 }
                .getInputStream().use { input -> lexicon.outputStream().use { output -> input.copyTo(output, 64 * 1024) } }
            check(lexicon.isFile && lexicon.length() > 1_000_000L) { "Official English TTS lexicon is missing or truncated." }
            val lexiconText = lexicon.readText(Charsets.UTF_8)
            val hasMitraPronunciation = Regex("(?im)^mitra\\s").containsMatchIn(lexiconText)
            val target = File(outputDirectory.get().asFile, "speech-model/tts-vits-en")
            gradleProject.delete(target)
            check(target.mkdirs()) { "Could not create English TTS asset directory." }
            onnx.copyTo(File(target, "model.onnx"), overwrite = true)
            tokens.copyTo(File(target, "tokens.txt"), overwrite = true)
            lexicon.copyTo(File(target, "lexicon.txt"), overwrite = true)
            if (!hasMitraPronunciation) File(target, "lexicon.txt").appendText("\nmitra mˈɪtɹə\n", Charsets.UTF_8)
            // LibriTTS R has 904 speakers; speaker 351 is the upstream example's
            // validated English voice. Other VITS models default to speaker 0.
            File(target, "mitra-tts.properties").writeText(
                "language=en\nengine=sherpa-onnx-vits\nspeakerId=351\n",
                Charsets.UTF_8
            )
        }
    }
}

val prepareBundledEnglishTtsModel = project.registerEnglishTtsModelPreparation(
    "prepareBundledEnglishTtsModel",
    bundledEnglishTtsAssets,
    "vits-piper-en_US-libritts_r-medium.tar.bz2",
    "https://github.com/k2-fsa/sherpa-onnx/releases/download/tts-models/vits-piper-en_US-libritts_r-medium.tar.bz2",
    "10dc268f3e371696d721486123e2705a9fc1faa113491979fde4d88dba1f1b1c"
)

// Lite uses the official half-precision version of the same LibriTTS voice.
// Full/Play variants keep the original FP32 model and speaker behavior.
val prepareBundledEnglishTtsLiteModel = project.registerEnglishTtsModelPreparation(
    "prepareBundledEnglishTtsLiteModel",
    bundledEnglishTtsLiteAssets,
    "vits-piper-en_US-libritts_r-medium-fp16.tar.bz2",
    "https://github.com/k2-fsa/sherpa-onnx/releases/download/tts-models/vits-piper-en_US-libritts_r-medium-fp16.tar.bz2",
    "74d5ccdd16c727a1312d2cdb5c645a7b782d72dcfa3049aeba2709e88d40db0c"
)

val bundledLocalBrainAssets = layout.buildDirectory.dir("generated/bundledLocalBrainAssets")
val prepareBundledLocalBrainModel by tasks.registering {
    outputs.dir(bundledLocalBrainAssets)
    doLast {
        val target = File(bundledLocalBrainAssets.get().asFile, "local-brain")
        delete(target)
        check(target.mkdirs()) { "Could not create local AI model asset directory." }
        val model = File(target, "Qwen3-0.6B_dynamic_wi4b32_afp32.litertlm")
        val url = "https://huggingface.co/litert-community/Qwen3-0.6B/resolve/e6bb3e4a1eb3f663153f0c1c12b735d64be657a7/Qwen3-0.6B_dynamic_wi4b32_afp32.litertlm?download=true"
        URL(url).openConnection().apply { connectTimeout = 30_000; readTimeout = 600_000 }
            .getInputStream().use { input -> model.outputStream().use { output -> input.copyTo(output, 1024 * 1024) } }
        check(model.isFile && model.length() > 250L * 1024L * 1024L) {
            "Bundled LiteRT-LM Qwen3 model is missing or truncated."
        }
    }
}

val bundledAsrAssets = layout.buildDirectory.dir("generated/bundledAsrAssets")
val prepareBundledAsrModel by tasks.registering {
    outputs.dir(bundledAsrAssets)
    doLast {
        val root = layout.buildDirectory.dir("asr-model-download").get().asFile
        delete(root)
        val extractDir = File(root, "extract").apply { mkdirs() }
        val archive = File(root, "sherpa-onnx-whisper-tiny.tar.bz2")
        URL("https://github.com/k2-fsa/sherpa-onnx/releases/download/asr-models/sherpa-onnx-whisper-tiny.tar.bz2")
            .openConnection().apply {
                connectTimeout = 30_000
                readTimeout = 300_000
            }.getInputStream().use { input ->
                archive.outputStream().use { output -> input.copyTo(output, 64 * 1024) }
            }
        project.exec {
            workingDir = root
            commandLine("tar", "-xjf", archive.absolutePath, "-C", extractDir.absolutePath)
        }
        val modelDir = File(extractDir, "sherpa-onnx-whisper-tiny")
        val assetDir = File(bundledAsrAssets.get().asFile, "speech-model/whisper-multilingual")
        delete(assetDir)
        check(assetDir.mkdirs()) { "Could not create generated Whisper ASR asset directory." }
        val files = mapOf(
            "tiny-encoder.int8.onnx" to "encoder.onnx",
            "tiny-decoder.int8.onnx" to "decoder.onnx",
            "tiny-tokens.txt" to "tokens.txt"
        )
        files.forEach { (sourceName, targetName) ->
            val source = File(modelDir, sourceName)
            check(source.isFile && source.length() > 0L) {
                "Official multilingual Whisper archive is missing $sourceName"
            }
            source.copyTo(File(assetDir, targetName), overwrite = true)
        }
        // sherpa-onnx Whisper stores byte-BPE token symbols as Base64 + ID.
        // Language IDs (including en and te) are built into Whisper's multilingual
        // tokenizer, so they are not literal rows in tiny-tokens.txt.
        val tokenRows = File(assetDir, "tokens.txt").readLines()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .map { it.split(Regex("\\s+")) }
        check(tokenRows.size == 50_257 &&
            tokenRows.firstOrNull()?.let { it.size == 2 && it[0] == "IQ==" && it[1] == "0" } == true &&
            tokenRows.withIndex().all { (index, row) ->
                row.size == 2 &&
                    row[0].matches(Regex("[A-Za-z0-9+/=]+")) &&
                    row[1].toIntOrNull() == index
            }) {
            "Bundled Whisper token vocabulary is not the expected official multilingual tiny format."
        }
    }
}

// Keep model assets in standalone QA/release APKs. The Play Store AAB uses the
// install-time :modelassets pack instead, so its base module stays small.
// Full variants retain the Telugu VITS voice. liteRelease omits that voice and
// the large local-brain model, uses the official FP16 English voice, and keeps
// imported LiteRT and Sherpa VITS models supported through the picker.
val commonSpeechModelAssetDirectories = listOf(
    bundledWakeWordAssets,
    bundledAsrAssets
)
val generatedSpeechModelAssetDirectories = commonSpeechModelAssetDirectories + bundledTtsAssets + bundledEnglishTtsAssets
val liteSpeechModelAssetDirectories = commonSpeechModelAssetDirectories + bundledEnglishTtsLiteAssets
val generatedModelAssetDirectories = generatedSpeechModelAssetDirectories + bundledLocalBrainAssets

val commonSpeechModelPreparationTasks = listOf(
    prepareBundledWakeWordModel,
    prepareBundledAsrModel
)
val fullSpeechModelPreparationTasks = commonSpeechModelPreparationTasks + listOf(
    prepareBundledTtsModel,
    prepareBundledEnglishTtsModel
)
val liteSpeechModelPreparationTasks = commonSpeechModelPreparationTasks + prepareBundledEnglishTtsLiteModel
val fullModelPreparationTasks = fullSpeechModelPreparationTasks + prepareBundledLocalBrainModel
val modelPreparationByVariant = mapOf(
    "debug" to fullModelPreparationTasks,
    "release" to fullModelPreparationTasks,
    "sideload" to fullModelPreparationTasks,
    "online" to fullModelPreparationTasks,
    // Keep the existing Play APK audit preparation behavior. The AAB itself
    // receives models through modelassets, not through app base assets.
    "playRelease" to fullModelPreparationTasks,
    "liteRelease" to liteSpeechModelPreparationTasks
)
modelPreparationByVariant.forEach { (variant, preparationTasks) ->
    val preVariantBuild = "pre${variant.replaceFirstChar { it.uppercase() }}Build"
    tasks.matching { it.name == preVariantBuild }.configureEach {
        dependsOn(preparationTasks)
    }
}

plugins { id("com.android.application"); id("org.jetbrains.kotlin.android") }

// AGP creates instrumentation tasks for one test build type at a time.
// Keep debug as the default and opt into online tests explicitly in CI.
val mitraTestBuildType = providers.gradleProperty("mitraTestBuildType").orElse("debug").get()
require(mitraTestBuildType in setOf("debug", "online")) {
    "mitraTestBuildType must be debug or online, not '$mitraTestBuildType'."
}

val mitraKeystorePath = providers.environmentVariable("MITRA_KEYSTORE_PATH").orNull
val mitraStorePassword = providers.environmentVariable("MITRA_STORE_PASSWORD").orNull
val mitraKeyAlias = providers.environmentVariable("MITRA_KEY_ALIAS").orNull
val mitraKeyPassword = providers.environmentVariable("MITRA_KEY_PASSWORD").orNull
val hasMitraReleaseSigning = listOf(mitraKeystorePath, mitraStorePassword, mitraKeyAlias, mitraKeyPassword).all { !it.isNullOrBlank() }

android {
    namespace = "com.anji.offlineassistant"
    compileSdk = 36
    testBuildType = mitraTestBuildType
    buildFeatures {
        buildConfig = true
    }
    defaultConfig {
        applicationId = "com.anji.offlineassistant"
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "0.1.0"
        buildConfigField("boolean", "PLAY_ASSET_PACK_ENABLED", "false")
        buildConfigField("boolean", "BUNDLED_LOCAL_BRAIN_ENABLED", "true")
        buildConfigField("boolean", "BUNDLED_TELUGU_TTS_ENABLED", "true")
        // Offline is the default for every existing variant. Only the explicit
        // online build type opts into the network client and INTERNET permission.
        buildConfigField("boolean", "ONLINE_ENABLED", "false")
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }
    packaging {
        jniLibs {
        }
    }
    signingConfigs {
        if (hasMitraReleaseSigning) {
            create("mitraRelease") {
                storeFile = File(requireNotNull(mitraKeystorePath))
                storePassword = mitraStorePassword
                keyAlias = mitraKeyAlias
                keyPassword = mitraKeyPassword
            }
        }
    }
    assetPacks += listOf(":modelassets")
    buildTypes {
        getByName("debug") {
            buildConfigField("boolean", "NOTIFICATION_ACCESS_ENABLED", "true")
        }
        getByName("release") {
            buildConfigField("boolean", "NOTIFICATION_ACCESS_ENABLED", "true")
            if (hasMitraReleaseSigning) {
                signingConfig = signingConfigs.getByName("mitraRelease")
            }
        }
        create("playRelease") {
            initWith(getByName("release"))
            matchingFallbacks += listOf("release")
            buildConfigField("boolean", "PLAY_ASSET_PACK_ENABLED", "true")
            buildConfigField("boolean", "NOTIFICATION_ACCESS_ENABLED", "true")
            if (hasMitraReleaseSigning) {
                signingConfig = signingConfigs.getByName("mitraRelease")
            }
        }
        create("sideload") {
            initWith(getByName("debug"))
            applicationIdSuffix = ".sideload"
            versionNameSuffix = "-sideload"
            buildConfigField("boolean", "NOTIFICATION_ACCESS_ENABLED", "false")
        }
        create("liteRelease") {
            initWith(getByName("release"))
            matchingFallbacks += listOf("release")
            applicationIdSuffix = ".lite"
            versionNameSuffix = "-lite"
            buildConfigField("boolean", "BUNDLED_LOCAL_BRAIN_ENABLED", "false")
            buildConfigField("boolean", "BUNDLED_TELUGU_TTS_ENABLED", "false")
            buildConfigField("boolean", "NOTIFICATION_ACCESS_ENABLED", "true")
            if (hasMitraReleaseSigning) {
                signingConfig = signingConfigs.getByName("mitraRelease")
            }
        }
        create("online") {
            initWith(getByName("debug"))
            matchingFallbacks += listOf("debug", "release")
            signingConfig = signingConfigs.getByName("debug")
            buildConfigField("boolean", "ONLINE_ENABLED", "true")
            buildConfigField("boolean", "NOTIFICATION_ACCESS_ENABLED", "true")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

// Register model assets only after all APK build types exist. The Play AAB's
// playRelease source set intentionally receives no model assets in its base module.
// liteRelease receives speech models but not bundledLocalBrainAssets.
val standaloneModelAssetsByVariant = mapOf(
    "debug" to generatedModelAssetDirectories,
    "release" to generatedModelAssetDirectories,
    "sideload" to generatedModelAssetDirectories,
    "online" to generatedModelAssetDirectories,
    "liteRelease" to liteSpeechModelAssetDirectories
)
standaloneModelAssetsByVariant.forEach { (variant, directories) ->
    val sourceSet = android.sourceSets.findByName(variant) ?: android.sourceSets.create(variant)
    directories.forEach { directory ->
        sourceSet.assets.srcDir(directory)
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.15.0")
    // Official sherpa-onnx Kotlin/JNI runtime. Wake, Whisper ASR and English/Telugu
    // speech model assets are generated and packaged into the APK at build time.
    // Full variants also package the LiteRT-LM Qwen model as a local APK asset;
    // liteRelease omits it and supports user-imported models. No runtime download.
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

// Ensure generated models exist before AGP validates the install-time asset pack source directory.
tasks.configureEach {
    if (name.startsWith("assetPack") && name.endsWith("PreBundleTask")) {
        dependsOn(":modelassets:syncGeneratedModelAssets")
    }
}
