package com.pterodactyl_app

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.widget.Toast

fun Context.toast(msg: String) = Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()

fun joinPath(dir: String, name: String): String =
    if (dir.endsWith("/")) dir + name else "$dir/$name"

fun parentPath(dir: String): String {
    if (dir == "/") return "/"
    val trimmed = dir.trimEnd('/')
    val idx = trimmed.lastIndexOf('/')
    return if (idx <= 0) "/" else trimmed.substring(0, idx) + "/"
}

fun formatBytes(b: Long): String = when {
    b >= 1024L * 1024 * 1024 -> String.format("%.2f GB", b / 1024.0 / 1024 / 1024)
    b >= 1024L * 1024 -> String.format("%.2f MB", b / 1024.0 / 1024)
    b >= 1024 -> String.format("%.2f KB", b / 1024.0)
    else -> "$b B"
}

/** true = error 401 sudah ditangani (logout paksa). */
fun Activity.handleApiError(code: Int): Boolean {
    if (code == 401) {
        toast("Sesi berakhir / key ditolak (401). Login ulang ya.")
        getSharedPreferences("PterodactylPrefs", Context.MODE_PRIVATE)
            .edit().remove("api_key").apply()
        startActivity(Intent(this, LoginActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
        finish()
        return true
    }
    return false
}
