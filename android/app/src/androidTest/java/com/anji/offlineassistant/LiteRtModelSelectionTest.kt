package com.anji.offlineassistant

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class LiteRtModelSelectionTest {
    @Test
    fun usesAndroidCacheDirectoryAndVerifiesActualWriteAccess() {
        val androidCache = InstrumentationRegistry.getInstrumentation().targetContext.cacheDir
        val cache = LiteRtModelSelection.ensureCacheDirectory(androidCache)
        assertEquals(androidCache.canonicalFile, cache)
        assertTrue(cache.isDirectory)
        assertTrue(cache.listFiles()?.none { it.name.startsWith(".mitra-litert-write-test-") } == true)
    }

    @Test
    fun rejectsCachePathThatCannotBeCreatedAsDirectory() {
        val root = File(InstrumentationRegistry.getInstrumentation().targetContext.cacheDir, "litert-cache-blocker-${System.nanoTime()}")
        assertTrue(root.parentFile!!.isDirectory)
        root.writeText("not a directory")
        try {
            try {
                LiteRtModelSelection.ensureCacheDirectory(File(root, "cache"))
                fail("Cache creation under a regular file must fail clearly")
            } catch (expected: IllegalStateException) {
                assertTrue(expected.message!!.contains("cache directory"))
            }
        } finally { root.delete() }
    }
    @Test
    fun selectsOnlyModelInFolderAndReturnsCanonicalFile() {
        val root = File(InstrumentationRegistry.getInstrumentation().targetContext.cacheDir, "litert-select-${System.nanoTime()}")
        assertTrue(root.mkdirs())
        try {
            File(root, "readme.txt").writeText("model instructions")
            val model = File(root, "mitra.litertlm").apply { writeBytes(byteArrayOf(1, 2, 3)) }
            assertEquals(model.canonicalFile, LiteRtModelSelection.resolve(root))
        } finally { root.deleteRecursively() }
    }

    @Test
    fun rejectsAmbiguousModelFolderInsteadOfSilentlyChoosingFirst() {
        val root = File(InstrumentationRegistry.getInstrumentation().targetContext.cacheDir, "litert-ambiguous-${System.nanoTime()}")
        assertTrue(root.mkdirs())
        try {
            File(root, "a.litertlm").writeBytes(byteArrayOf(1))
            File(root, "b.litertlm").writeBytes(byteArrayOf(2))
            try {
                LiteRtModelSelection.resolve(root)
                fail("Ambiguous model selection must be rejected")
            } catch (expected: IllegalArgumentException) {
                assertTrue(expected.message!!.contains("contains 2 LiteRT-LM models"))
            }
        } finally { root.deleteRecursively() }
    }

    @Test
    fun rejectsEmptyAndWrongExtensionFiles() {
        val root = File(InstrumentationRegistry.getInstrumentation().targetContext.cacheDir, "litert-invalid-${System.nanoTime()}")
        assertTrue(root.mkdirs())
        try {
            val empty = File(root, "empty.litertlm").apply { createNewFile() }
            try {
                LiteRtModelSelection.resolve(empty)
                fail("Empty model must be rejected")
            } catch (expected: IllegalArgumentException) {
                assertTrue(expected.message!!.contains("empty or cannot be read"))
            }
            val wrong = File(root, "model.bin").apply { writeBytes(byteArrayOf(1)) }
            try {
                LiteRtModelSelection.resolve(wrong)
                fail("Wrong extension must be rejected")
            } catch (expected: IllegalArgumentException) {
                assertTrue(expected.message!!.contains("Select a .litertlm"))
            }
        } finally { root.deleteRecursively() }
    }
}