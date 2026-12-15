package com.pterodactyl_app

import android.app.Application
import android.content.Intent
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.os.Process
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            val sw = StringWriter()
            error.printStackTrace(PrintWriter(sw))
            val info = buildString {
                appendLine("=== CRASH REPORT ===")
                appendLine("Android: ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT})")
                appendLine("Perangkat: ${Build.MANUFACTURER} ${Build.MODEL}")
                appendLine("Thread: ${thread.name}")
                appendLine("Pesan: ${error.message}")
                appendLine("--- stack trace ---")
                append(sw.toString())
            }
            // Simpan salinan ke file (Android/data/com.pterodactyl_app/files/crash.log)
            try {
                val dir = getExternalFilesDir(null)
                if (dir != null) File(dir, "crash.log").writeText(info)
            } catch (_: Exception) { }
            // Tampilkan layar laporan supaya bisa di-screenshot user
            try {
                val i = Intent(this, CrashActivity::class.java)
                i.putExtra("trace", info)
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
                startActivity(i)
            } catch (_: Exception) { }
            Process.killProcess(Process.myPid())
        }
    }
}

class CrashActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        title = "Laporan crash — screenshot & kirim"
        val tv = TextView(this).apply {
            text = intent.getStringExtra("trace") ?: "tidak ada data crash"
            textSize = 11f
            setTextColor(Color.parseColor("#B00020"))
            setTextIsSelectable(true)
            setPadding(24, 24, 24, 24)
        }
        val sv = ScrollView(this).apply { addView(tv) }
        setContentView(sv)
    }
}
