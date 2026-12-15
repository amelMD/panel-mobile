package com.pterodactyl_app

import android.content.Context
import com.pterodactyl_app.api.AiApi
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.util.concurrent.TimeUnit

/**
 * Pengaturan penyedia AI. Disimpan di SharedPreferences, bukan di kode,
 * supaya key bisa diganti tanpa recompile dan tidak ikut ter-commit ke repo.
 *
 * Format yang dipakai adalah chat/completions bergaya OpenAI, jadi berlaku untuk
 * OpenAI, Groq, DeepSeek, OpenRouter, Together, dan server Ollama/LM Studio lokal.
 */
object AiConfig {

    private const val PREFS = "AiPrefs"
    private const val K_BASE = "ai_base_url"
    private const val K_KEY = "ai_key"
    private const val K_MODEL = "ai_model"

    // Default ke Groq: cepat, murah, dan formatnya sama dengan OpenAI.
    const val DEFAULT_BASE = "https://api.groq.com/openai/"
    const val DEFAULT_MODEL = "llama-3.3-70b-versatile"

    private var cachedApi: AiApi? = null
    private var cachedFor: String = ""

    fun baseUrl(c: Context): String =
        prefs(c).getString(K_BASE, DEFAULT_BASE)?.takeIf { it.isNotBlank() } ?: DEFAULT_BASE

    fun apiKey(c: Context): String =
        prefs(c).getString(K_KEY, "") ?: ""

    fun model(c: Context): String =
        prefs(c).getString(K_MODEL, DEFAULT_MODEL)?.takeIf { it.isNotBlank() } ?: DEFAULT_MODEL

    fun save(c: Context, base: String, key: String, model: String) {
        prefs(c).edit()
            .putString(K_BASE, normalizeBase(base))
            .putString(K_KEY, key.trim())
            .putString(K_MODEL, model.trim().ifEmpty { DEFAULT_MODEL })
            .apply()
        cachedApi = null
        cachedFor = ""
    }

    fun isConfigured(c: Context): Boolean = apiKey(c).isNotBlank()

    /**
     * Rapikan base URL.
     *
     * Banyak orang menempel endpoint lengkap (".../v1/chat/completions") padahal
     * [AiApi] sudah menambahkan path itu sendiri. Tanpa pemotongan, request jadi
     * ".../v1/chat/completions/v1/chat/completions" dan server membalas 404 HTML.
     */
    fun normalizeBase(u: String): String {
        var s = u.trim()
        if (s.isEmpty()) return DEFAULT_BASE
        if (!s.startsWith("http://") && !s.startsWith("https://")) s = "https://$s"

        // Buang sisa path endpoint chat/completions bila user menempel yang lengkap.
        run {
            val lower = s.lowercase()
            val suffixes = listOf(
                "chat/completions/", "chat/completions",
                "v1/chat/completions/", "v1/chat/completions"
            )
            for (suf in suffixes) {
                if (lower.endsWith(suf)) {
                    s = s.substring(0, s.length - suf.length)
                    break
                }
            }
        }

        if (!s.endsWith("/")) s += "/"
        return s
    }

    fun api(c: Context): AiApi {
        val base = baseUrl(c)
        cachedApi?.let { if (cachedFor == base) return it }
        val client = OkHttpClient.Builder()
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(120, TimeUnit.SECONDS)   // model besar bisa lambat menjawab
            .writeTimeout(30, TimeUnit.SECONDS)
            .build()
        val api = Retrofit.Builder()
            .baseUrl(base)
            .client(client)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(AiApi::class.java)
        cachedApi = api
        cachedFor = base
        return api
    }

    private fun prefs(c: Context) =
        c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}
