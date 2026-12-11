package com.example.service

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import android.util.Log
import com.example.BuildConfig
import com.example.data.model.GeneratedAnimatedVideo
import com.example.data.model.VideoAspectRatioOption
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * Real client for the Gemini Interactions API (`v1beta/interactions`) using `gemini-omni-1.2-flash`
 * to animate user-uploaded photos into 16:9 or 9:16 videos.
 */
class GeminiInteractionsVideoService(
    private val apiKeyProvider: () -> String = { BuildConfig.GEMINI_INTERACTIONS_API_KEY },
    private val httpClient: OkHttpClient = defaultHttpClient()
) {
    sealed interface ExtractedVideoOutput {
        data class InlineBase64(val data: String, val mimeType: String) : ExtractedVideoOutput
        data class RemoteUri(val uri: String, val mimeType: String) : ExtractedVideoOutput
    }

    suspend fun animatePhotoToVideo(
        context: Context,
        imageUri: Uri,
        prompt: String,
        aspectRatio: VideoAspectRatioOption,
        durationSeconds: Int = DEFAULT_DURATION_SECONDS,
        onProgress: (interactionId: String?, status: String, elapsedSeconds: Int) -> Unit = { _, _, _ -> }
    ): Result<GeneratedAnimatedVideo> = withContext(Dispatchers.IO) {
        try {
            val apiKey = apiKeyProvider().trim()
            if (!isApiKeyValid(apiKey)) {
                return@withContext Result.failure(
                    IllegalStateException(
                        "GEMINI_INTERACTIONS_API_KEY is not configured. Add your Gemini API key in the AI Studio Secrets panel to animate photos with $MODEL_ID."
                    )
                )
            }

            onProgress(null, "Encoding photo for $MODEL_ID…", 0)
            val (imageBase64, imageMimeType) = encodeImageUriToBase64(context, imageUri)

            val effectivePrompt = prompt.trim().ifBlank {
                "Animate this image with smooth cinematic camera motion, natural depth, and subtle studio lighting."
            }

            val payload = buildCreateInteractionPayload(
                prompt = effectivePrompt,
                imageBase64 = imageBase64,
                imageMimeType = imageMimeType,
                aspectRatio = aspectRatio,
                durationSeconds = durationSeconds
            )

            onProgress(null, "Submitting animation job (${aspectRatio.shortLabel})…", 1)
            val initialResponse = postInteraction(apiKey, payload)
            val interactionId = initialResponse.optString("id").ifBlank {
                initialResponse.optString("name").substringAfterLast('/')
            }
            var currentJson = initialResponse
            var status = currentJson.optString("status").lowercase()

            val startTimeMs = System.currentTimeMillis()
            var extracted = extractVideoOutput(currentJson)

            if (extracted == null && interactionId.isNotBlank() && status !in TERMINAL_FAILURE_STATUSES) {
                var pollAttempt = 0
                while (extracted == null && pollAttempt < MAX_POLL_ATTEMPTS) {
                    val elapsedSec = ((System.currentTimeMillis() - startTimeMs) / 1000L).toInt().coerceAtLeast(1)
                    val friendlyStatus = when (status) {
                        "in_progress", "running" -> "Rendering ${aspectRatio.shortLabel} video frames…"
                        "queued", "pending", "" -> "Queued on $MODEL_ID…"
                        "requires_action" -> "Waiting for interaction action…"
                        else -> "Status: $status…"
                    }
                    onProgress(interactionId, friendlyStatus, elapsedSec)

                    delay(POLL_INTERVAL_MS)
                    pollAttempt++

                    currentJson = fetchInteraction(apiKey, interactionId)
                    status = currentJson.optString("status").lowercase()
                    extracted = extractVideoOutput(currentJson)

                    if (status in TERMINAL_FAILURE_STATUSES) {
                        val apiErr = extractErrorMessage(currentJson)
                            ?: "Video generation ended with status '$status'."
                        return@withContext Result.failure(IOException(apiErr))
                    }
                    if (status == "completed" && extracted == null) {
                        break
                    }
                }
            } else if (status in TERMINAL_FAILURE_STATUSES) {
                val apiErr = extractErrorMessage(currentJson)
                    ?: "Video generation failed with status '$status'."
                return@withContext Result.failure(IOException(apiErr))
            }

            val resolvedOutput = extracted ?: return@withContext Result.failure(
                IOException(
                    if (status == "completed") {
                        "Interaction completed without returning a video output."
                    } else {
                        "Video generation timed out before completing. Please try again."
                    }
                )
            )

            val elapsedSec = ((System.currentTimeMillis() - startTimeMs) / 1000L).toInt().coerceAtLeast(1)
            onProgress(interactionId.ifBlank { null }, "Downloading animated MP4…", elapsedSec)

            val videoBytes = when (resolvedOutput) {
                is ExtractedVideoOutput.InlineBase64 -> {
                    Base64.decode(resolvedOutput.data, Base64.DEFAULT)
                }
                is ExtractedVideoOutput.RemoteUri -> {
                    downloadRemoteVideo(apiKey, resolvedOutput.uri)
                }
            }

            if (videoBytes.isEmpty()) {
                return@withContext Result.failure(IOException("Received empty video output from Gemini Interactions API."))
            }

            val videoDir = File(context.cacheDir, "animated_videos").apply { mkdirs() }
            val safeId = interactionId.replace(Regex("[^A-Za-z0-9_-]"), "").ifBlank { "clip" }.take(24)
            val outputFile = File(videoDir, "gemini_omni_${safeId}_${System.currentTimeMillis()}.mp4")
            outputFile.writeBytes(videoBytes)

            val mimeType = when (resolvedOutput) {
                is ExtractedVideoOutput.InlineBase64 -> resolvedOutput.mimeType
                is ExtractedVideoOutput.RemoteUri -> resolvedOutput.mimeType
            }

            Result.success(
                GeneratedAnimatedVideo(
                    interactionId = interactionId.ifBlank { safeId },
                    localFilePath = outputFile.absolutePath,
                    aspectRatio = aspectRatio,
                    prompt = effectivePrompt,
                    mimeType = mimeType
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Image-to-video generation failed", e)
            Result.failure(e)
        }
    }

    private fun postInteraction(apiKey: String, payload: JSONObject): JSONObject {
        val body = payload.toString().toRequestBody(JSON_MEDIA_TYPE)
        val request = Request.Builder()
            .url(INTERACTIONS_ENDPOINT)
            .addHeader("x-goog-api-key", apiKey)
            .addHeader("Content-Type", "application/json")
            .post(body)
            .build()

        httpClient.newCall(request).execute().use { response ->
            val raw = response.body?.string().orEmpty()
            val parsed = runCatching { JSONObject(raw) }.getOrNull()
            if (!response.isSuccessful) {
                val detail = extractErrorMessage(parsed) ?: raw.take(300).ifBlank { "HTTP ${response.code}" }
                throw IOException("Gemini Interactions API error (${response.code}): $detail")
            }
            return parsed ?: throw IOException("Invalid JSON response from Gemini Interactions API.")
        }
    }

    private fun fetchInteraction(apiKey: String, interactionId: String): JSONObject {
        val request = Request.Builder()
            .url("$INTERACTIONS_ENDPOINT/$interactionId")
            .addHeader("x-goog-api-key", apiKey)
            .get()
            .build()

        httpClient.newCall(request).execute().use { response ->
            val raw = response.body?.string().orEmpty()
            val parsed = runCatching { JSONObject(raw) }.getOrNull()
            if (!response.isSuccessful) {
                val detail = extractErrorMessage(parsed) ?: raw.take(300).ifBlank { "HTTP ${response.code}" }
                throw IOException("Polling error (${response.code}): $detail")
            }
            return parsed ?: throw IOException("Invalid JSON response while polling interaction.")
        }
    }

    private fun downloadRemoteVideo(apiKey: String, uri: String): ByteArray {
        val requestBuilder = Request.Builder().url(uri).get()
        if (uri.contains("generativelanguage.googleapis.com")) {
            requestBuilder.addHeader("x-goog-api-key", apiKey)
        }
        httpClient.newCall(requestBuilder.build()).execute().use { response ->
            if (!response.isSuccessful) {
                throw IOException("Failed to download generated video (HTTP ${response.code}).")
            }
            return response.body?.bytes() ?: ByteArray(0)
        }
    }

    private fun encodeImageUriToBase64(context: Context, uri: Uri): Pair<String, String> {
        val resolver = context.contentResolver
        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, boundsOpts)
        } ?: throw IOException("Unable to open selected photo.")

        val maxSide = maxOf(boundsOpts.outWidth, boundsOpts.outHeight).coerceAtLeast(1)
        var sampleSize = 1
        while (maxSide / sampleSize > MAX_IMAGE_DIMENSION_PX) {
            sampleSize *= 2
        }

        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        val decoded = resolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, decodeOpts)
        } ?: throw IOException("Failed to decode selected photo.")

        val scaledBitmap = scaleBitmapIfNeeded(decoded, MAX_IMAGE_DIMENSION_PX)
        val output = ByteArrayOutputStream()
        try {
            scaledBitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, output)
        } finally {
            if (scaledBitmap !== decoded) {
                scaledBitmap.recycle()
            }
            decoded.recycle()
        }

        val base64 = Base64.encodeToString(output.toByteArray(), Base64.NO_WRAP)
        return base64 to "image/jpeg"
    }

    private fun scaleBitmapIfNeeded(bitmap: Bitmap, maxDimension: Int): Bitmap {
        val width = bitmap.width
        val height = bitmap.height
        if (width <= maxDimension && height <= maxDimension) return bitmap
        val ratio = maxDimension.toFloat() / maxOf(width, height).toFloat()
        val targetW = (width * ratio).toInt().coerceAtLeast(1)
        val targetH = (height * ratio).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, targetW, targetH, true)
    }

    companion object {
        private const val TAG = "GeminiInteractionsVideo"
        const val MODEL_ID = "gemini-omni-1.2-flash"
        const val INTERACTIONS_ENDPOINT = "https://generativelanguage.googleapis.com/v1beta/interactions"
        private const val DEFAULT_DURATION_SECONDS = 5
        private const val MAX_IMAGE_DIMENSION_PX = 1280
        private const val JPEG_QUALITY = 85
        private const val POLL_INTERVAL_MS = 4_000L
        private const val MAX_POLL_ATTEMPTS = 60
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
        private val TERMINAL_FAILURE_STATUSES = setOf("failed", "cancelled", "canceled", "incomplete", "error")

        fun defaultHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(90, TimeUnit.SECONDS)
            .writeTimeout(90, TimeUnit.SECONDS)
            .build()

        fun isApiKeyValid(key: String?): Boolean {
            if (key.isNullOrBlank()) return false
            val trimmed = key.trim()
            if (trimmed.startsWith("MY_") || trimmed.startsWith("YOUR_") || trimmed.equals("PLACEHOLDER", ignoreCase = true)) {
                return false
            }
            return trimmed.length >= 10
        }

        fun buildCreateInteractionPayload(
            prompt: String,
            imageBase64: String,
            imageMimeType: String,
            aspectRatio: VideoAspectRatioOption,
            durationSeconds: Int = DEFAULT_DURATION_SECONDS
        ): JSONObject {
            val inputArray = JSONArray().apply {
                put(
                    JSONObject().apply {
                        put("type", "text")
                        put("text", prompt)
                    }
                )
                put(
                    JSONObject().apply {
                        put("type", "image")
                        put("data", imageBase64)
                        put("mime_type", imageMimeType)
                    }
                )
            }

            val videoConfig = JSONObject().apply {
                put("aspect_ratio", aspectRatio.apiValue)
                put("duration_seconds", durationSeconds.coerceIn(3, 15))
            }

            val generationConfig = JSONObject().apply {
                put("video_config", videoConfig)
            }

            val responseModalities = JSONArray().apply {
                put("video")
            }

            return JSONObject().apply {
                put("model", MODEL_ID)
                put("input", inputArray)
                put("background", true)
                put("response_modalities", responseModalities)
                put("generation_config", generationConfig)
            }
        }

        fun extractVideoOutput(responseJson: JSONObject): ExtractedVideoOutput? {
            // 1. Check direct `output_video` field if present
            responseJson.optJSONObject("output_video")?.let { obj ->
                parseVideoObject(obj)?.let { return it }
            }

            // 2. Check standard Interactions API `outputs` array
            extractFromArray(responseJson.optJSONArray("outputs"))?.let { return it }

            // 3. Check nested `result.outputs` or `output` object
            responseJson.optJSONObject("result")?.let { res ->
                extractFromArray(res.optJSONArray("outputs"))?.let { return it }
            }
            responseJson.optJSONObject("output")?.let { out ->
                parseVideoObject(out)?.let { return it }
                extractFromArray(out.optJSONArray("parts"))?.let { return it }
            }

            return null
        }

        private fun extractFromArray(array: JSONArray?): ExtractedVideoOutput? {
            if (array == null) return null
            for (i in 0 until array.length()) {
                val item = array.optJSONObject(i) ?: continue
                parseVideoObject(item)?.let { return it }
                item.optJSONObject("video")?.let { nested ->
                    parseVideoObject(nested)?.let { return it }
                }
            }
            return null
        }

        private fun parseVideoObject(obj: JSONObject): ExtractedVideoOutput? {
            val type = obj.optString("type").lowercase()
            val mimeType = obj.optString("mime_type").ifBlank { obj.optString("mimeType") }
            val isVideo = type == "video" || mimeType.startsWith("video/", ignoreCase = true)

            val data = obj.optString("data")
            if (data.isNotBlank() && (isVideo || obj.has("duration_seconds"))) {
                return ExtractedVideoOutput.InlineBase64(
                    data = data,
                    mimeType = mimeType.ifBlank { "video/mp4" }
                )
            }

            val uri = obj.optString("uri")
                .ifBlank { obj.optString("file_uri") }
                .ifBlank { obj.optString("url") }
            if (uri.isNotBlank() && (isVideo || uri.endsWith(".mp4", ignoreCase = true))) {
                return ExtractedVideoOutput.RemoteUri(
                    uri = uri,
                    mimeType = mimeType.ifBlank { "video/mp4" }
                )
            }
            return null
        }

        fun extractErrorMessage(responseJson: JSONObject?): String? {
            if (responseJson == null) return null
            responseJson.optJSONObject("error")?.let { errObj ->
                val msg = errObj.optString("message")
                if (msg.isNotBlank()) return msg
            }
            val directMsg = responseJson.optString("error")
            if (directMsg.isNotBlank() && !directMsg.startsWith("{")) return directMsg
            val failureReason = responseJson.optString("failure_reason")
            if (failureReason.isNotBlank()) return failureReason
            return null
        }
    }
}
