package com.pterodactyl_app.api

import com.pterodactyl_app.model.AiRequest
import com.pterodactyl_app.model.AiResponse
import retrofit2.Call
import retrofit2.http.Body
import retrofit2.http.Header
import retrofit2.http.POST

/**
 * Endpoint chat/completions bergaya OpenAI. Dipakai oleh layar AiConfigActivity.
 *
 * Base URL dan model diatur di AiConfig supaya bisa diganti tanpa recompile.
 * Key disimpan di SharedPreferences, bukan di kode.
 */
interface AiApi {

    @POST("v1/chat/completions")
    fun chat(
        @Header("Authorization") auth: String,
        @Header("Content-Type") contentType: String = "application/json",
        @Body body: AiRequest
    ): Call<AiResponse>
}
