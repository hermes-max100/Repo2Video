package com.example

import com.example.data.model.EmotionalPreset
import com.example.data.model.PromoScene
import com.example.data.model.SceneVisualType
import com.example.data.model.ScriptPacingCalculator
import com.example.service.GeminiPromoService
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ScriptStudioAndVoiceoverTest {

    @Test
    fun estimateSceneDuration_scalesInverselyWithVoiceSpeed() {
        val sampleLine = "Stop wasting hours editing launch videos manually when AI can build every scene in seconds."
        val normalDuration = ScriptPacingCalculator.estimateSceneDurationSeconds(sampleLine, speedMultiplier = 1.0f)
        val fasterDuration = ScriptPacingCalculator.estimateSceneDurationSeconds(sampleLine, speedMultiplier = 1.35f)
        val slowerDuration = ScriptPacingCalculator.estimateSceneDurationSeconds(sampleLine, speedMultiplier = 0.75f)

        assertTrue("Faster speed should yield shorter scene duration", fasterDuration < normalDuration)
        assertTrue("Slower speed should yield longer scene duration", slowerDuration > normalDuration)
        assertTrue("Duration stays within safe bounds", normalDuration in 2.0f..12.0f)
    }

    @Test
    fun calculateWordsPerMinute_andFormatFullTranscript_outputsTimestamps() {
        val scenes = listOf(
            PromoScene(
                orderIndex = 0,
                title = "The Hook",
                subtitle = "Opening frustration",
                voiceover = "Why does every product video take a full week to ship?",
                emotionalPreset = EmotionalPreset.RAGE,
                durationSeconds = 4.0f
            ),
            PromoScene(
                orderIndex = 1,
                title = "The Reveal",
                subtitle = "One-click studio",
                voiceover = "Meet DevDirector — turn any idea into a launch-ready promo video in seconds.",
                emotionalPreset = EmotionalPreset.CONFIDENT,
                durationSeconds = 5.0f
            )
        )

        val wpm = ScriptPacingCalculator.calculateWordsPerMinute(scenes)
        assertTrue("Expected realistic WPM between 120 and 200, got $wpm", wpm in 120..200)
        assertTrue(ScriptPacingCalculator.pacingLabel(wpm).contains("WPM"))

        val transcript = ScriptPacingCalculator.formatFullTranscript("DevDirector", scenes)
        assertTrue(transcript.contains("=== DevDirector Promo Script ==="))
        assertTrue(transcript.contains("[Scene 1 | 00:00 - 00:04 | Rage / Frustration] The Hook"))
        assertTrue(transcript.contains("[Scene 2 | 00:04 - 00:09 | Confident] The Reveal"))
        assertTrue(transcript.contains("Meet DevDirector"))
    }

    @Test
    fun parseScenesFromJson_parsesGeminiStructuredOutputAccurately() {
        val service = GeminiPromoService()
        val rawJson = """
            {
              "scenes": [
                {
                  "orderIndex": 0,
                  "title": "Stop Manual Edits",
                  "subtitle": "Zero timeline friction",
                  "voiceover": "Still spending all night cutting launch trailers?",
                  "emotionalPreset": "RAGE",
                  "durationSeconds": 3.5,
                  "visualType": "HOOK_FRUSTRATION",
                  "accentTag": "HOOK",
                  "badgeTags": ["Fast", "AI"],
                  "ctaButtonText": null
                },
                {
                  "orderIndex": 1,
                  "title": "Ship Instantly",
                  "subtitle": "Export 16:9 & 9:16",
                  "voiceover": "Generate scripts, voices, and animated clips in one studio.",
                  "emotionalPreset": "DRAMATIC",
                  "durationSeconds": 4.0,
                  "visualType": "LOGO_REVEAL_CTA",
                  "accentTag": "LAUNCH",
                  "badgeTags": ["4K Ready"],
                  "ctaButtonText": "Try Now"
                }
              ]
            }
        """.trimIndent()

        val parsed = service.parseScenesFromJson(rawJson)
        assertEquals(2, parsed.size)
        assertEquals("Stop Manual Edits", parsed[0].title)
        assertEquals(EmotionalPreset.RAGE, parsed[0].emotionalPreset)
        assertEquals(SceneVisualType.HOOK_FRUSTRATION, parsed[0].visualType)
        assertEquals(2, parsed[0].badgeTags.size)
        assertEquals("Try Now", parsed[1].ctaButtonText)
        assertEquals(EmotionalPreset.DRAMATIC, parsed[1].emotionalPreset)
    }

    @Test
    fun parseHooksFromJson_parsesThreeViralOpeningHooks() {
        val service = GeminiPromoService()
        val rawJson = """
            {
              "hooks": [
                {
                  "headline": "Kill Boring Demos",
                  "voiceoverLine": "Your product deserves better than a shaky screen recording.",
                  "angleTag": "pain point",
                  "emotionalPreset": "RAGE"
                },
                {
                  "headline": "60 Seconds To Launch",
                  "voiceoverLine": "Watch this repo turn into a studio commercial before your coffee cools.",
                  "angleTag": "speed proof",
                  "emotionalPreset": "CONFIDENT"
                },
                {
                  "headline": "What If Videos Made Themselves?",
                  "voiceoverLine": "Imagine shipping a fresh promo clip with every single release.",
                  "angleTag": "curiosity",
                  "emotionalPreset": "WHISPER"
                }
              ]
            }
        """.trimIndent()

        val hooks = service.parseHooksFromJson(rawJson)
        assertEquals(3, hooks.size)
        assertEquals("PAIN POINT", hooks[0].angleTag)
        assertEquals(EmotionalPreset.RAGE, hooks[0].emotionalPreset)
        assertEquals(EmotionalPreset.WHISPER, hooks[2].emotionalPreset)
    }

    @Test
    fun geminiModelConstants_useGemini4HydrogenWithFlashLiteFallback() {
        assertEquals("gemini-4-hydrogen", GeminiPromoService.PRIMARY_MODEL)
        assertEquals("gemini-3.5-flash-lite", GeminiPromoService.FALLBACK_MODEL)
        assertFalse(GeminiPromoService.isTransientAiFailure(IllegalArgumentException("400 bad request")))
    }
}
