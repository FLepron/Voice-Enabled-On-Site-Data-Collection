package com.example

import android.speech.tts.Voice
import com.example.voice.RhVoiceTtsHelper
import com.example.voice.TtsEngineOption
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class RhVoiceTtsHelperTest {

    @Test
    fun `isRhVoicePackage detects official RHVoice package and label variants`() {
        assertTrue(RhVoiceTtsHelper.isRhVoicePackage("com.github.olga_yakovleva.rhvoice.android"))
        assertTrue(RhVoiceTtsHelper.isRhVoicePackage("com.example.custom", "RHVoice"))
        assertFalse(RhVoiceTtsHelper.isRhVoicePackage("com.google.android.tts", "Google TTS"))
    }

    @Test
    fun `resolvePreferredEnginePackage automatically prioritizes RHVoice when no override`() {
        val engines = listOf(
            TtsEngineOption("com.google.android.tts", "Google Speech", isRhVoice = false),
            TtsEngineOption(RhVoiceTtsHelper.RHVOICE_PACKAGE, "RHVoice", isRhVoice = true)
        )

        val resolved = RhVoiceTtsHelper.resolvePreferredEnginePackage(engines, null)
        assertEquals(RhVoiceTtsHelper.RHVOICE_PACKAGE, resolved)

        val explicitOverride = RhVoiceTtsHelper.resolvePreferredEnginePackage(engines, "com.google.android.tts")
        assertEquals("com.google.android.tts", explicitOverride)
    }

    @Test
    fun `selectBestOfflineFrenchVoice skips network voices and prefers offline fr-FR`() {
        val networkFr = Voice("fr-net", Locale.FRANCE, Voice.QUALITY_VERY_HIGH, Voice.LATENCY_NORMAL, true, emptySet())
        val offlineFrCa = Voice("fr-ca", Locale.CANADA_FRENCH, Voice.QUALITY_HIGH, Voice.LATENCY_NORMAL, false, emptySet())
        val offlineFrFr = Voice("fr-fr", Locale.FRANCE, Voice.QUALITY_HIGH, Voice.LATENCY_NORMAL, false, emptySet())
        val offlineEn = Voice("en-us", Locale.US, Voice.QUALITY_VERY_HIGH, Voice.LATENCY_NORMAL, false, emptySet())

        val selected = RhVoiceTtsHelper.selectBestOfflineFrenchVoice(
            listOf(networkFr, offlineFrCa, offlineFrFr, offlineEn)
        )
        assertEquals("fr-fr", selected?.name)

        val onlyNetwork = RhVoiceTtsHelper.selectBestOfflineFrenchVoice(listOf(networkFr, offlineEn))
        assertNull(onlyNetwork)
    }
}
