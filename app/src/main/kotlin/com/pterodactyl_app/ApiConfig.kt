package com.pterodactyl_app

object ApiConfig {

    const val ACCEPT_HEADER = "Application/vnd.pterodactyl.v1+json"

    // Domain bawaan aplikasi (panel utama Anda). Ganti konstanta ini bila mau default lain.
    const val DEFAULT_BASE_URL = "https://panel.amel.biz.id/"

    // Alamat panel aktif — bisa ditimpa dari layar login, tersimpan di perangkat user
    var BASE_URL: String = DEFAULT_BASE_URL
    private set

    fun setBase(url: String) {
        BASE_URL = normalize(url)
    }

    // Rapikan input user: tambah https:// bila lupa, tambah / di akhir bila lupa
    fun normalize(u: String): String {
        var s = u.trim()
        if (s.isEmpty()) return DEFAULT_BASE_URL
        if (!s.startsWith("http://") && !s.startsWith("https://")) s = "https://$s"
        if (!s.endsWith("/")) s += "/"
        return s
    }
}
