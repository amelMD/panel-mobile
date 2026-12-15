package com.pterodactyl_app

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.pterodactyl_app.model.CommandBody
import com.pterodactyl_app.model.PowerBody
import com.pterodactyl_app.model.ResourceData
import okhttp3.ResponseBody
import retrofit2.Call
import retrofit2.Callback
import retrofit2.Response

class ServerDetailActivity : AppCompatActivity() {

    private lateinit var uuid: String
    private lateinit var tvState: TextView
    private lateinit var tvRes: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Insets.edgeToEdge(this)
        setContentView(R.layout.activity_server_detail)
        
        ServerTabs.install(this, "detail")

        // ServerTabs membungkus root layout dalam wrapper vertikal; padding insets
        // dipasang setelah wrapper ada supaya tab bar dan isi ikut terdorong turun.
        Insets.padForInsets(
            findViewById<android.view.ViewGroup>(android.R.id.content).getChildAt(0))

        OverviewConsole.install(this, intent.getStringExtra("server_uuid") ?: "")


        uuid = intent.getStringExtra("server_uuid") ?: ""
        findViewById<TextView>(R.id.tvName).text = intent.getStringExtra("server_name") ?: "Server"
        tvState = findViewById(R.id.tvState)
        tvRes = findViewById(R.id.tvRes)

        findViewById<Button>(R.id.btnStart).setOnClickListener { power("start") }
        findViewById<Button>(R.id.btnRestart).setOnClickListener { power("restart") }
        findViewById<Button>(R.id.btnStop).setOnClickListener { power("stop") }
        findViewById<Button>(R.id.btnKill).setOnClickListener { power("kill") }
        findViewById<Button>(R.id.btnSend).setOnClickListener { sendCommand() }

        findViewById<Button>(R.id.btnConsole).setOnClickListener {
            startActivity(
                Intent(this, ConsoleActivity::class.java)
                    .putExtra("server_uuid", uuid)
                    .putExtra("server_name", intent.getStringExtra("server_name"))
            )
        }
        findViewById<Button>(R.id.btnFiles).setOnClickListener { openMenu("files") }
        findViewById<Button>(R.id.btnBackups).setOnClickListener { openMenu("backups") }
        findViewById<Button>(R.id.btnDatabases).setOnClickListener { openMenu("databases") }
        findViewById<Button>(R.id.btnSubusers).setOnClickListener { openMenu("subusers") }
        findViewById<Button>(R.id.btnSchedules).setOnClickListener { openMenu("schedules") }
        findViewById<Button>(R.id.btnNetwork).setOnClickListener { openMenu("allocations") }
        findViewById<Button>(R.id.btnStartup).setOnClickListener { openMenu("startup") }
        findViewById<Button>(R.id.btnAiConfig).setOnClickListener {
            startActivity(
                Intent(this, AiConfigActivity::class.java)
                    .putExtra("server_uuid", uuid)
            )
        }

        loadResources()
    }

    private fun openMenu(type: String) {
        val target = if (type == "files") FileActivity::class.java else GenericListActivity::class.java
        startActivity(
            Intent(this, target)
                .putExtra("server_uuid", uuid)
                .putExtra("type", type)
        )
    }

    private fun sendCommand() {
        val et = findViewById<EditText>(R.id.etCommand)
        val cmd = et.text.toString().trim()
        if (cmd.isEmpty()) {
            toast("Perintah kosong")
            return
        }
        RetrofitClient.clientApi().sendCommand(uuid, CommandBody(cmd))
            .enqueue(object : Callback<ResponseBody> {
                override fun onResponse(c: Call<ResponseBody>, r: Response<ResponseBody>) {
                    toast(if (r.isSuccessful) "Perintah terkirim" else "Gagal (HTTP ${r.code()})")
                }
                override fun onFailure(c: Call<ResponseBody>, t: Throwable) {
                    toast("Error: ${t.message}")
                }
            })
        et.setText("")
    }

    private fun power(signal: String) {
        RetrofitClient.clientApi().power(uuid, PowerBody(signal))
            .enqueue(object : Callback<ResponseBody> {
                override fun onResponse(c: Call<ResponseBody>, r: Response<ResponseBody>) {
                    toast(if (r.isSuccessful) "Sinyal '$signal' terkirim" else "Gagal (HTTP ${r.code()})")
                    loadResources()
                }
                override fun onFailure(c: Call<ResponseBody>, t: Throwable) {
                    toast("Error: ${t.message}")
                }
            })
    }

    private fun loadResources() {
        RetrofitClient.clientApi().getResources(uuid).enqueue(object : Callback<ResourceData> {
            override fun onResponse(c: Call<ResourceData>, r: Response<ResourceData>) {
                val a = r.body()?.attributes
                if (a == null) {
                    tvState.text = "STATE: ?"
                    return
                }
                tvState.text = "STATE: ${a.state.uppercase()}"
                tvState.setTextColor(
                    when (a.state) {
                        "running" -> Color.parseColor("#4CAF50")
                        "offline" -> Color.RED
                        else -> Color.parseColor("#FF9800")
                    }
               )
                tvRes.text = "RAM: ${formatBytes(a.resources.memory)} • CPU: ${String.format("%.1f", a.resources.cpu)}% • Disk: ${formatBytes(a.resources.disk)}"
            }
            override fun onFailure(c: Call<ResourceData>, t: Throwable) {
                tvState.text = "STATE: ?"
            }
        })
    }

    override fun onDestroy() {
        // Tanpa ini websocket Overview dan polling 3 detik terus hidup setelah
        // layar ditutup — baterai terkuras dan log server terbaca sia-sia.
        OverviewConsole.disconnect()
        super.onDestroy()
    }
}
