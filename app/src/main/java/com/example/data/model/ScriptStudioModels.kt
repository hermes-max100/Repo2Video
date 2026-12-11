package com.example.data.model

import kotlin.math.roundToInt

/**
 * Creative tone/vibe presets for the interactive AI Script Generator.
 */
enum class ScriptVibePreset(
    val label: String,
    val subtitle: String,
    val promptGuidance: String
) {
    HIGH_ENERGY_LAUNCH(
        label = "High-Energy Launch",
        subtitle = "Fast cuts, bold claims, hype pacing",
        promptGuidance = "High-energy product launch tone with snappy transitions, punchy short sentences, and exciting momentum."
    ),
    FOUNDER_STORY(
        label = "Founder Story",
        subtitle = "Authentic problem-to-breakthrough arc",
        promptGuidance = "Authentic founder-led storytelling tone: relatable frustration, personal insight, clear breakthrough, and warm invitation."
    ),
    MINIMAL_KEYNOTE(
        label = "Minimal Keynote",
        subtitle = "Sleek, confident, design-first cadence",
        promptGuidance = "Sleek minimalist keynote style: calm authority, crisp phrasing, high visual clarity, and effortless polish."
    ),
    DEVELOPER_DEMO(
        label = "Developer Demo",
        subtitle = "Zero fluff, terminal proof & speed",
        promptGuidance = "Pragmatic developer-to-developer tone: zero marketing buzzwords, concrete workflow wins, code/terminal proof, and immediate utility."
    ),
    VIRAL_SHORT(
        label = "Viral Reel / Short",
        subtitle = "Pattern-interrupt hook in first 2s",
        promptGuidance = "Scroll-stopping social video pacing for TikTok/Reels/Shorts: bold 2-second pattern interrupt hook, rapid payoff, and strong CTA."
    )
}

/**
 * One-tap AI rewrite styles for polishing individual scene voiceover lines.
 */
enum class VoiceoverRewriteStyle(
    val label: String,
    val instruction: String
) {
    PUNCHIER(
        label = "Punchier",
        instruction = "Make this voiceover punchier, sharper, and higher impact while keeping it under 22 words."
    ),
    URGENT_HOOK(
        label = "Urgent Hook",
        instruction = "Rewrite as an attention-grabbing opening hook that stops scrolling in the first 2 seconds."
    ),
    CINEMATIC(
        label = "Cinematic",
        instruction = "Rewrite with dramatic, cinematic cadence and vivid imagery suitable for a product launch trailer."
    ),
    SHORT_CRISP(
        label = "Shorter",
        instruction = "Tighten to 10-14 crisp, effortless words that sound great spoken aloud."
    ),
    CONVERSATIONAL(
        label = "Natural",
        instruction = "Make it sound warm, natural, and conversational like a real creator speaking directly to the viewer."
    )
}

/**
 * A single AI-generated viral opening hook option that can be applied directly to Scene 1.
 */
data class ViralHookSuggestion(
    val headline: String,
    val voiceoverLine: String,
    val angleTag: String,
    val emotionalPreset: EmotionalPreset = EmotionalPreset.RAGE
)

/**
 * UI state for the Main Screen AI Script Generator.
 */
sealed interface ScriptGeneratorUiState {
    data object Idle : ScriptGeneratorUiState
    data class Generating(val stageMessage: String) : ScriptGeneratorUiState
    data class Success(val sceneCount: Int, val summary: String) : ScriptGeneratorUiState
    data class Error(val message: String) : ScriptGeneratorUiState
}

/**
 * Voiceover booth fine-tuning settings applied to playback and auditions.
 */
data class VoiceoverTuningConfig(
    val speedMultiplier: Float = 1.0f,
    val pitchMultiplier: Float = 1.0f,
    val previewEmotion: EmotionalPreset = EmotionalPreset.CONFIDENT,
    val musicVolume: Float = 0.65f,
    val captionsEnabled: Boolean = true
)

/**
 * Pure utility for calculating natural voiceover pacing, auto-syncing scene durations,
 * and exporting clean copyable transcripts.
 */
object ScriptPacingCalculator {
    private const val BASE_WORDS_PER_SECOND = 2.65f

    fun countWords(text: String): Int {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return 0
        return trimmed.split(Regex("\\s+")).count { it.isNotBlank() }
    }

    /**
     * Estimates spoken duration for a voiceover line given a speech speed multiplier (0.75x - 1.4x).
     */
    fun estimateSceneDurationSeconds(voiceover: String, speedMultiplier: Float = 1.0f): Float {
        val words = countWords(voiceover)
        if (words == 0) return 2.5f
        val safeSpeed = speedMultiplier.coerceIn(0.65f, 1.6f)
        val rawSeconds = (words / (BASE_WORDS_PER_SECOND * safeSpeed)) + 0.65f
        val roundedHalf = (rawSeconds * 2f).roundToInt() / 2f
        return roundedHalf.coerceIn(2.0f, 12.0f)
    }

    /**
     * Computes average words-per-minute across all scenes in the storyboard.
     */
    fun calculateWordsPerMinute(scenes: List<PromoScene>): Int {
        if (scenes.isEmpty()) return 0
        val totalWords = scenes.sumOf { countWords(it.voiceover) }
        val totalSeconds = scenes.sumOf { it.durationSeconds.toDouble() }.toFloat().coerceAtLeast(1f)
        return ((totalWords / totalSeconds) * 60f).roundToInt()
    }

    /**
     * Returns a human-friendly pacing label for the calculated WPM.
     */
    fun pacingLabel(wpm: Int): String = when {
        wpm == 0 -> "Empty"
        wpm < 120 -> "Relaxed ($wpm WPM)"
        wpm <= 175 -> "Optimal ($wpm WPM)"
        else -> "Rapid ($wpm WPM)"
    }

    /**
     * Builds a formatted plain-text script ready for clipboard sharing or teleprompter reading.
     */
    fun formatFullTranscript(brandName: String, scenes: List<PromoScene>): String {
        if (scenes.isEmpty()) return ""
        val sb = StringBuilder()
        sb.appendLine("=== $brandName Promo Script ===")
        var cursorSec = 0f
        scenes.forEachIndexed { idx, scene ->
            val start = formatSec(cursorSec)
            cursorSec += scene.durationSeconds
            val end = formatSec(cursorSec)
            sb.appendLine()
            sb.appendLine("[Scene ${idx + 1} | $start - $end | ${scene.emotionalPreset.label}] ${scene.title}")
            if (scene.subtitle.isNotBlank()) {
                sb.appendLine("Visual: ${scene.subtitle}")
            }
            sb.appendLine("VO: \"${scene.voiceover}\"")
        }
        return sb.toString().trim()
    }

    private fun formatSec(seconds: Float): String {
        val total = seconds.roundToInt().coerceAtLeast(0)
        val m = total / 60
        val s = total % 60
        return "%02d:%02d".format(m, s)
    }
}
