package com.anji.offlineassistant

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class ModelDirectoryInstallerTest {
    @Test
    fun failedValidationPreservesExistingModel() {
        val root = File(InstrumentationRegistry.getInstrumentation().targetContext.cacheDir, "mitra-model-${System.nanoTime()}")
        val target = File(root, "model")
        assertTrue(target.mkdirs())
        File(target, "version.txt").writeText("working")
        try {
            try {
                ModelDirectoryInstaller.install(
                    target,
                    populate = { File(it, "version.txt").writeText("broken") },
                    validate = { throw IllegalArgumentException("invalid model") }
                )
                throw AssertionError("Validation should fail")
            } catch (expected: IllegalArgumentException) {
                assertEquals("invalid model", expected.message)
            }
            assertEquals("working", File(target, "version.txt").readText())
            assertEquals(1, root.listFiles()?.size)
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun successfulInstallReplacesOldModelAsOneDirectorySwap() {
        val root = File(InstrumentationRegistry.getInstrumentation().targetContext.cacheDir, "mitra-model-${System.nanoTime()}")
        val target = File(root, "model")
        assertTrue(target.mkdirs())
        File(target, "version.txt").writeText("old")
        try {
            ModelDirectoryInstaller.install(
                target,
                populate = { File(it, "version.txt").writeText("new") },
                validate = { require(File(it, "version.txt").readText() == "new") }
            )
            assertEquals("new", File(target, "version.txt").readText())
            assertEquals(1, root.listFiles()?.size)
        } finally {
            root.deleteRecursively()
        }
    }
}
