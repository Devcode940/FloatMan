package com.example.managers

import android.util.Log
import com.example.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

class AiSummarizer {
    private val client = OkHttpClient.Builder()
        .connectTimeout(60, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .build()

    suspend fun summarize(webPageText: String): String = withContext(Dispatchers.IO) {
        val apiKey = BuildConfig.GEMINI_API_KEY
        if (apiKey.isEmpty() || apiKey == "MY_GEMINI_API_KEY") {
            return@withContext "Error: Gemini API Key is missing or invalid. Please configure it in the Secrets panel."
        }

        // Limit the text to avoid context overload
        val truncatedText = if (webPageText.length > 5000) {
            webPageText.substring(0, 5000) + "..."
        } else {
            webPageText
        }

        val prompt = "Summarize the following webpage content inside a clean bulleted list structure:\n\n$truncatedText"

        val requestUrl = "https://generativelanguage.googleapis.com/v1beta/models/gemini-3.5-flash:generateContent?key=$apiKey"

        val jsonRequest = JSONObject().apply {
            put("contents", JSONArray().apply {
                put(JSONObject().apply {
                    put("parts", JSONArray().apply {
                        put(JSONObject().apply {
                            put("text", prompt)
                        })
                    })
                })
            })
        }

        val body = jsonRequest.toString().toRequestBody("application/json; charset=utf-8".toMediaType())
        val okRequest = Request.Builder()
            .url(requestUrl)
            .post(body)
            .build()

        try {
            client.newCall(okRequest).execute().use { response ->
                val responseBodyStr = response.body?.string() ?: ""
                if (!response.isSuccessful) {
                    val errMsg = JSONObject(responseBodyStr).optJSONObject("error")?.optString("message") ?: "API call failed with code ${response.code}"
                    return@withContext "API Error: $errMsg"
                }

                val jsonResponse = JSONObject(responseBodyStr)
                val candidates = jsonResponse.optJSONArray("candidates")
                val parts = candidates?.optJSONObject(0)
                    ?.optJSONObject("content")
                    ?.optJSONArray("parts")

                val generatedText = parts?.optJSONObject(0)?.optString("text")

                if (generatedText != null && generatedText.isNotEmpty()) {
                    generatedText
                } else {
                    "Error: Received empty explanation from Gemini."
                }
            }
        } catch (e: Exception) {
            Log.e("AiSummarizer", "Summarization failed", e)
            "Error summary failed: ${e.message}"
        }
    }
}
