package com.pterodactyl_app

import com.pterodactyl_app.api.AdminApi
import com.pterodactyl_app.api.ClientApi
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Request
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.util.concurrent.TimeUnit

object RetrofitClient {

    private var apiKey: String = ""
    private var retrofit: Retrofit? = null
    private var builtForUrl: String = ""

    fun setApiKey(key: String) {
        apiKey = key
    }

    fun getApiKey(): String = apiKey

    // Dipanggil LoginActivity saat alamat panel diganti/dimasukkin
    fun setBaseUrl(url: String) {
        ApiConfig.setBase(url)
        retrofit = null      // buang instance lama
        builtForUrl = ""     // paksa dibangun ulang dengan URL baru
    }

    private fun authInterceptor() = Interceptor { chain ->
        val original: Request = chain.request()
        val builder = original.newBuilder()
            .header("Accept", ApiConfig.ACCEPT_HEADER)
        if (apiKey.isNotEmpty()) {
            builder.header("Authorization", "Bearer $apiKey")
        }
        chain.proceed(builder.build())
    }

    private fun getRetrofit(): Retrofit {
        val url = ApiConfig.BASE_URL
        retrofit?.let { if (builtForUrl == url) return it }
        val client = OkHttpClient.Builder()
            .addInterceptor(authInterceptor())
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .writeTimeout(60, TimeUnit.SECONDS)
            .build()
        val r = Retrofit.Builder()
            .baseUrl(url)
            .client(client)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
        retrofit = r
        builtForUrl = url
        return r
    }

    fun clientApi(): ClientApi = getRetrofit().create(ClientApi::class.java)
    fun adminApi(): AdminApi = getRetrofit().create(AdminApi::class.java)
}
