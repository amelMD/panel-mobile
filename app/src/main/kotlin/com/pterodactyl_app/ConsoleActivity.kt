package com.pterodactyl_app

import android.os.Bundle
import android.text.SpannableStringBuilder
import android.widget.Button
import android.widget.EditText
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.google.gson.JsonObject
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONArray
import org.json.JSONObject
import retrofit2.Call
import retrofit2.Callback

class ConsoleActivity : AppCompatActivity() {

    private lateinit var uuid: String
    private lateinit var tvLog: TextView
    private lateinit var tvState: TextView
    private lateinit var scroll: ScrollView
    private lateinit var etCmd: EditText
    private var ws: WebSocket? = null
    private val client = OkHttpClient()
    private val buffer = mutableListOf<CharSequence>()
    private val defaultLogColor = 0xFFCFD8DC.toInt()

    /** Jarak toleransi (px) dari dasar; di bawah ini dianggap "masih di baris terbaru". */
    private companion object {
        const val STICK_SLOP = 96
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Insets.edgeToEdge(this)
        setContentView(R.layout.activity_console)
        ServerTabs.install(this, "console")

        // Wrapper ServerTabs ada setelah install(); padding insets dipasang di wrapper itu
        // supaya tab bar terdorong turun dari status bar dan kolom ketik tidak ketiban
        // navigation bar.
        Insets.padForInsets(
            findViewById<android.view.ViewGroup>(android.R.id.content).getChildAt(0))

        uuid = intent.getStringExtra("server_uuid") ?: ""
        findViewById<TextView>(R.id.tvConsoleTitle).text =
            "Console: " + (intent.getStringExtra("server_name") ?: "")
        tvState = findViewById(R.id.tvConsoleState)
        tvLog = findViewById(R.id.tvLog)
        scroll = findViewById(R.id.scrollLog)
        etCmd = findViewById(R.id.etCmd)

        findViewById<Button>(R.id.btnSendCmd).setOnClickListener { sendCommand() }

        // Teks baru membuat TextView tumbuh; ScrollView hanya menempel ke dasar
        // kalau perintah scroll dijalankan SESUDAH re-measure. Listener ini yang
        // menjamin log terlihat tanpa perlu disentuh.
        tvLog.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, oldBottom ->
            if (tvLog.height != oldBottom && isAtBottom()) {
                scroll.scrollTo(0, maxOf(0, tvLog.height - scroll.height))
            }
        }

        connect()
    }

    private fun connect() {
        setState("menghubungkan ke websocket...")
        RetrofitClient.clientApi().getWebsocket(uuid)
            .enqueue(object : Callback<JsonObject> {
                override fun onResponse(c: Call<JsonObject>, r: retrofit2.Response<JsonObject>) {
                    val data = r.body()?.getAsJsonObject("data")
                    val socket = data?.get("socket")?.takeIf { it.isJsonPrimitive }?.asString
                    val token = data?.get("token")?.takeIf { it.isJsonPrimitive }?.asString
                    if (!r.isSuccessful || socket == null || token == null) {
                        if (handleApiError(r.code())) return
                        setState("gagal ambil token (HTTP ${r.code()})")
                        return
                    }
                    openSocket(socket, token)
                }
                override fun onFailure(c: Call<JsonObject>, t: Throwable) {
                    setState("error: ${t.message}")
                }
            })
    }

    private fun openSocket(url: String, token: String) {
        val req = Request.Builder()
            .url(url)
            .header("Origin", ApiConfig.BASE_URL.trimEnd('/'))
            .build()

        ws = client.newWebSocket(req, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                webSocket.send(JSONObject()
                    .put("event", "auth")
                    .put("args", JSONArray().put(token)).toString())
                webSocket.send(JSONObject()
                    .put("event", "send logs")
                    .put("args", JSONArray().put(JSONObject.NULL)).toString())
                webSocket.send(JSONObject()
                    .put("event", "send stats")
                    .put("args", JSONArray().put(JSONObject.NULL)).toString())
                runOnUiThread { setState("terhubung • memuat log...") }
            }
            override fun onMessage(webSocket: WebSocket, text: String) {
                runOnUiThread { handle(text) }
            }
            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                runOnUiThread { setState("terputus (kode $code)") }
            }
            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                runOnUiThread { setState("koneksi gagal: ${t.message}") }
            }
        })
    }

    private fun handle(text: String) {
        try {
            val obj = JSONObject(text)
            val event = obj.optString("event")
            if (event == "auth success") {
                setState("LIVE • log mengalir realtime")
                return
            }
            val args = obj.optJSONArray("args") ?: return
            when (event) {
                "status" -> {
                    val st = args.optString(0, "")
                    appendLine("== status: $st ==")
                }
                "console output" -> {
                    for (i in 0 until args.length()) {
                        val a = args.opt(i)
                        if (a is JSONArray) {
                            for (j in 0 until a.length())
                                appendLine(Ansi.toSpanned(a.optString(j, ""), defaultLogColor))
                        } else {
                            appendLine(Ansi.toSpanned(a?.toString() ?: "", defaultLogColor))
                        }
                    }
                }
                "install output" ->
                    appendLine(Ansi.toSpanned(args.optString(0, ""), defaultLogColor))
                "stats" -> {
                    val s = args.optJSONObject(0)
                    if (s != null) {
                        tvState.text = "LIVE • RAM ${formatBytes(s.optLong("memory_bytes"))}" +
                                " • CPU ${String.format("%.1f", s.optDouble("cpu_absolute"))}%"
                    }
                }
            }
        } catch (e: Exception) { }
    }

    /** true = user sedang menempel di baris terbaru, jadi log boleh ikut turun sendiri. */
    private fun isAtBottom(): Boolean {
        if (scroll.height == 0) return true
        val remaining = tvLog.measuredHeight - (scroll.height + scroll.scrollY)
        return remaining <= STICK_SLOP
    }

    private fun appendLine(line: CharSequence) {
        // Putuskan SEBELUM teks berubah: kalau user lagi baca ke atas, jangan ditarik turun.
        val follow = isAtBottom()

        buffer.add(line)
        if (buffer.size > 400) repeat(100) { buffer.removeAt(0) }
        val joined = SpannableStringBuilder()
        buffer.forEachIndexed { i, cs ->
            if (i > 0) joined.append("\n")
            joined.append(cs)
        }
        tvLog.text = joined

        if (!follow) return
        // Clamp ke dasar yang baru SETELAH tinggi TextView terukur ulang.
        // scrollTo(0, Int.MAX_VALUE) sendirian tidak cukup: nilai scrollY yang
        // raksasa baru dirapikan saat ada sentuhan, sehingga area tampak kosong
        // sampai layar disentuh. Layout listener di onCreate menutup celah itu.
        tvLog.post {
            scroll.scrollTo(0, scroll.getChildAt(0).height - scroll.height)
        }
    }

    private fun setState(s: String) { tvState.text = s }

    private fun sendCommand() {
        val cmd = etCmd.text.toString().trim()
        if (cmd.isEmpty()) return
        val w = ws ?: run { toast("Belum terhubung"); return }
        w.send(JSONObject()
            .put("event", "send command")
            .put("args", JSONArray().put(cmd)).toString())
        etCmd.setText("")
    }

    override fun onDestroy() {
        ws?.close(1000, null)
        super.onDestroy()
    }
}