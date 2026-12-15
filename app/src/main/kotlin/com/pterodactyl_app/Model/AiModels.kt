package com.pterodactyl_app.model

import com.google.gson.annotations.SerializedName

// ===== Request ke API AI (format OpenAI chat/completions) =====
data class AiMessage(val role: String, val content: String)
data class AiRequest(
    val model: String,
    val messages: List<AiMessage>,
    val temperature: Double = 0.4,
    // File .js bisa ribuan token. 1200 terlalu kecil dan memotong jawaban di tengah.
    @SerializedName("max_tokens") val maxTokens: Int = 8192
)
data class AiChoice(
    val message: AiMessage? = null,
    // "stop" = selesai wajar, "length" = terpotong batas token.
    @SerializedName("finish_reason") val finishReason: String? = null
)
data class AiResponse(
    val choices: List<AiChoice> = emptyList(),
    val error: AiError? = null
)
data class AiError(val message: String = "", val type: String = "")
