package com.anji.offlineassistant

import java.io.File

/** Installs a local model directory without destroying the last working copy on failure. */
internal object ModelDirectoryInstaller {
    fun install(target: File, populate: (File) -> Unit, validate: (File) -> Unit) {
        val parent = requireNotNull(target.absoluteFile.parentFile) { "Model target has no parent directory." }
        require(parent.exists() || parent.mkdirs()) { "Cannot create model storage directory." }
        val suffix = System.nanoTime().toString()
        val staging = File(parent, ".${target.name}.staging-$suffix")
        val backup = File(parent, ".${target.name}.backup-$suffix")
        require(staging.mkdirs()) { "Cannot create temporary model directory." }
        var movedOldTarget = false
        try {
            populate(staging)
            validate(staging)
            if (target.exists()) {
                require(target.renameTo(backup)) { "Cannot preserve the existing model before replacement." }
                movedOldTarget = true
            }
            if (!staging.renameTo(target)) {
                if (movedOldTarget) backup.renameTo(target)
                throw IllegalStateException("Cannot activate the imported model directory.")
            }
            if (movedOldTarget) backup.deleteRecursively()
        } catch (failure: Throwable) {
            staging.deleteRecursively()
            if (!target.exists() && movedOldTarget && backup.exists()) backup.renameTo(target)
            throw failure
        } finally {
            if (staging.exists()) staging.deleteRecursively()
            if (target.exists() && backup.exists()) backup.deleteRecursively()
        }
    }
}
