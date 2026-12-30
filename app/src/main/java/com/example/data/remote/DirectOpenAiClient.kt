package com.example.data.remote

import com.example.data.model.DirectEndpointConfig
import com.example.data.model.OpenRouterModelItem
import com.example.data.model.OpenRouterPresets
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.util.concurrent.TimeUnit

class DirectOpenAiClient {

    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    sealed interface StreamOutcome {
        data class Success(val fullText: String) : StreamOutcome
        data class RateLimited(val message: String) : StreamOutcome
        data class Failure(val message: String) : StreamOutcome
    }

    suspend fun streamChatCompletion(
        config: DirectEndpointConfig,
        prompt: String,
        extraHeaders: Map<String, String> = emptyMap(),
        onPartialText: (String) -> Unit
    ): StreamOutcome = withContext(Dispatchers.IO) {
        val base = config.baseUrl.trim().trimEnd('/')
        val url = if (base.endsWith("/chat/completions")) base else "$base/chat/completions"

        val payload = JSONObject().apply {
            put("model", config.modelName.trim())
            put("stream", true)
            put(
                "messages",
                JSONArray().put(
                    JSONObject().apply {
                        put("role", "user")
                        put("content", prompt)
                    }
                )
            )
        }

        val reqBuilder = Request.Builder()
            .url(url)
            .addHeader("Authorization", "Bearer ${config.apiKey.trim()}")
            .addHeader("Content-Type", "application/json")
            .addHeader("Accept", "text/event-stream")
            .post(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))

        extraHeaders.forEach { (k, v) ->
            if (v.isNotBlank()) reqBuilder.addHeader(k, v)
        }

        try {
            client.newCall(reqBuilder.build()).execute().use { response ->
                if (response.code == 429) {
                    return@withContext StreamOutcome.RateLimited("Rate limit reached (HTTP 429).")
                }
                if (response.code == 402) {
                    return@withContext StreamOutcome.RateLimited("Insufficient API credits (HTTP 402).")
                }
                if (!response.isSuccessful) {
                    val detail = try {
                        val errText = response.body?.string().orEmpty()
                        if (errText.startsWith("{")) {
                            JSONObject(errText).optJSONObject("error")?.optString("message").orEmpty()
                        } else ""
                    } catch (_: Exception) {
                        ""
                    }
                    val suffix = if (detail.isNotBlank()) " — $detail" else ""
                    return@withContext StreamOutcome.Failure("HTTP ${response.code}: ${response.message}$suffix")
                }
                val body = response.body ?: return@withContext StreamOutcome.Failure("Empty response body.")
                val builder = StringBuilder()
                val reader = BufferedReader(InputStreamReader(body.byteStream(), Charsets.UTF_8))
                var line: String?
                var parsedAnyChunk = false
                while (reader.readLine().also { line = it } != null) {
                    val trimmed = line?.trim().orEmpty()
                    if (trimmed.isEmpty()) continue
                    if (trimmed.startsWith("data:")) {
                        val data = trimmed.removePrefix("data:").trim()
                        if (data == "[DONE]") break
                        try {
                            val json = JSONObject(data)
                            val choices = json.optJSONArray("choices")
                            if (choices != null && choices.length() > 0) {
                                val first = choices.getJSONObject(0)
                                val delta = first.optJSONObject("delta")
                                val contentChunk = delta?.optString("content", "")
                                    ?: first.optJSONObject("message")?.optString("content", "")
                                    ?: ""
                                if (contentChunk.isNotEmpty()) {
                                    parsedAnyChunk = true
                                    builder.append(contentChunk)
                                    onPartialText(builder.toString())
                                }
                            }
                        } catch (_: Exception) {
                            // Skip malformed SSE frames
                        }
                    } else if (!parsedAnyChunk && trimmed.startsWith("{")) {
                        try {
                            val json = JSONObject(trimmed)
                            val content = json.optJSONArray("choices")
                                ?.optJSONObject(0)
                                ?.optJSONObject("message")
                                ?.optString("content", "")
                                .orEmpty()
                            if (content.isNotEmpty()) {
                                builder.append(content)
                                onPartialText(builder.toString())
                                parsedAnyChunk = true
                            }
                        } catch (_: Exception) {
                            // ignore
                        }
                    }
                }
                if (builder.isEmpty()) {
                    StreamOutcome.Failure("No reply text returned from endpoint.")
                } else {
                    StreamOutcome.Success(builder.toString())
                }
            }
        } catch (e: Exception) {
            StreamOutcome.Failure(e.localizedMessage ?: "Network error contacting endpoint.")
        }
    }

    /**
     * Fetches the live OpenRouter model catalog and identifies $0 / free-tier models.
     */
    suspend fun fetchOpenRouterModels(apiKey: String? = null): Result<List<OpenRouterModelItem>> =
        withContext(Dispatchers.IO) {
            val reqBuilder = Request.Builder()
                .url(OpenRouterPresets.MODELS_URL)
                .addHeader("Accept", "application/json")
                .addHeader("HTTP-Referer", OpenRouterPresets.APP_REFERER)
                .addHeader("X-Title", OpenRouterPresets.APP_TITLE)
            if (!apiKey.isNullOrBlank()) {
                reqBuilder.addHeader("Authorization", "Bearer ${apiKey.trim()}")
            }
            try {
                client.newCall(reqBuilder.build()).execute().use { response ->
                    if (!response.isSuccessful) {
                        return@withContext Result.failure(
                            IllegalStateException("OpenRouter returned HTTP ${response.code}: ${response.message}")
                        )
                    }
                    val raw = response.body?.string().orEmpty()
                    val data = JSONObject(raw).optJSONArray("data") ?: JSONArray()
                    val items = ArrayList<OpenRouterModelItem>(data.length())
                    for (i in 0 until data.length()) {
                        val obj = data.optJSONObject(i) ?: continue
                        val id = obj.optString("id", "").trim()
                        if (id.isEmpty()) continue
                        val name = obj.optString("name", id).trim().ifBlank { id }
                        val contextLen = obj.optInt("context_length", 0)
                        val pricing = obj.optJSONObject("pricing")
                        val promptPriceRaw = pricing?.optString("prompt", "") ?: ""
                        val completionPriceRaw = pricing?.optString("completion", "") ?: ""
                        val promptDouble = promptPriceRaw.toDoubleOrNull()
                        val completionDouble = completionPriceRaw.toDoubleOrNull()
                        val isFree = id == "openrouter/free" ||
                            id.endsWith(":free") ||
                            (promptDouble == 0.0 && completionDouble == 0.0)
                        val priceLabel = when {
                            isFree -> "Free ($0)"
                            promptDouble != null && promptDouble > 0.0 -> {
                                val perMillion = promptDouble * 1_000_000.0
                                if (perMillion < 0.01) "<$0.01/M"
                                else String.format("$%.2f/M", perMillion)
                            }
                            promptDouble == -1.0 -> "Dynamic"
                            else -> "Paid"
                        }
                        items.add(
                            OpenRouterModelItem(
                                id = id,
                                name = name,
                                contextLength = contextLen,
                                freeTier = isFree,
                                promptPriceLabel = priceLabel
                            )
                        )
                    }
                    Result.success(items.sortedWith(compareByDescending<OpenRouterModelItem> { it.freeTier }.thenBy { it.name.lowercase() }))
                }
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    /**
     * Validates an OpenRouter API key via OpenRouter's authenticated key endpoint.
     */
    suspend fun testOpenRouterKey(apiKey: String): Result<String> = withContext(Dispatchers.IO) {
        val trimmed = apiKey.trim()
        if (trimmed.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException("Enter an OpenRouter API key first."))
        }
        val request = Request.Builder()
            .url("${OpenRouterPresets.BASE_URL}/auth/key")
            .addHeader("Authorization", "Bearer $trimmed")
            .addHeader("HTTP-Referer", OpenRouterPresets.APP_REFERER)
            .addHeader("X-Title", OpenRouterPresets.APP_TITLE)
            .get()
            .build()
        try {
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    return@withContext Result.failure(
                        IllegalStateException("Invalid key or auth error (HTTP ${response.code}).")
                    )
                }
                val raw = response.body?.string().orEmpty()
                val obj = try {
                    JSONObject(raw).optJSONObject("data")
                } catch (_: Exception) {
                    null
                }
                val label = obj?.optString("label", "").orEmpty().ifBlank { "Verified" }
                val isFreeTier = obj?.optBoolean("is_free_tier", false) ?: false
                val tierText = if (isFreeTier) "Free tier account" else "Credits enabled"
                Result.success("OpenRouter key OK ($label • $tierText)")
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
