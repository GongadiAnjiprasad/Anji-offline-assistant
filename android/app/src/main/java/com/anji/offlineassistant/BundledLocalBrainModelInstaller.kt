package com.anji.offlineassistant

import android.content.Context
import java.io.File

/** Installs the pinned, quantized LiteRT-LM model bundled in the APK. */
internal object BundledLocalBrainModelInstaller {
    private const val MODEL = "Qwen3-0.6B_dynamic_wi4b32_afp32.litertlm"

    fun ensureInstalled(context: Context): File {
        val target = File(context.filesDir, "local-brain")
        val model = File(target, MODEL)
        if (model.isFile && model.length() > 250L * 1024L * 1024L) return target
        ModelDirectoryInstaller.install(
            target,
            populate = { staging ->
                context.assets.open("local-brain/$MODEL").use { input ->
                    File(staging, MODEL).outputStream().use { input.copyTo(it, 1024 * 1024) }
                }
            },
            validate = { staging ->
                val staged = File(staging, MODEL)
                require(staged.isFile && staged.length() > 250L * 1024L * 1024L) {
                    "The bundled offline AI model is missing or truncated."
                }
            }
        )
        check(model.isFile && model.length() > 250L * 1024L * 1024L) {
            "The bundled offline AI model was not installed correctly."
        }
        return target
    }
}
