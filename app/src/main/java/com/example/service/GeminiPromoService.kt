package com.example.service

import android.util.Log
import com.example.data.model.AspectRatioFormat
import com.example.data.model.BrandProfile
import com.example.data.model.EmotionalPreset
import com.example.data.model.NarrativeTemplate
import com.example.data.model.PromoScene
import com.example.data.model.SceneVisualType
import com.example.data.model.ScriptVibePreset
import com.example.data.model.ViralHookSuggestion
import com.example.data.model.VoiceoverRewriteStyle
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import java.util.UUID

/**
 * Gemini AI service powered by Firebase AI Logic (`Firebase.ai`) and App Check.
 * Uses `gemini-4-hydrogen` (`ThinkingLevel.LOW`) as the primary model with automatic
 * split-timeout failover (`25s` primary -> `35s` fallback) to `gemini-3.5-flash-lite`
 * (`ThinkingLevel.MINIMAL`) on transient errors or timeouts.
 */
class GeminiPromoService {

    companion object {
        private const val TAG = "GeminiPromoService"
        const val PRIMARY_MODEL = "gemini-4-hydrogen"
        const val FALLBACK_MODEL = "gemini-3.5-flash-lite"
        private const val PRIMARY_TIMEOUT_MS = 25_000L
        private const val FALLBACK_TIMEOUT_MS = 35_000L

        private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
        private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
        private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
            "unavailable",
            "overloaded",
            "high demand",
            "resource exhausted",
            "resource_exhausted",
            "quota",
            "rate limit",
            "too many requests",
            "deadline exceeded"
        )

        fun isTransientAiFailure(e: Exception): Boolean {
            if (e is RequestTimeoutException || e is QuotaExceededException) {
                return true
            }
            if (e is ServerException) {
                val message = e.message.orEmpty().lowercase()
                if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                    return false
                }
                return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                    TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
            }
            return false
        }
    }

    private val brandSchema by lazy {
        Schema.obj(
            properties = mapOf(
                "name" to Schema.string(description = "Product or repository name"),
                "tagline" to Schema.string(description = "Punchy tagline, max 10 words"),
                "description" to Schema.string(description = "Short 1-2 sentence product description"),
                "primaryColorHex" to Schema.string(description = "Modern vibrant hex color like #6366F1"),
                "secondaryColorHex" to Schema.string(description = "Secondary complementary hex color"),
                "accentColorHex" to Schema.string(description = "Accent highlight hex color"),
                "techStack" to Schema.array(
                    items = Schema.string(),
                    description = "4-6 technologies or frameworks used"
                ),
                "keyFeatures" to Schema.array(
                    items = Schema.string(),
                    description = "3-5 killer features, max 8 words each"
                ),
                "targetAudience" to Schema.string(description = "Primary target audience")
            )
        )
    }

    private val scriptSchema by lazy {
        Schema.obj(
            properties = mapOf(
                "scenes" to Schema.array(
                    items = Schema.obj(
                        properties = mapOf(
                            "orderIndex" to Schema.integer(description = "Zero-based scene order"),
                            "title" to Schema.string(description = "Short punchy scene title"),
                            "subtitle" to Schema.string(description = "Short subtitle"),
                            "voiceover" to Schema.string(description = "Compelling narration line (12-25 words)"),
                            "emotionalPreset" to Schema.enumeration(
                                values = listOf("RAGE", "WHISPER", "CONFIDENT", "WARM", "DRAMATIC"),
                                description = "Emotional vocal tone for this scene"
                            ),
                            "durationSeconds" to Schema.double(description = "Scene duration in seconds (2.5 to 6.0)"),
                            "visualType" to Schema.enumeration(
                                values = listOf(
                                    "HOOK_FRUSTRATION",
                                    "CODE_TERMINAL",
                                    "BROWSER_MOCKUP_3D",
                                    "FEATURE_SPOTLIGHT",
                                    "METRIC_COUNTER",
                                    "LOGO_REVEAL_CTA"
                                ),
                                description = "Visual layout preset"
                            ),
                            "accentTag" to Schema.string(description = "Short uppercase category tag"),
                            "codeSnippet" to Schema.string(description = "Optional code snippet", nullable = true),
                            "metricNumber" to Schema.string(description = "Optional metric figure like 50K+", nullable = true),
                            "metricLabel" to Schema.string(description = "Optional metric caption", nullable = true),
                            "badgeTags" to Schema.array(
                                items = Schema.string(),
                                description = "2-3 short highlight chips"
                            ),
                            "ctaButtonText" to Schema.string(description = "Optional CTA button label", nullable = true),
                            "ctaUrl" to Schema.string(description = "Optional CTA URL", nullable = true)
                        ),
                        optionalProperties = listOf(
                            "codeSnippet",
                            "metricNumber",
                            "metricLabel",
                            "ctaButtonText",
                            "ctaUrl"
                        )
                    ),
                    description = "Ordered list of promotional video scenes"
                )
            )
        )
    }

    private val viralHooksSchema by lazy {
        Schema.obj(
            properties = mapOf(
                "hooks" to Schema.array(
                    items = Schema.obj(
                        properties = mapOf(
                            "headline" to Schema.string(description = "Bold 3-6 word on-screen hook headline"),
                            "voiceoverLine" to Schema.string(description = "Scroll-stopping opening spoken line (10-18 words)"),
                            "angleTag" to Schema.string(description = "Short 1-2 word strategy tag like PAIN POINT or CURIOSITY"),
                            "emotionalPreset" to Schema.enumeration(
                                values = listOf("RAGE", "WHISPER", "CONFIDENT", "WARM", "DRAMATIC"),
                                description = "Best vocal delivery preset for this hook"
                            )
                        )
                    ),
                    description = "Exactly 3 distinct high-converting opening hooks"
                )
            )
        )
    }

    private val brandSystemInstruction: Content by lazy {
        content {
            text(
                "You are an expert brand designer and technical marketer for developer tools and digital products. " +
                    "Analyze the provided repository URL, codebase metadata, or product description " +
                    "and extract a crisp, cohesive brand profile."
            )
        }
    }

    private val scriptSystemInstruction: Content by lazy {
        content {
            text(
                "You are an award-winning promotional video director producing high-converting " +
                    "launch storyboards. Match emotional presets (RAGE, WHISPER, CONFIDENT, WARM, DRAMATIC) " +
                    "and visual types to the narrative arc. Keep voiceovers natural, vivid, and rhythmic."
            )
        }
    }

    private val directorSystemInstruction: Content by lazy {
        content {
            text(
                "You are Gemini Director inside DevDirector Studio. You help creators craft " +
                    "high-converting promo videos: rewriting voiceovers with emotional presets " +
                    "(Rage, Whisper, Confident, Warm, Dramatic), tuning scene pacing, adapting 16:9 " +
                    "Landscape & 9:16 Portrait layouts, and recommending transitions and voice actors " +
                    "(Matilda, Rachel, Daniel, Josh, Adam). Keep responses concise, actionable, and punchy."
            )
        }
    }

    private fun createStructuredModel(
        modelName: String,
        level: ThinkingLevel,
        schema: Schema,
        temperatureValue: Float,
        maxTokens: Int,
        instruction: Content
    ): GenerativeModel = Firebase.ai.generativeModel(
        modelName = modelName,
        generationConfig = generationConfig {
            temperature = temperatureValue
            responseMimeType = "application/json"
            responseSchema = schema
            maxOutputTokens = maxTokens
            thinkingConfig = thinkingConfig {
                thinkingLevel = level
            }
        },
        systemInstruction = instruction
    )

    private fun createTextModel(
        modelName: String,
        level: ThinkingLevel,
        temperatureValue: Float,
        instruction: Content
    ): GenerativeModel = Firebase.ai.generativeModel(
        modelName = modelName,
        generationConfig = generationConfig {
            temperature = temperatureValue
            thinkingConfig = thinkingConfig {
                thinkingLevel = level
            }
        },
        systemInstruction = instruction
    )

    private val primaryBrandModel by lazy {
        createStructuredModel(PRIMARY_MODEL, ThinkingLevel.LOW, brandSchema, 0.3f, 4096, brandSystemInstruction)
    }
    private val fallbackBrandModel by lazy {
        createStructuredModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, brandSchema, 0.3f, 4096, brandSystemInstruction)
    }

    private val primaryScriptModel by lazy {
        createStructuredModel(PRIMARY_MODEL, ThinkingLevel.LOW, scriptSchema, 0.45f, 8192, scriptSystemInstruction)
    }
    private val fallbackScriptModel by lazy {
        createStructuredModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, scriptSchema, 0.45f, 8192, scriptSystemInstruction)
    }

    private val primaryHooksModel by lazy {
        createStructuredModel(PRIMARY_MODEL, ThinkingLevel.LOW, viralHooksSchema, 0.65f, 4096, scriptSystemInstruction)
    }
    private val fallbackHooksModel by lazy {
        createStructuredModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, viralHooksSchema, 0.65f, 4096, scriptSystemInstruction)
    }

    private val primaryDirectorModel by lazy {
        createTextModel(PRIMARY_MODEL, ThinkingLevel.LOW, 0.7f, directorSystemInstruction)
    }
    private val fallbackDirectorModel by lazy {
        createTextModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, 0.7f, directorSystemInstruction)
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model ($PRIMARY_MODEL) timed out after ${PRIMARY_TIMEOUT_MS}ms; failing over to $FALLBACK_MODEL", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model ($PRIMARY_MODEL) hit transient error; failing over to $FALLBACK_MODEL", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    private suspend fun streamToString(model: GenerativeModel, prompt: String): String {
        val buffer = StringBuilder()
        model.generateContentStream(prompt).collect { chunk ->
            val delta = chunk.text
            if (!delta.isNullOrEmpty()) {
                buffer.append(delta)
            }
        }
        return buffer.toString()
    }

    /**
     * Phase 1: Brand Discovery from codebase info or repository URL using Gemini structured output.
     */
    suspend fun discoverBrand(repoInput: String): Result<BrandProfile> = withContext(Dispatchers.IO) {
        try {
            val jsonString = runWithFallback(primaryBrandModel, fallbackBrandModel) { model ->
                streamToString(model, "Analyze this repository / codebase info:\n$repoInput")
            }
            if (jsonString.isBlank()) {
                return@withContext Result.failure(IllegalStateException("Gemini returned an empty brand profile."))
            }

            val brandJson = JSONObject(jsonString)
            val techStackList = buildList {
                val arr = brandJson.optJSONArray("techStack")
                if (arr != null) {
                    for (i in 0 until arr.length()) {
                        val item = arr.optString(i).trim()
                        if (item.isNotEmpty()) add(item)
                    }
                }
            }
            val featuresList = buildList {
                val arr = brandJson.optJSONArray("keyFeatures")
                if (arr != null) {
                    for (i in 0 until arr.length()) {
                        val item = arr.optString(i).trim()
                        if (item.isNotEmpty()) add(item)
                    }
                }
            }

            Result.success(
                BrandProfile(
                    name = brandJson.optString("name", "My Product"),
                    tagline = brandJson.optString("tagline", "Built for high performance"),
                    description = brandJson.optString("description", "A modern tool for builders."),
                    logoIcon = "code",
                    primaryColorHex = brandJson.optString("primaryColorHex", "#6366F1"),
                    secondaryColorHex = brandJson.optString("secondaryColorHex", "#8B5CF6"),
                    accentColorHex = brandJson.optString("accentColorHex", "#F59E0B"),
                    techStack = techStackList.ifEmpty { listOf("Kotlin", "Jetpack Compose") },
                    keyFeatures = featuresList.ifEmpty { listOf("Fast setup", "Modern UI", "Cloud scale") },
                    targetAudience = brandJson.optString("targetAudience", "Developers & creators"),
                    repoPathOrUrl = repoInput.take(120)
                )
            )
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Brand discovery timed out", e)
            Result.failure(Exception("Brand discovery timed out. Please try again.", e))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Firebase AI brand discovery failed", e)
            Result.failure(e)
        }
    }

    /**
     * Phase 2 & 3: Generate Scene Script based on Narrative Template & Target Duration.
     */
    suspend fun generatePromoScript(
        brand: BrandProfile,
        template: NarrativeTemplate,
        durationSeconds: Int
    ): Result<List<PromoScene>> = generateCustomPromoScript(
        brand = brand,
        topicPrompt = "",
        template = template,
        vibe = ScriptVibePreset.HIGH_ENERGY_LAUNCH,
        durationSeconds = durationSeconds
    )

    /**
     * Enhanced Script Generator: Crafts a custom scene-by-scene promo storyboard from a user's
     * topic pitch, narrative arc, tone vibe, and target duration using `gemini-4-hydrogen`
     * with automatic `gemini-3.5-flash-lite` failover.
     */
    suspend fun generateCustomPromoScript(
        brand: BrandProfile,
        topicPrompt: String,
        template: NarrativeTemplate,
        vibe: ScriptVibePreset,
        durationSeconds: Int
    ): Result<List<PromoScene>> = withContext(Dispatchers.IO) {
        try {
            val sceneCount = when {
                durationSeconds <= 20 -> 3
                durationSeconds <= 35 -> 4
                durationSeconds <= 50 -> 5
                else -> 6
            }
            val customBriefLine = if (topicPrompt.isNotBlank()) {
                "Custom Video Topic / Focus: ${topicPrompt.trim()}"
            } else {
                "Focus on showcasing the flagship value proposition of ${brand.name}."
            }
            val prompt = """
                Generate a complete $durationSeconds-second promo video storyboard with exactly $sceneCount scenes.
                $customBriefLine
                Narrative Template: ${template.title} (${template.arc})
                Creative Vibe: ${vibe.label} — ${vibe.promptGuidance}
                Brand Name: ${brand.name}
                Tagline: ${brand.tagline}
                Description: ${brand.description}
                Key Features: ${brand.keyFeatures.joinToString(", ")}
                Tech Stack: ${brand.techStack.joinToString(", ")}
                Target Audience: ${brand.targetAudience}
                Make each voiceover crisp, rhythmic, and ready to be read aloud by a studio narrator.
            """.trimIndent()

            val jsonString = runWithFallback(primaryScriptModel, fallbackScriptModel) { model ->
                streamToString(model, prompt)
            }
            if (jsonString.isBlank()) {
                return@withContext Result.failure(IllegalStateException("Gemini returned an empty script."))
            }

            val resultScenes = parseScenesFromJson(jsonString)
            if (resultScenes.isEmpty()) {
                Result.failure(IllegalStateException("Gemini generated zero scenes."))
            } else {
                Result.success(resultScenes)
            }
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Script generation timed out", e)
            Result.failure(Exception("Script generation timed out. Please try again.", e))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Firebase AI script generation failed", e)
            Result.failure(e)
        }
    }

    /**
     * Generates 3 scroll-stopping viral opening hook suggestions via structured JSON.
     */
    suspend fun generateViralHookSuggestions(
        brand: BrandProfile,
        topicPrompt: String,
        vibe: ScriptVibePreset
    ): Result<List<ViralHookSuggestion>> = withContext(Dispatchers.IO) {
        try {
            val focus = topicPrompt.trim().ifBlank { "${brand.name}: ${brand.tagline}" }
            val prompt = """
                Generate 3 distinct, scroll-stopping opening video hooks for:
                Product / Topic: $focus
                Target Audience: ${brand.targetAudience}
                Key Features: ${brand.keyFeatures.joinToString(", ")}
                Style / Vibe: ${vibe.label} (${vibe.promptGuidance})
                Each hook must use a different psychological angle (e.g., Pain Point, Pattern Interrupt, Bold Proof).
            """.trimIndent()

            val jsonString = runWithFallback(primaryHooksModel, fallbackHooksModel) { model ->
                streamToString(model, prompt)
            }
            if (jsonString.isBlank()) {
                return@withContext Result.failure(IllegalStateException("Gemini returned empty hook suggestions."))
            }

            val hooks = parseHooksFromJson(jsonString)
            if (hooks.isEmpty()) {
                Result.failure(IllegalStateException("No hooks were returned."))
            } else {
                Result.success(hooks)
            }
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Viral hook generation timed out", e)
            Result.failure(Exception("Hook generation timed out. Please try again.", e))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Viral hook generation failed", e)
            Result.failure(e)
        }
    }

    /**
     * Rewrites a single scene's voiceover line in a chosen creative style using Gemini AI.
     */
    suspend fun rewriteSceneVoiceover(
        brandName: String,
        sceneTitle: String,
        currentVoiceover: String,
        style: VoiceoverRewriteStyle
    ): Result<String> = withContext(Dispatchers.IO) {
        try {
            val prompt = """
                Rewrite this single promo video voiceover line for "$brandName" (Scene: "$sceneTitle").
                Original line: "$currentVoiceover"
                Goal: ${style.instruction}
                Return ONLY the rewritten spoken voiceover line with no quotes, labels, or explanations.
            """.trimIndent()

            val text = runWithFallback(primaryDirectorModel, fallbackDirectorModel) { model ->
                streamToString(model, prompt)
            }.trim().removeSurrounding("\"")

            if (text.isBlank()) {
                Result.failure(IllegalStateException("Gemini returned an empty rewrite."))
            } else {
                Result.success(text)
            }
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Voiceover rewrite timed out", e)
            Result.failure(Exception("Rewrite timed out. Please try again.", e))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Voiceover rewrite failed", e)
            Result.failure(e)
        }
    }

    /**
     * AI Director streaming multi-turn chat via Firebase AI Logic with automatic failover.
     */
    fun chatWithDirectorStream(
        history: List<Pair<String, String>>,
        userMessage: String,
        currentProject: BrandProfile
    ): Flow<String> = flow {
        val chatHistory = buildList {
            add(
                content("user") {
                    text(
                        "Current project context — Name: ${currentProject.name}, " +
                            "Tagline: ${currentProject.tagline}, " +
                            "Features: ${currentProject.keyFeatures.joinToString("; ")}, " +
                            "Stack: ${currentProject.techStack.joinToString(", ")}."
                    )
                }
            )
            add(
                content("model") {
                    text("Got it — ready to direct the promo video for ${currentProject.name}.")
                }
            )
            history.forEach { (role, msg) ->
                val normalizedRole = if (role == "user") "user" else "model"
                add(content(normalizedRole) { text(msg) })
            }
        }

        val finalReply = runWithFallback(primaryDirectorModel, fallbackDirectorModel) { model ->
            val chat = model.startChat(history = chatHistory)
            val accumulated = StringBuilder()
            chat.sendMessageStream(userMessage).collect { chunk ->
                val delta = chunk.text.orEmpty()
                if (delta.isNotEmpty()) {
                    accumulated.append(delta)
                    emit(accumulated.toString())
                }
            }
            accumulated.toString()
        }
        if (finalReply.isBlank()) {
            throw IllegalStateException("Gemini returned an empty response.")
        }
    }.flowOn(Dispatchers.IO)

    /**
     * Unary Director Chat helper delegating to Firebase AI Logic.
     */
    suspend fun chatWithDirector(
        history: List<Pair<String, String>>,
        userMessage: String,
        currentProject: BrandProfile
    ): Result<String> = withContext(Dispatchers.IO) {
        try {
            var finalReply = ""
            chatWithDirectorStream(history, userMessage, currentProject).collect { accumulated ->
                finalReply = accumulated
            }
            if (finalReply.isBlank()) {
                Result.failure(IllegalStateException("Gemini returned an empty response."))
            } else {
                Result.success(finalReply)
            }
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Director chat timed out", e)
            Result.failure(Exception("Director response timed out. Please try again.", e))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Firebase AI director chat failed", e)
            Result.failure(e)
        }
    }

    /**
     * Generates a detailed motion-direction shot prompt via Gemini 4 Hydrogen (with Flash-Lite failover).
     */
    suspend fun generateVeoShotDirection(
        prompt: String,
        format: AspectRatioFormat
    ): Result<String> = withContext(Dispatchers.IO) {
        try {
            val aspectString = if (format == AspectRatioFormat.LANDSCAPE_16_9) "16:9" else "9:16"
            val text = runWithFallback(primaryDirectorModel, fallbackDirectorModel) { model ->
                streamToString(
                    model,
                    "Write a concise 1-sentence cinematic camera & motion directive ($aspectString) for: $prompt"
                )
            }
            if (text.isBlank()) {
                Result.failure(IllegalStateException("Gemini returned an empty motion directive."))
            } else {
                Result.success(text.trim())
            }
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Motion directive generation timed out", e)
            Result.failure(Exception("Motion directive timed out.", e))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Firebase AI motion directive failed", e)
            Result.failure(e)
        }
    }

    internal fun parseScenesFromJson(jsonString: String): List<PromoScene> {
        val scriptObj = JSONObject(jsonString)
        val scenesArray = scriptObj.getJSONArray("scenes")
        return buildList {
            for (i in 0 until scenesArray.length()) {
                val sc = scenesArray.getJSONObject(i)
                val badges = buildList {
                    val bArr = sc.optJSONArray("badgeTags")
                    if (bArr != null) {
                        for (j in 0 until bArr.length()) {
                            val tag = bArr.optString(j).trim()
                            if (tag.isNotEmpty()) add(tag)
                        }
                    }
                }
                val emotionRaw = sc.optString("emotionalPreset", "CONFIDENT")
                val visualRaw = sc.optString("visualType", "BROWSER_MOCKUP_3D")

                add(
                    PromoScene(
                        id = UUID.randomUUID().toString(),
                        orderIndex = i,
                        title = sc.optString("title", "Scene ${i + 1}"),
                        subtitle = sc.optString("subtitle", ""),
                        voiceover = sc.optString("voiceover", ""),
                        emotionalPreset = enumValues<EmotionalPreset>()
                            .firstOrNull { it.name == emotionRaw } ?: EmotionalPreset.CONFIDENT,
                        durationSeconds = sc.optDouble("durationSeconds", 3.5).toFloat().coerceIn(2.0f, 8.0f),
                        visualType = enumValues<SceneVisualType>()
                            .firstOrNull { it.name == visualRaw } ?: SceneVisualType.BROWSER_MOCKUP_3D,
                        accentTag = sc.optString("accentTag", "FEATURE"),
                        codeSnippet = sc.optString("codeSnippet", "").takeIf { it.isNotBlank() && it != "null" },
                        metricNumber = sc.optString("metricNumber", "").takeIf { it.isNotBlank() && it != "null" },
                        metricLabel = sc.optString("metricLabel", "").takeIf { it.isNotBlank() && it != "null" },
                        badgeTags = badges,
                        ctaButtonText = sc.optString("ctaButtonText", "").takeIf { it.isNotBlank() && it != "null" },
                        ctaUrl = sc.optString("ctaUrl", "").takeIf { it.isNotBlank() && it != "null" }
                    )
                )
            }
        }
    }

    internal fun parseHooksFromJson(jsonString: String): List<ViralHookSuggestion> {
        val root = JSONObject(jsonString)
        val arr = root.optJSONArray("hooks") ?: return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val headline = obj.optString("headline").trim()
                val vo = obj.optString("voiceoverLine").trim()
                if (headline.isBlank() || vo.isBlank()) continue
                val angle = obj.optString("angleTag", "HOOK").trim().uppercase()
                val emotionRaw = obj.optString("emotionalPreset", "RAGE")
                val emotion = enumValues<EmotionalPreset>()
                    .firstOrNull { it.name == emotionRaw } ?: EmotionalPreset.RAGE
                add(
                    ViralHookSuggestion(
                        headline = headline,
                        voiceoverLine = vo,
                        angleTag = angle,
                        emotionalPreset = emotion
                    )
                )
            }
        }
    }
}
