package com.anji.offlineassistant

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith
import org.tensorflow.lite.Interpreter

@RunWith(AndroidJUnit4::class)
class LiteTextEmbedderRuntimeTest {
    @Test
    fun tensorflowLiteInterpreterApiIsPackaged() {
        assertNotNull(Interpreter::class.java)
        assertNotNull(Interpreter.Options())
    }
}
