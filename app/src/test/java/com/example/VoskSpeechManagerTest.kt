package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.voice.VoskModelManager
import com.example.voice.VoskModelState
import com.example.voice.VoskSpeechManager
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class VoskSpeechManagerTest {

    @Test
    fun `initializeModel reports MissingModel when no french asset or local model is present`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val modelManager = VoskModelManager(context)
        modelManager.deleteImportedModel()

        val manager = VoskSpeechManager(context, modelManager)
        val state = manager.initializeModel()

        assertTrue(state is VoskModelState.MissingModel)
        assertNull(manager.findBundledFrenchAssetModel())
    }

    @Test
    fun `extractJsonField parses Vosk partial and final JSON results`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val manager = VoskSpeechManager(context, VoskModelManager(context))

        assertEquals(
            "hauteur deux virgule cinq",
            manager.extractJsonField("""{"partial": "hauteur deux virgule cinq"}""", "partial")
        )
        assertEquals(
            "largeur trois cent douze centimètres",
            manager.extractJsonField("""{"text": "largeur trois cent douze centimètres"}""", "text")
        )
        assertEquals("", manager.extractJsonField(null, "text"))
    }

    @Test
    fun `SILENCE_TIMEOUT_MS is configured to 4 seconds for continuous dictation`() {
        assertEquals(4000L, com.example.voice.OfflineSttManager.SILENCE_TIMEOUT_MS)
    }
}
