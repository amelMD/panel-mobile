package com.pterodactyl_app

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.ProgressBar
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.pterodactyl_app.model.AdminUserListData
import com.pterodactyl_app.model.UserData
import retrofit2.Call
import retrofit2.Callback
import retrofit2.Response

class LoginActivity : AppCompatActivity() {

    private lateinit var etPanelUrl: EditText
    private lateinit var etApiKey: EditText
    private lateinit var btnLogin: Button
    private lateinit var progressBar: ProgressBar
    private lateinit var tvBantuan: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Insets.edgeToEdge(this)
        setContentView(R.layout.activity_login)

        etPanelUrl = findViewById(R.id.etPanelUrl)
        etApiKey = findViewById(R.id.etApiKey)
        btnLogin = findViewById(R.id.btnLogin)
        progressBar = findViewById(R.id.progressBar)
        tvBantuan = findViewById(R.id.tvBantuan)

        val prefs = getSharedPreferences("PterodactylPrefs", Context.MODE_PRIVATE)
        val savedUrl = prefs.getString("panel_url", null)
        val savedKey = prefs.getString("api_key", null)

        // Layar ini ScrollView penuh: padding atas = status bar, bawah = navigation bar.
        // Tanpa ini judul "Pterodactyl Client" tertutup jam di Android 15+.
        Insets.padForInsets(findViewById(R.id.rootLogin))

        // Pakai alamat panel tersimpan; kalau belum ada, pakai default bawaan
        val startUrl = if (!savedUrl.isNullOrEmpty()) savedUrl else ApiConfig.DEFAULT_BASE_URL
        etPanelUrl.setText(startUrl)
        RetrofitClient.setBaseUrl(startUrl)

        if (!savedKey.isNullOrEmpty()) {
            RetrofitClient.setApiKey(savedKey)
            routeByKey(savedKey)
        }

        tvBantuan.setOnClickListener {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(currentUrl() + "account/api")))
        }

        btnLogin.setOnClickListener {
            val key = etApiKey.text.toString().trim()
            if (!RetrofitClient.isKeyFormatValid(key)) {
                toast("Format key salah! Harus diawali ptlc_ (user) atau ptla_ (admin)")
                return@setOnClickListener
            }
            val url = currentUrl()
            prefs.edit().putString("panel_url", url).apply()
            RetrofitClient.setBaseUrl(url)
            attemptLogin(key)
        }
    }

    // Alamat dari kolom; kosong = default bawaan. Otomatis ditambah https:// dan garis miring akhir.
    private fun currentUrl(): String {
        val raw = etPanelUrl.text.toString().trim()
        return if (raw.isEmpty()) ApiConfig.DEFAULT_BASE_URL else ApiConfig.normalize(raw)
    }

    private fun attemptLogin(key: String) {
        progressBar.visibility = View.VISIBLE
        btnLogin.isEnabled = false
        RetrofitClient.setApiKey(key)

        if (key.startsWith("ptla_")) {
            RetrofitClient.adminApi().getUsers(1).enqueue(object : Callback<AdminUserListData> {
                override fun onResponse(c: Call<AdminUserListData>, r: Response<AdminUserListData>) {
                    done(r.isSuccessful, key)
                }
                override fun onFailure(c: Call<AdminUserListData>, t: Throwable) {
                    done(false, key, t.message)
                }
            })
        } else {
            RetrofitClient.clientApi().getAccount().enqueue(object : Callback<UserData> {
                override fun onResponse(c: Call<UserData>, r: Response<UserData>) {
                    done(r.isSuccessful, key)
                }
                override fun onFailure(c: Call<UserData>, t: Throwable) {
                    done(false, key, t.message)
                }
            })
        }
    }

    private fun done(ok: Boolean, key: String, err: String? = null) {
        progressBar.visibility = View.GONE
        btnLogin.isEnabled = true
        if (ok) {
            getSharedPreferences("PterodactylPrefs", Context.MODE_PRIVATE)
                .edit().putString("api_key", key).apply()
            toast("Berhasil masuk! 🎉")
            routeByKey(key)
        } else {
            toast(if (err != null) "Error: $err" else "API Key tidak valid / ditolak panel! Cek juga alamat panelnya.")
        }
    }

    private fun routeByKey(key: String) {
        val target = if (key.startsWith("ptla_")) AdminActivity::class.java
                     else DashboardActivity::class.java
        startActivity(Intent(this, target))
        finish()
    }
}

fun RetrofitClient.isKeyFormatValid(key: String) =
    key.startsWith("ptlc_") || key.startsWith("ptla_")
