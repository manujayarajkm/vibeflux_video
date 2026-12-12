package com.manujayaraj.vibeflux.feature.video.data.subtitle

import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.Locale
import java.util.concurrent.TimeUnit

class OnlineSubtitleRepository(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()
) {

    suspend fun searchSubtitles(rawQuery: String, language: String = "en"): Result<List<OnlineSubtitle>> = withContext(Dispatchers.IO) {
        val sanitized = SubtitleQuerySanitizer.sanitize(rawQuery)
        val queries = listOf(sanitized, rawQuery).distinct().filter { it.isNotBlank() }

        val allResults = mutableListOf<OnlineSubtitle>()

        for (query in queries) {
            // 1. Provider 1: Stremio OpenSubtitles v3 (Powered by Cinemeta catalog - Free, Open, 100% Reliability)
            val stremioResult = searchStremioOpenSubtitles(query, language)
            if (stremioResult.isSuccess && stremioResult.getOrNull()?.isNotEmpty() == true) {
                allResults.addAll(stremioResult.getOrNull().orEmpty())
            }

            // 2. Provider 2: SubDL Public Search
            if (allResults.isEmpty()) {
                val subdlResult = searchSubDL(query, language)
                if (subdlResult.isSuccess && subdlResult.getOrNull()?.isNotEmpty() == true) {
                    allResults.addAll(subdlResult.getOrNull().orEmpty())
                }
            }

            // 3. Provider 3: YTS Subtitles
            if (allResults.isEmpty()) {
                val ytsResult = searchYtsSubtitles(query, language)
                if (ytsResult.isSuccess && ytsResult.getOrNull()?.isNotEmpty() == true) {
                    allResults.addAll(ytsResult.getOrNull().orEmpty())
                }
            }

            // 4. Provider 4: OpenSubtitles REST API fallback
            if (allResults.isEmpty()) {
                val openSubResult = searchOpenSubtitlesRest(query, language)
                if (openSubResult.isSuccess && openSubResult.getOrNull()?.isNotEmpty() == true) {
                    allResults.addAll(openSubResult.getOrNull().orEmpty())
                }
            }

            if (allResults.isNotEmpty()) break
        }

        if (allResults.isNotEmpty()) {
            Result.success(allResults.distinctBy { it.downloadUrl })
        } else {
            Result.success(emptyList())
        }
    }

    /**
     * Provider 1: Stremio OpenSubtitles v3 via Cinemeta IMDB resolution
     * Fast, completely open, and requires no private API keys.
     */
    private fun searchStremioOpenSubtitles(query: String, language: String): Result<List<OnlineSubtitle>> {
        return try {
            // Step 1: Query Cinemeta for IMDB ID (movies & series)
            val movieSearchUrl = "https://v3-cinemeta.strem.io/catalog/movie/top/search=${Uri.encode(query)}.json"
            val metaRequest = Request.Builder()
                .url(movieSearchUrl)
                .addHeader("User-Agent", "Mozilla/5.0 (Android; Mobile)")
                .build()

            val imdbIds = mutableListOf<Pair<String, String>>() // (id, name)
            client.newCall(metaRequest).execute().use { response ->
                if (response.isSuccessful) {
                    val body = response.body?.string() ?: ""
                    val json = JSONObject(body)
                    val metas = json.optJSONArray("metas")
                    if (metas != null) {
                        for (i in 0 until minOf(metas.length(), 3)) {
                            val meta = metas.getJSONObject(i)
                            val id = meta.optString("id")
                            val name = meta.optString("name", query)
                            val year = meta.optString("year", "")
                            if (id.startsWith("tt")) {
                                imdbIds.add(Pair(id, "$name ($year)"))
                            }
                        }
                    }
                }
            }

            // If no movie found, try series search
            if (imdbIds.isEmpty()) {
                val seriesSearchUrl = "https://v3-cinemeta.strem.io/catalog/series/top/search=${Uri.encode(query)}.json"
                val seriesRequest = Request.Builder().url(seriesSearchUrl).build()
                client.newCall(seriesRequest).execute().use { response ->
                    if (response.isSuccessful) {
                        val body = response.body?.string() ?: ""
                        val json = JSONObject(body)
                        val metas = json.optJSONArray("metas")
                        if (metas != null && metas.length() > 0) {
                            val meta = metas.getJSONObject(0)
                            val id = meta.optString("id")
                            val name = meta.optString("name", query)
                            if (id.startsWith("tt")) {
                                imdbIds.add(Pair(id, name))
                            }
                        }
                    }
                }
            }

            if (imdbIds.isEmpty()) return Result.success(emptyList())

            val langCode3 = convertTo3LetterCode(language)
            val results = mutableListOf<OnlineSubtitle>()

            for ((imdbId, titleName) in imdbIds) {
                val subUrl = "https://opensubtitles-v3.strem.io/subtitles/movie/$imdbId.json"
                val subRequest = Request.Builder().url(subUrl).build()
                client.newCall(subRequest).execute().use { response ->
                    if (response.isSuccessful) {
                        val body = response.body?.string() ?: ""
                        val json = JSONObject(body)
                        val subtitlesArray = json.optJSONArray("subtitles") ?: return@use
                        for (i in 0 until subtitlesArray.length()) {
                            val subItem = subtitlesArray.getJSONObject(i)
                            val subLang = subItem.optString("lang", "eng")
                            val dlUrl = subItem.optString("url", "")
                            if (dlUrl.isBlank()) continue

                            if (subLang.equals(langCode3, ignoreCase = true) || subLang.equals(language, ignoreCase = true) || language == "all") {
                                val displayLang = Locale.forLanguageTag(language).getDisplayLanguage(Locale.ENGLISH).ifBlank { subLang.uppercase() }
                                results.add(
                                    OnlineSubtitle(
                                        id = "stremio_${imdbId}_$i",
                                        title = "$titleName - Subtitle ${i + 1}",
                                        language = displayLang,
                                        langCode = language,
                                        downloadUrl = dlUrl,
                                        provider = "OpenSubtitles",
                                        format = if (dlUrl.endsWith(".vtt")) "vtt" else "srt"
                                    )
                                )
                            }
                        }
                    }
                }
                if (results.isNotEmpty()) break
            }

            Result.success(results)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Provider 2: SubDL Public Search
     */
    private fun searchSubDL(query: String, language: String): Result<List<OnlineSubtitle>> {
        return try {
            val langParam = when (language.lowercase()) {
                "en" -> "english"
                "es" -> "spanish"
                "fr" -> "french"
                "hi" -> "hindi"
                "de" -> "german"
                "it" -> "italian"
                "pt" -> "portuguese"
                else -> language
            }
            val url = "https://api.subdl.com/api/v1/subtitles?film_name=${Uri.encode(query)}&languages=$langParam"
            val request = Request.Builder()
                .url(url)
                .addHeader("User-Agent", "Mozilla/5.0 (Android; Mobile; rv:120.0) Gecko/120.0 Firefox/120.0")
                .addHeader("Accept", "application/json")
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return Result.failure(Exception("SubDL HTTP ${response.code}"))

                val body = response.body?.string() ?: return Result.failure(Exception("Empty body"))
                val json = JSONObject(body)
                val subtitlesArray = json.optJSONArray("subtitles") ?: return Result.success(emptyList())

                val list = mutableListOf<OnlineSubtitle>()
                for (i in 0 until subtitlesArray.length()) {
                    val item = subtitlesArray.getJSONObject(i)
                    val relName = item.optString("release_name", item.optString("name", "Subtitle ${i + 1}"))
                    val rawUrl = item.optString("url", "")
                    if (rawUrl.isBlank()) continue

                    val dlUrl = if (rawUrl.startsWith("http")) rawUrl else "https://dl.subdl.com$rawUrl"
                    val lang = item.optString("lang", item.optString("language", language))
                    val hi = item.optBoolean("hi", item.optBoolean("hearing_impaired", false))

                    list.add(
                        OnlineSubtitle(
                            id = "subdl_${item.optString("id", i.toString())}",
                            title = relName,
                            language = lang.replaceFirstChar { it.uppercase() },
                            langCode = language,
                            downloadUrl = dlUrl,
                            provider = "SubDL",
                            hearingImpaired = hi,
                            format = "srt"
                        )
                    )
                }
                Result.success(list)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Provider 3: YTS Subtitles Search
     */
    private fun searchYtsSubtitles(query: String, language: String): Result<List<OnlineSubtitle>> {
        return try {
            val searchUrl = "https://yts-subs.com/ajax/search?q=${Uri.encode(query)}"
            val request = Request.Builder()
                .url(searchUrl)
                .addHeader("User-Agent", "Mozilla/5.0 (Android; Mobile)")
                .addHeader("Accept", "application/json")
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return Result.failure(Exception("YTS HTTP ${response.code}"))

                val body = response.body?.string() ?: return Result.failure(Exception("Empty YTS body"))
                val json = JSONObject(body)
                val data = json.optJSONObject("data") ?: return Result.success(emptyList())

                val list = mutableListOf<OnlineSubtitle>()
                val keys = data.keys()
                while (keys.hasNext()) {
                    val movieTitle = keys.next()
                    val subsArray = data.optJSONArray(movieTitle) ?: continue
                    for (i in 0 until subsArray.length()) {
                        val item = subsArray.getJSONObject(i)
                        val lang = item.optString("lang", "English")
                        val rawUrl = item.optString("url", "")
                        if (rawUrl.isBlank()) continue

                        val dlUrl = if (rawUrl.startsWith("http")) rawUrl else "https://yts-subs.com$rawUrl"
                        list.add(
                            OnlineSubtitle(
                                id = "yts_${item.optString("id", i.toString())}",
                                title = "$movieTitle (${item.optString("release", "HD")})",
                                language = lang,
                                langCode = language,
                                downloadUrl = dlUrl,
                                provider = "YTS-Subs",
                                hearingImpaired = item.optInt("hi", 0) == 1,
                                format = "srt"
                            )
                        )
                    }
                }
                Result.success(list)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Provider 4: OpenSubtitles REST API fallback
     */
    private fun searchOpenSubtitlesRest(query: String, language: String): Result<List<OnlineSubtitle>> {
        return try {
            val url = "https://api.opensubtitles.com/api/v1/subtitles?query=${Uri.encode(query)}&languages=$language"
            val request = Request.Builder()
                .url(url)
                .addHeader("User-Agent", "VibeFlux v1.0")
                .addHeader("Accept", "application/json")
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return Result.failure(Exception("OpenSubtitles HTTP ${response.code}"))

                val body = response.body?.string() ?: return Result.failure(Exception("Empty body"))
                val json = JSONObject(body)
                val data = json.optJSONArray("data") ?: return Result.success(emptyList())

                val results = mutableListOf<OnlineSubtitle>()
                for (i in 0 until data.length()) {
                    val item = data.getJSONObject(i)
                    val attributes = item.optJSONObject("attributes") ?: continue
                    val files = attributes.optJSONArray("files") ?: continue
                    
                    if (files.length() > 0) {
                        val file = files.getJSONObject(0)
                        val fileId = file.optString("file_id")
                        results.add(
                            OnlineSubtitle(
                                id = fileId,
                                title = attributes.optString("release", attributes.optString("feature_details", "Release ${i + 1}")),
                                language = attributes.optString("language", language).replaceFirstChar { it.uppercase() },
                                langCode = language,
                                downloadUrl = "https://api.opensubtitles.com/api/v1/download",
                                provider = "OpenSubtitles",
                                hearingImpaired = attributes.optBoolean("hearing_impaired", false),
                                downloadCount = attributes.optInt("download_count", 0),
                                format = "srt"
                            )
                        )
                    }
                }
                Result.success(results)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun getDownloadUrl(subtitle: OnlineSubtitle): Result<String> = withContext(Dispatchers.IO) {
        if (subtitle.downloadUrl.startsWith("http") && !subtitle.downloadUrl.contains("api.opensubtitles.com/api/v1/download")) {
            return@withContext Result.success(subtitle.downloadUrl)
        }
        try {
            val requestBodyJson = JSONObject().apply {
                put("file_id", subtitle.id.toIntOrNull() ?: 0)
            }.toString()

            val mediaType = "application/json".toMediaType()
            val requestBody = requestBodyJson.toRequestBody(mediaType)

            val request = Request.Builder()
                .url("https://api.opensubtitles.com/api/v1/download")
                .addHeader("User-Agent", "VibeFlux v1.0")
                .addHeader("Content-Type", "application/json")
                .post(requestBody)
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@withContext Result.failure(Exception("Download HTTP ${response.code}"))
                val body = response.body?.string() ?: return@withContext Result.failure(Exception("Empty download body"))
                val json = JSONObject(body)
                val link = json.optString("link", "")
                if (link.isNotEmpty()) Result.success(link)
                else Result.failure(Exception("No download link found"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun convertTo3LetterCode(lang: String): String {
        return when (lang.lowercase()) {
            "en" -> "eng"
            "es" -> "spa"
            "fr" -> "fre"
            "hi" -> "hin"
            "de" -> "ger"
            "it" -> "ita"
            "pt" -> "por"
            "ja" -> "jpn"
            "ko" -> "kor"
            "zh" -> "chi"
            "ar" -> "ara"
            "ru" -> "rus"
            else -> lang
        }
    }
}
