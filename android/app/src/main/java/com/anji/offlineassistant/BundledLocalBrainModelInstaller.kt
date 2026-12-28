package com.anji.offlineassistant

import android.content.Context
import java.io.File

/** Installs the pinned LiteRT-LM model in full builds; lite builds use imported models. */
internal object BundledLocalBrainModelInstaller {
    private const val MODEL = "Qwen3-0.6B_dynamic_wi4b32_afp32.litertlm"

    /** Returns the private directory only when the user has imported a non-empty model. */
    fun importedModelDirectory(context: Context): File? {
        val target = File(context.filesDir, "local-brain")
        val models = target.listFiles()?.filter {
            it.isFile && it.extension.equals("litertlm", ignoreCase = true) && it.length() > 0L
        }.orEmpty()
        return if (models.isEmpty()) null else target
    }

    fun ensureInstalled(context: Context): File {
        val target = File(context.filesDir, "local-brain")
        if (!BuildConfig.BUNDLED_LOCAL_BRAIN_ENABLED) return target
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
