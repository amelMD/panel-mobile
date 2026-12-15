package com.pterodactyl_app

import android.os.Bundle
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.pterodactyl_app.model.AiMessage
import com.pterodactyl_app.model.AiRequest
import com.pterodactyl_app.model.AiResponse
import retrofit2.Call
import retrofit2.Callback
import retrofit2.Response

/** Layar pengaturan penyedia AI: base URL, key, dan nama model. */
class AiSettingsActivity : AppCompatActivity() {

    private lateinit var etBase: EditText
    private lateinit var etKey: EditText
    private lateinit var etModel: EditText
    private lateinit var tvStatus: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Insets.edgeToEdge(this)
        setContentView(R.layout.activity_ai_settings)

        etBase = findViewById(R.id.etAiBase)
        etKey = findViewById(R.id.etAiKey)
        etModel = findViewById(R.id.etAiModel)
        tvStatus = findViewById(R.id.tvAiSettingsStatus)

        Insets.padForInsets(findViewById(R.id.rootAiSettings))

        etBase.setText(AiConfig.baseUrl(this))
        etKey.setText(AiConfig.apiKey(this))
        etModel.setText(AiConfig.model(this))

        findViewById<Button>(R.id.btnSetBack).setOnClickListener { finish() }
        findViewById<Button>(R.id.btnAiSaveSettings).setOnClickListener {
            AiConfig.save(this,
                etBase.text.toString(), etKey.text.toString(), etModel.text.toString())
            etBase.setText(AiConfig.baseUrl(this))
            tvStatus.setTextColor(0xFF4CAF50.toInt())
            tvStatus.text = "Tersimpan. Model: ${AiConfig.model(this)}"
            toast("Pengaturan disimpan")
        }
        findViewById<Button>(R.id.btnAiTest).setOnClickListener { testConnection() }
    }

    private fun testConnection() {
        val key = etKey.text.toString().trim()
        if (key.isEmpty()) { toast("API key masih kosong"); return }

        // Simpan dulu supaya AiConfig.api() memakai base URL yang baru diketik.
        AiConfig.save(this, etBase.text.toString(), key, etModel.text.toString())

        tvStatus.setTextColor(0xFF757575.toInt())
        tvStatus.text = "Menguji..."

        val req = AiRequest(
            model = AiConfig.model(this),
            messages = listOf(AiMessage("user", "ping")),
            maxTokens = 8
        )
        AiConfig.api(this).chat("Bearer $key", body = req)
            .enqueue(object : Callback<AiResponse> {
                override fun onResponse(c: Call<AiResponse>, r: Response<AiResponse>) {
                    if (r.isSuccessful) {
                        tvStatus.setTextColor(0xFF4CAF50.toInt())
                        tvStatus.text = "Berhasil terhubung. Model: ${AiConfig.model(this@AiSettingsActivity)}"
                    } else {
                        tvStatus.setTextColor(0xFFD32F2F.toInt())
                        tvStatus.text = "Gagal (HTTP ${r.code()})\n${readableError(r.errorBody()?.string())}"
                    }
                }

                override fun onFailure(c: Call<AiResponse>, t: Throwable) {
                    tvStatus.setTextColor(0xFFD32F2F.toInt())
                    tvStatus.text = "Error: ${t.message}"
                }
            })
    }

    /**
     * Error dari penyedia AI bisa berupa JSON {"error":{"message":...}} atau
     * halaman HTML utuh (mis. 404 dari reverse proxy). Tampilkan ringkas saja —
     * jangan sampai satu layar penuh tag HTML.
     */
    private fun readableError(raw: String?): String {
        if (raw.isNullOrBlank()) return "(tanpa keterangan)"
        val body = raw.trim()
        if (body.startsWith("<")) {
            return "Server membalas halaman HTML, bukan JSON.\n" +
                    "Base URL kemungkinan salah — pastikan hanya sampai domain, " +
                    "tanpa /v1/chat/completions."
        }
        return try {
            val json = com.google.gson.JsonParser().parse(body)
            json.asJsonObject.getAsJsonObject("error")
                ?.get("message")?.asString ?: body.take(300)
        } catch (e: Exception) {
            body.take(300)
        }
    }
}
