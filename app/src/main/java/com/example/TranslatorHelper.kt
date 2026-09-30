package com.example

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * Ultra-Lightweight Zero-Dependency Translation Engine:
 * Connects directly via standard HttpURLConnection to public translation endpoints.
 * Supports Hindi/Hinglish ➔ English, English ➔ Hindi, and multiple international languages.
 * Zero external SDKs, zero API keys, 0 KB APK overhead.
 */
object TranslatorHelper {

    data class LanguageOption(
        val code: String,
        val displayName: String
    )

    val SUPPORTED_TARGETS = listOf(
        LanguageOption("en", "English"),
        LanguageOption("hi", "हिन्दी (Hindi)"),
        LanguageOption("ur", "اردو (Urdu)"),
        LanguageOption("bn", "বাংলা (Bengali)"),
        LanguageOption("es", "Español"),
        LanguageOption("fr", "Français"),
        LanguageOption("ar", "العربية (Arabic)"),
        LanguageOption("de", "Deutsch"),
        LanguageOption("ru", "Русский"),
        LanguageOption("ja", "日本語")
    )

    /**
     * Translates input text asynchronously using standard HttpURLConnection.
     */
    suspend fun translate(
        text: String,
        sourceLang: String = "auto",
        targetLang: String = "en"
    ): Result<String> = withContext(Dispatchers.IO) {
        if (text.isBlank()) return@withContext Result.success("")

        var connection: HttpURLConnection? = null
        try {
            val encodedQuery = URLEncoder.encode(text.trim(), "UTF-8")
            val urlString = "https://translate.googleapis.com/translate_a/single?client=gtx&sl=$sourceLang&tl=$targetLang&dt=t&q=$encodedQuery"
            val url = URL(urlString)

            connection = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 6000
                readTimeout = 6000
                setRequestProperty("User-Agent", "Mozilla/5.0 (Android; Mobile)")
            }

            if (connection.responseCode == HttpURLConnection.HTTP_OK) {
                val reader = BufferedReader(InputStreamReader(connection.inputStream, "UTF-8"))
                val response = StringBuilder()
                var line: String?
                while (reader.readLine().also { line = it } != null) {
                    response.append(line)
                }
                reader.close()

                val jsonArray = JSONArray(response.toString())
                val sentences = jsonArray.optJSONArray(0)
                val translatedBuilder = StringBuilder()

                if (sentences != null) {
                    for (i in 0 until sentences.length()) {
                        val sentence = sentences.optJSONArray(i)
                        val chunk = sentence?.optString(0)
                        if (!chunk.isNullOrEmpty()) {
                            translatedBuilder.append(chunk)
                        }
                    }
                }

                val finalTranslation = translatedBuilder.toString()
                if (finalTranslation.isNotEmpty()) {
                    Result.success(finalTranslation)
                } else {
                    Result.failure(Exception("Empty translation response"))
                }
            } else {
                Result.failure(Exception("HTTP error ${connection.responseCode}"))
            }
        } catch (t: Throwable) {
            Result.failure(t)
        } finally {
            connection?.disconnect()
        }
    }
}
