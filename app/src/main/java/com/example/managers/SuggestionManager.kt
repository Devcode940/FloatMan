package com.example.managers

import com.example.database.HistoryDao
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

class SuggestionManager(
    private val historyDao: HistoryDao
) {
    private val client = OkHttpClient.Builder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(5, TimeUnit.SECONDS)
        .build()

    suspend fun getSuggestions(query: String): List<String> = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        if (trimmed.length < 2) return@withContext emptyList<String>()

        val results = mutableListOf<String>()

        // 1. Fetch from Local History
        try {
            val historyMatches = historyDao.getHistoryByUrlOrTitle(trimmed)
            for (match in historyMatches) {
                // Return titles or URLs
                val display = match.title.ifEmpty { match.url }
                if (!results.contains(display)) {
                    results.add(display)
                }
            }
        } catch (e: Exception) {
            // Log or ignore
        }

        // 2. Fetch from Google Autocomplete API
        try {
            val encodedQuery = URLEncoder.encode(trimmed, "UTF-8")
            val url = "https://suggestqueries.google.com/complete/search?client=firefox&q=$encodedQuery"
            val request = Request.Builder().url(url).build()
            
            client.newCall(request).execute().use { response ->
                if (response.isSuccessful) {
                    val body = response.body?.string() ?: ""
                    val rootArray = JSONArray(body)
                    if (rootArray.length() >= 2) {
                        val suggestionsArray = rootArray.optJSONArray(1)
                        if (suggestionsArray != null) {
                            for (i in 0 until suggestionsArray.length()) {
                                val s = suggestionsArray.optString(i, "")
                                if (s.isNotEmpty() && !results.contains(s)) {
                                    results.add(s)
                                }
                                if (results.size >= 8) break
                            }
                        }
                    }
                }
            }
        } catch (e: Exception) {
            // Ignore offline/timeout issues for external completions
        }

        // Return up to 8 items total
        return@withContext results.take(8)
    }
}
