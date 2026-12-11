package com.example

import com.example.data.model.AspectRatioFormat
import com.example.data.model.VideoAspectRatioOption
import com.example.service.GeminiInteractionsVideoService
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class GeminiInteractionsVideoServiceTest {

    @Test
    fun buildCreateInteractionPayload_setsModelAnd16x9LandscapeAspectRatio() {
        val payload = GeminiInteractionsVideoService.buildCreateInteractionPayload(
            prompt = "Cinematic dolly shot",
            imageBase64 = "ZmFrZV9pbWFnZQ==",
            imageMimeType = "image/jpeg",
            aspectRatio = VideoAspectRatioOption.LANDSCAPE_16_9,
            durationSeconds = 6
        )

        assertEquals("gemini-omni-1.2-flash", payload.getString("model"))
        assertTrue(payload.getBoolean("background"))

        val modalities = payload.getJSONArray("response_modalities")
        assertEquals(1, modalities.length())
        assertEquals("video", modalities.getString(0))

        val input = payload.getJSONArray("input")
        assertEquals(2, input.length())
        assertEquals("text", input.getJSONObject(0).getString("type"))
        assertEquals("Cinematic dolly shot", input.getJSONObject(0).getString("text"))
        assertEquals("image", input.getJSONObject(1).getString("type"))
        assertEquals("ZmFrZV9pbWFnZQ==", input.getJSONObject(1).getString("data"))
        assertEquals("image/jpeg", input.getJSONObject(1).getString("mime_type"))

        val videoConfig = payload.getJSONObject("generation_config").getJSONObject("video_config")
        assertEquals("16:9", videoConfig.getString("aspect_ratio"))
        assertEquals(6, videoConfig.getInt("duration_seconds"))
    }

    @Test
    fun buildCreateInteractionPayload_sets9x16PortraitAspectRatio() {
        val payload = GeminiInteractionsVideoService.buildCreateInteractionPayload(
            prompt = "Vertical product reveal",
            imageBase64 = "cG9ydHJhaXQ=",
            imageMimeType = "image/jpeg",
            aspectRatio = VideoAspectRatioOption.PORTRAIT_9_16
        )

        val videoConfig = payload.getJSONObject("generation_config").getJSONObject("video_config")
        assertEquals("9:16", videoConfig.getString("aspect_ratio"))
        assertEquals(AspectRatioFormat.PORTRAIT_9_16, VideoAspectRatioOption.PORTRAIT_9_16.toAspectRatioFormat())
    }

    @Test
    fun extractVideoOutput_parsesInlineBase64FromOutputsArray() {
        val response = JSONObject().apply {
            put("id", "int_12345")
            put("status", "completed")
            put(
                "outputs",
                JSONArray().apply {
                    put(
                        JSONObject().apply {
                            put("type", "video")
                            put("mime_type", "video/mp4")
                            put("data", "AAAAIGZ0eXBpc29t")
                        }
                    )
                }
            )
        }

        val extracted = GeminiInteractionsVideoService.extractVideoOutput(response)
        assertTrue(extracted is GeminiInteractionsVideoService.ExtractedVideoOutput.InlineBase64)
        val inline = extracted as GeminiInteractionsVideoService.ExtractedVideoOutput.InlineBase64
        assertEquals("AAAAIGZ0eXBpc29t", inline.data)
        assertEquals("video/mp4", inline.mimeType)
    }

    @Test
    fun extractVideoOutput_parsesRemoteUriFromOutputsArray() {
        val response = JSONObject().apply {
            put("id", "int_67890")
            put("status", "completed")
            put(
                "outputs",
                JSONArray().apply {
                    put(
                        JSONObject().apply {
                            put("type", "video")
                            put("mime_type", "video/mp4")
                            put("uri", "https://generativelanguage.googleapis.com/v1beta/files/abc123")
                        }
                    )
                }
            )
        }

        val extracted = GeminiInteractionsVideoService.extractVideoOutput(response)
        assertTrue(extracted is GeminiInteractionsVideoService.ExtractedVideoOutput.RemoteUri)
        val remote = extracted as GeminiInteractionsVideoService.ExtractedVideoOutput.RemoteUri
        assertEquals("https://generativelanguage.googleapis.com/v1beta/files/abc123", remote.uri)
    }

    @Test
    fun extractVideoOutput_returnsNullWhenOnlyTextOutputPresent() {
        val response = JSONObject().apply {
            put("status", "in_progress")
            put(
                "outputs",
                JSONArray().apply {
                    put(JSONObject().apply {
                        put("type", "text")
                        put("text", "Still rendering")
                    })
                }
            )
        }
        assertNull(GeminiInteractionsVideoService.extractVideoOutput(response))
    }

    @Test
    fun isApiKeyValid_rejectsPlaceholdersAndAcceptsRealKeys() {
        assertFalse(GeminiInteractionsVideoService.isApiKeyValid(null))
        assertFalse(GeminiInteractionsVideoService.isApiKeyValid(""))
        assertFalse(GeminiInteractionsVideoService.isApiKeyValid("MY_GEMINI_INTERACTIONS_API_KEY"))
        assertFalse(GeminiInteractionsVideoService.isApiKeyValid("YOUR_KEY_HERE"))
        assertTrue(GeminiInteractionsVideoService.isApiKeyValid("AIzaSyTestExampleKey1234567890"))
    }

    @Test
    fun extractErrorMessage_extractsNestedApiError() {
        val errorJson = JSONObject().apply {
            put("error", JSONObject().apply {
                put("code", 403)
                put("message", "API key not valid")
            })
        }
        val msg = GeminiInteractionsVideoService.extractErrorMessage(errorJson)
        assertNotNull(msg)
        assertEquals("API key not valid", msg)
    }
}
