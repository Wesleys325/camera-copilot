package com.cameracopilot.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL

data class BarberStep(
    val stepNumber: Int,
    val zone: String,
    val guardSize: String,
    val lever: String,
    val action: String
)

data class BarberCoachResult(
    val summary: String,
    val critique: String,
    val steps: List<BarberStep>,
    val error: String? = null
)

data class StylePreviewResult(
    val previewBitmap: Bitmap? = null,
    val note: String = "",
    val error: String? = null
)

object GeminiCoPilotClient {
    private const val PREFS_NAME = "camera_copilot_ai_prefs"
    private const val KEY_API_KEY = "gemini_api_key"

    fun saveApiKey(context: Context, key: String) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_API_KEY, key.trim())
            .apply()
    }

    fun getApiKey(context: Context): String {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_API_KEY, "") ?: ""
    }

    private fun buildEndpoint(apiKey: String, model: String): String {
        val trimmed = apiKey.trim()
        return if (trimmed.startsWith("AQ.")) {
            "https://aiplatform.googleapis.com/v1/publishers/google/models/$model:generateContent?key=$trimmed"
        } else {
            "https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent?key=$trimmed"
        }
    }

    private fun bitmapToBase64Jpeg(bitmap: Bitmap, maxDim: Int = 1024): String {
        val scale = minOf(1f, maxDim.toFloat() / maxOf(bitmap.width, bitmap.height))
        val resized = if (scale < 1f) {
            Bitmap.createScaledBitmap(
                bitmap,
                (bitmap.width * scale).toInt().coerceAtLeast(1),
                (bitmap.height * scale).toInt().coerceAtLeast(1),
                true
            )
        } else {
            bitmap
        }
        val out = ByteArrayOutputStream()
        resized.compress(Bitmap.CompressFormat.JPEG, 85, out)
        return Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
    }

    private fun postJson(urlStr: String, body: JSONObject): Pair<Int, String> {
        val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 20000
            readTimeout = 60000
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=utf-8")
        }
        conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
        val code = conn.responseCode
        val stream = if (code in 200..299) conn.inputStream else conn.errorStream
        val text = stream?.bufferedReader()?.use { it.readText() } ?: ""
        conn.disconnect()
        return code to text
    }

    suspend fun critiqueAndCoach(
        context: Context,
        frame: Bitmap,
        targetStyle: String
    ): BarberCoachResult = withContext(Dispatchers.IO) {
        val apiKey = getApiKey(context)
        if (apiKey.isBlank()) {
            return@withContext BarberCoachResult(
                summary = "",
                critique = "",
                steps = emptyList(),
                error = "No API key set. Tap AI Key to paste your AQ... or AIza... key."
            )
        }

        val prompt = """
            You are a master barber and salon instructor coaching a beginner barber in real time.
            Look closely at the client's current hair/beard in this photo and the target style: "$targetStyle".
            Return STRICT JSON only (no markdown fences) with this exact schema:
            {
              "summary": "1-sentence game plan for this client's head shape and hair texture",
              "critique": "Direct, honest critique of the current cut, symmetry, weight lines, or starting state",
              "steps": [
                {
                  "stepNumber": 1,
                  "zone": "e.g. Left & Right Temples / Back Nape / Beard Cheek Line",
                  "guardSize": "e.g. #0.5 guard, #1 guard, #2 guard, Clipper-over-comb, or Trimmer",
                  "lever": "Closed / Half-open / Open / N/A",
                  "action": "Exact hand motion and height, e.g. C-scoop flick out 1.5 cm above the ear"
                }
              ]
            }
            Give 4 to 6 clear, actionable steps.
        """.trimIndent()

        val payload = JSONObject().apply {
            put("contents", JSONArray().put(
                JSONObject().apply {
                    put("role", "user")
                    put("parts", JSONArray().apply {
                        put(JSONObject().put("text", prompt))
                        put(JSONObject().put("inlineData", JSONObject().apply {
                            put("mimeType", "image/jpeg")
                            put("data", bitmapToBase64Jpeg(frame))
                        }))
                    })
                }
            ))
            put("generationConfig", JSONObject().apply {
                put("temperature", 0.3)
                put("responseMimeType", "application/json")
            })
        }

        try {
            val (code, resp) = postJson(buildEndpoint(apiKey, "gemini-3.8-flash"), payload)
            if (code !in 200..299) {
                return@withContext BarberCoachResult("", "", emptyList(), "API HTTP $code:${resp.take(220)}")
            }
            val root = JSONObject(resp)
            val rawText = root.getJSONArray("candidates")
                .getJSONObject(0)
                .getJSONObject("content")
                .getJSONArray("parts")
                .getJSONObject(0)
                .getString("text")
                .trim()
                .removePrefix("```json")
                .removePrefix("```")
                .removeSuffix("```")
                .trim()

            val parsed = JSONObject(rawText)
            val stepsJson = parsed.optJSONArray("steps") ?: JSONArray()
            val steps = buildList {
                for (i in 0 until stepsJson.length()) {
                    val o = stepsJson.getJSONObject(i)
                    add(
                        BarberStep(
                            stepNumber = o.optInt("stepNumber", i + 1),
                            zone = o.optString("zone", "General"),
                            guardSize = o.optString("guardSize", "Trimmer"),
                            lever = o.optString("lever", "Closed"),
                            action = o.optString("action", "")
                        )
                    )
                }
            }
            BarberCoachResult(
                summary = parsed.optString("summary", ""),
                critique = parsed.optString("critique", ""),
                steps = steps
            )
        } catch (e: Exception) {
            BarberCoachResult("", "", emptyList(), "Coach error: ${e.message}")
        }
    }

    suspend fun generateStylePreview(
        context: Context,
        frame: Bitmap,
        stylePrompt: String
    ): StylePreviewResult = withContext(Dispatchers.IO) {
        val apiKey = getApiKey(context)
        if (apiKey.isBlank()) {
            return@withContext StylePreviewResult(
                error = "No API key set. Tap AI Key to paste your AQ... or AIza... key."
            )
        }

        val instruction = """
            Edit this photo realistically to preview the following style on the exact same person:
            "$stylePrompt".
            Preserve the person's exact face identity, skin tone, lighting, and background.
            Only change the requested hair, beard, nails, or outfit naturally and photorealistically.
        """.trimIndent()

        val payload = JSONObject().apply {
            put("contents", JSONArray().put(
                JSONObject().apply {
                    put("role", "user")
                    put("parts", JSONArray().apply {
                        put(JSONObject().put("text", instruction))
                        put(JSONObject().put("inlineData", JSONObject().apply {
                            put("mimeType", "image/jpeg")
                            put("data", bitmapToBase64Jpeg(frame))
                        }))
                    })
                }
            ))
            put("generationConfig", JSONObject().apply {
                put("responseModalities", JSONArray().put("TEXT").put("IMAGE"))
            })
        }

        val models = listOf("gemini-3.1-flash-image", "gemini-3-pro-image", "gemini-2.5-flash-image")
        var lastError = "No image returned by model."

        for (model in models) {
            try {
                val (code, resp) = postJson(buildEndpoint(apiKey, model), payload)
                if (code !in 200..299) {
                    lastError = "[$model] HTTP $code: ${resp.take(200)}"
                    continue
                }
                val root = JSONObject(resp)
                val parts = root.getJSONArray("candidates")
                    .getJSONObject(0)
                    .getJSONObject("content")
                    .getJSONArray("parts")

                var note = ""
                var outBitmap: Bitmap? = null
                for (i in 0 until parts.length()) {
                    val part = parts.getJSONObject(i)
                    if (part.has("text")) {
                        note += part.optString("text", "")
                    }
                    val inline = part.optJSONObject("inlineData") ?: part.optJSONObject("inline_data")
                    if (inline != null && inline.has("data")) {
                        val bytes = Base64.decode(inline.getString("data"), Base64.DEFAULT)
                        outBitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                    }
                }
                if (outBitmap != null) {
                    return@withContext StylePreviewResult(previewBitmap = outBitmap, note = note.trim())
                }
                lastError = "[$model] Returned text only: ${note.take(160)}"
            } catch (e: Exception) {
                lastError = "[$model] ${e.message}"
            }
        }
        StylePreviewResult(error = lastError)
    }

    suspend fun generateLookbookGrid(
        context: Context,
        frame: Bitmap,
        faceShape: String,
        topFourLabels: List<String>
    ): StylePreviewResult = withContext(Dispatchers.IO) {
        val stylesList = topFourLabels.take(4).mapIndexed { i, label ->
            val tag = if (i == 0) " (BEST MATCH - add a small gold crown badge)" else ""
            "${i + 1}. $label$tag"
        }.joinToString("\n")

        val gridPrompt = """
            Create a clean, salon-grade 2x2 Hairstyle Analysis comparison grid of this EXACT same person (preserve their exact face identity, skin tone, and lighting in all 4 panels).
            Detected face shape: $faceShape.
            Render each panel with a neat bottom label bar showing the style name:
            $stylesList
            Make each haircut and beard transition photorealistic, sharp, and natural for their hair texture.
        """.trimIndent()

        generateStylePreview(context, frame, gridPrompt)
    }
}
