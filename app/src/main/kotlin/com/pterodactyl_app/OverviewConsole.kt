package com.pterodactyl_app

import android.app.Activity
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.google.gson.Gson
import com.google.gson.JsonObject
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import retrofit2.Call
import retrofit2.Callback

object OverviewConsole {

    private val client = OkHttpClient()
    private val gson = Gson()
    private var ws: WebSocket? = null
    private var box: TextView? = null
    private var stats: StatsViews? = null
    private var pollAnchor: View? = null
    private var pollRunnable: Runnable? = null
    private var serverUuid: String = ""
    private var stickToBottom: Boolean = true
    /** true hanya selama jari user menggeser kotak log. */
    private var userScrolling: Boolean = false
    private const val DEFAULT_LOG_COLOR = 0xFFB0BEC5.toInt()
    /** Jarak toleransi (px) dari dasar; di bawah ini dianggap "masih di baris terbaru". */
    private const val STICK_SLOP = 96

    class SparkView(context: Context) : View(context) {
        private val points = ArrayList<Float>()
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF40C4FF.toInt()
            style = Paint.Style.STROKE
            strokeWidth = 3f
        }

        fun add(v: Float) {
            points.add(v)
            if (points.size > 60) points.removeAt(0)
            invalidate()
        }

        override fun onDraw(c: Canvas) {
            super.onDraw(c)
            if (points.size < 2 || width == 0 || height == 0) return
            var max = 0.0001f
            for (p in points) if (p > max) max = p
            max *= 1.15f
            val step = width.toFloat() / 59f
            val path = Path()
            points.forEachIndexed { i, v ->
                val x = i * step
                val y = height - (v / max) * height
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            c.drawPath(path, paint)
        }
    }

    class StatsViews(
        val tvAddr: TextView, val tvUp: TextView, val tvCpu: TextView, val tvMem: TextView,
        val tvDisk: TextView, val tvNetIn: TextView, val tvNetOut: TextView,
        val sparkCpu: SparkView, val sparkMem: SparkView, val sparkNet: SparkView
    )

    fun install(activity: Activity, uuid: String) {
        // Layar bisa dibuka ulang setelah disconnect(); kembalikan state log ke awal
        // supaya auto-scroll tidak mewarisi flag mati dari sesi sebelumnya.
        stickToBottom = true
        userScrolling = false
        serverUuid = uuid
        val root = activity.findViewById<View>(android.R.id.content)
        val target = findCommandInput(root) ?: return
        val parent = target.parent as? LinearLayout ?: return
        val idx = parent.indexOfChild(target)
        val d = activity.resources.displayMetrics.density

        box = TextView(activity).apply {
            textSize = 11f
            typeface = Typeface.MONOSPACE
            setTextColor(DEFAULT_LOG_COLOR)
            setBackgroundColor(0xFF212A2F.toInt())
            setPadding((10 * d).toInt(), (8 * d).toInt(), (10 * d).toInt(), (8 * d).toInt())
            text = "— menunggu output console —\n"
        }
        val scroll = ScrollView(activity).apply {
            setBackgroundColor(0xFF212A2F.toInt())
            addView(this@OverviewConsole.box)
            isFillViewport = false
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, (170 * d).toInt()).apply {
                bottomMargin = (8 * d).toInt()
            }
        }
        scroll.setOnTouchListener { v, ev ->
            v.parent?.requestDisallowInterceptTouchEvent(true)
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> userScrolling = true
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    userScrolling = false
                    v.parent?.requestDisallowInterceptTouchEvent(false)
                }
            }
            false
        }

        // Flag hanya diubah oleh sentuhan user. Tanpa gerbang ini, setiap baris baru
        // menaikkan measuredHeight sebelum ScrollView sempat clamp, `remaining` langsung
        // lewat toleransi, dan log berhenti menempel selamanya.
        scroll.setOnScrollChangeListener { v, _, _, _, _ ->
            if (!userScrolling) return@setOnScrollChangeListener
            val tv = box ?: return@setOnScrollChangeListener
            val s = v as ScrollView
            val remaining = tv.measuredHeight - (s.height + s.scrollY)
            stickToBottom = remaining <= STICK_SLOP
        }

        // Layout listener jalan SESUDAH tinggi teks baru terukur. Nilai scroll dihitung
        // dari tinggi nyata, bukan Int.MAX_VALUE: angka raksasa baru dirapikan oleh
        // ScrollView saat ada sentuhan, sehingga kotak tampak kosong sampai disentuh.
        box?.addOnLayoutChangeListener { _, _, _, _, bottom, _, _, _, oldBottom ->
            if (bottom != oldBottom && stickToBottom) {
                scroll.scrollTo(0, maxOf(0, bottom - scroll.height))
            }
        }

        parent.addView(scroll, idx)

        val sendBtn = findSendButton(root)
        val parent2 = sendBtn?.parent as? LinearLayout
        if (sendBtn != null && parent2 != null) {
            val (panel, views) = buildStatsPanel(activity)
            stats = views
            parent2.addView(panel, parent2.indexOfChild(sendBtn) + 1)
        }

        loadAddress(activity, uuid)
        startPolling(activity)

        RetrofitClient.clientApi().getWebsocket(uuid).enqueue(object : Callback<JsonObject> {
            override fun onResponse(c: Call<JsonObject>, r: retrofit2.Response<JsonObject>) {
                val data = r.body()?.getAsJsonObject("data")
                val token = data?.get("token")?.takeIf { it.isJsonPrimitive }?.asString
                val socket = data?.get("socket")?.takeIf { it.isJsonPrimitive }?.asString
                if (!r.isSuccessful || token == null || socket == null) {
                    activity.runOnUiThread { box?.append("[gagal ambil websocket: HTTP ${r.code()}]\n") }
                    return
                }
                openSocket(activity, socket, token)
            }
            override fun onFailure(c: Call<JsonObject>, t: Throwable) {
                activity.runOnUiThread { box?.append("[error: ${t.message}]\n") }
            }
        })
    }

    private fun startPolling(activity: Activity) {
        val anchor = box ?: return
        pollAnchor = anchor
        val r = object : Runnable {
            override fun run() {
                if (pollAnchor == null) return
                pollStats(activity)
                pollAnchor?.postDelayed(this, 3000)
            }
        }
        pollRunnable = r
        anchor.postDelayed(r, 3000)
    }

    private fun pollStats(activity: Activity) {
        RetrofitClient.clientApi().getResourcesRaw(serverUuid)
            .enqueue(object : Callback<JsonObject> {
                override fun onResponse(c: Call<JsonObject>, r: retrofit2.Response<JsonObject>) {
                    val res = r.body()?.getAsJsonObject("attributes")
                        ?.getAsJsonObject("resources") ?: return
                    val mem = res.get("memory_bytes")?.takeIf { it.isJsonPrimitive }?.asLong ?: 0L
                    val cpu = res.get("cpu_absolute")?.takeIf { it.isJsonPrimitive }?.asDouble ?: 0.0
                    val disk = res.get("disk_bytes")?.takeIf { it.isJsonPrimitive }?.asLong ?: 0L
                    val up = res.get("uptime")?.takeIf { it.isJsonPrimitive }?.asLong ?: 0L
                    val rx = res.get("network_rx_bytes")?.takeIf { it.isJsonPrimitive }?.asLong ?: 0L
                    val tx = res.get("network_tx_bytes")?.takeIf { it.isJsonPrimitive }?.asLong ?: 0L
                    activity.runOnUiThread { applyStats(mem, cpu, disk, up, rx, tx) }
                }
                override fun onFailure(c: Call<JsonObject>, t: Throwable) { }
            })
    }

    private fun openSocket(activity: Activity, url: String, token: String) {
        val req = Request.Builder()
            .url(url)
            .header("Origin", ApiConfig.BASE_URL.trimEnd('/'))
            .build()
        ws = client.newWebSocket(req, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                webSocket.send("""{"event":"auth","args":["$token"]}""")
                webSocket.send("""{"event":"send logs","args":[null]}""")
                webSocket.send("""{"event":"send stats","args":[null]}""")
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                val obj: JsonObject = try {
                    gson.fromJson(text, JsonObject::class.java) ?: return
                } catch (e: Exception) {
                    return
                }
                val event = obj.get("event")?.asString ?: return
                val args = obj.get("args")?.takeIf { it.isJsonArray }?.asJsonArray
                when (event) {
                    "console output" -> {
                        val line = args?.get(0)?.asString ?: return
                        activity.runOnUiThread { appendLine(Ansi.toSpanned(line, DEFAULT_LOG_COLOR)) }
                    }
                    "status" -> {
                        val s = args?.get(0)?.asString ?: "null"
                        activity.runOnUiThread { appendLine("—— status: $s ——") }
                    }
                    "stats" -> {
                        val s = args?.get(0)?.takeIf { it.isJsonObject }?.asJsonObject ?: return
                        val mem = s.get("memory_bytes")?.takeIf { it.isJsonPrimitive }?.asLong ?: 0L
                        val cpu = s.get("cpu_absolute")?.takeIf { it.isJsonPrimitive }?.asDouble ?: 0.0
                        val disk = s.get("disk_bytes")?.takeIf { it.isJsonPrimitive }?.asLong ?: 0L
                        val up = s.get("uptime")?.takeIf { it.isJsonPrimitive }?.asLong ?: 0L
                        val net = s.get("network")?.takeIf { it.isJsonObject }?.asJsonObject
                        val rx = net?.get("rx_bytes")?.takeIf { it.isJsonPrimitive }?.asLong
                            ?: s.get("network_rx_bytes")?.takeIf { it.isJsonPrimitive }?.asLong ?: 0L
                        val tx = net?.get("tx_bytes")?.takeIf { it.isJsonPrimitive }?.asLong
                            ?: s.get("network_tx_bytes")?.takeIf { it.isJsonPrimitive }?.asLong ?: 0L
                        activity.runOnUiThread { applyStats(mem, cpu, disk, up, rx, tx) }
                    }
                }
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                activity.runOnUiThread { appendLine("[ws error: ${t.message}]") }
            }
        })
    }

    /** Total karakter yang ditampung kotak log sementara sebelum dipotong. */
    private const val LOG_CHARS = 20000
    /** Sisa karakter yang dipertahankan setelah pemotongan. */
    private const val LOG_KEEP = 15000

    private fun appendLine(line: CharSequence) {
        val b = box ?: return
        val sv = b.parent as? ScrollView

        // Putusan diambil SEBELUM teks berubah, dan hanya bila user tidak sedang menggeser.
        val follow = stickToBottom && !userScrolling

        // Potong dulu, baru tambah. Urutan sebaliknya membuat teks sempat meledak
        // ke puluhan ribu karakter, dan re-measure sebesar itu memakan ratusan milidetik
        // tiap baris — log tersendat dan auto-scroll tampak mati.
        if (b.length() + line.length + 1 > LOG_CHARS) {
            val t = b.text
            b.text = t.subSequence(t.length - LOG_KEEP, t.length)
        }

        b.append(line)
        b.append("\n")

        if (sv == null || !follow) return
        stickToBottom = true
        // Clamp ke dasar yang baru setelah tinggi TextView terukur ulang.
        sv.post { sv.scrollTo(0, maxOf(0, b.height - sv.height)) }
    }

    private fun applyStats(mem: Long, cpu: Double, disk: Long, up: Long, rx: Long, tx: Long) {
        val v = stats ?: return
        v.tvCpu.text = String.format("%.2f%%", cpu)
        v.tvMem.text = formatBytes(mem)
        v.tvDisk.text = formatBytes(disk)
        v.tvNetIn.text = formatBytes(rx)
        v.tvNetOut.text = formatBytes(tx)
        v.tvUp.text = fmtUptime(up)
        v.sparkCpu.add(cpu.toFloat())
        v.sparkMem.add(mem.toFloat())
        v.sparkNet.add((rx + tx).toFloat())
    }

    private fun loadAddress(activity: Activity, uuid: String) {
        RetrofitClient.clientApi().getAllocationsRaw(uuid).enqueue(object : Callback<JsonObject> {
            override fun onResponse(c: Call<JsonObject>, r: retrofit2.Response<JsonObject>) {
                val arr = r.body()?.getAsJsonArray("data")
                var addr: String? = null
                if (arr != null) {
                    for (e in arr) {
                        if (!e.isJsonObject) continue
                        val a = e.asJsonObject.get("attributes")
                            ?.takeIf { it.isJsonObject }?.asJsonObject ?: continue
                        val alias = a.get("alias")?.takeIf { it.isJsonPrimitive }?.asString
                        val ip = a.get("ip")?.takeIf { it.isJsonPrimitive }?.asString
                        val port = a.get("port")?.takeIf { it.isJsonPrimitive }?.asInt
                        val host = alias ?: ip ?: continue
                        if (port == null) continue
                        val cur = "$host:$port"
                        if (addr == null) addr = cur
                        val def = a.get("is_default")?.takeIf { it.isJsonPrimitive }?.asBoolean ?: false
                        if (def) { addr = cur; break }
                    }
                }
                val finalAddr = addr ?: "-"
                activity.runOnUiThread { stats?.tvAddr?.text = finalAddr }
            }
            override fun onFailure(c: Call<JsonObject>, t: Throwable) {
                activity.runOnUiThread { stats?.tvAddr?.text = "-" }
            }
        })
    }

    private fun fmtUptime(ms: Long): String {
        if (ms <= 0) return "-"
        var s = ms / 1000
        val d = s / 86400; s %= 86400
        val h = s / 3600; s %= 3600
        val m = s / 60
        return buildString {
            if (d > 0) append("${d}d ")
            if (h > 0 || d > 0) append("${h}h ")
            append("${m}m")
        }.trim()
    }

    fun disconnect() {
        pollRunnable?.let { pollAnchor?.removeCallbacks(it) }
        pollRunnable = null
        pollAnchor = null
        ws?.close(1000, "bye")
        ws = null
        box = null
        stats = null
    }

    private fun findCommandInput(v: View): EditText? {
        if (v is EditText) {
            val h = v.hint?.toString() ?: ""
            if (h.contains("perintah", true) || h.contains("command", true)) return v
        }
        if (v is ViewGroup) {
            for (i in 0 until v.childCount) {
                val r = findCommandInput(v.getChildAt(i))
                if (r != null) return r
            }
        }
        return null
    }

    private fun findSendButton(v: View): View? {
        if (v is TextView && v.text.toString().contains("kirim perintah", true)) return v
        if (v is ViewGroup) {
            for (i in 0 until v.childCount) {
                val r = findSendButton(v.getChildAt(i))
                if (r != null) return r
            }
        }
        return null
    }

    private fun buildStatsPanel(activity: Activity): Pair<LinearLayout, StatsViews> {
        val d = activity.resources.displayMetrics.density
        fun dp(v: Int) = (v * d).toInt()

        val rootPanel = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(10) }
        }

        fun titleTv(t: String, size: Float) = TextView(activity).apply {
            text = t; textSize = size; setTextColor(0xFFCFD8DC.toInt())
        }

        fun cardBox(title: String): Pair<LinearLayout, TextView> {
            val value = TextView(activity).apply {
                textSize = 14f
                setTextColor(Color.WHITE)
                setTypeface(typeface, Typeface.BOLD)
                text = "-"
            }
            val boxL = LinearLayout(activity).apply {
                orientation = LinearLayout.VERTICAL
                setBackgroundColor(0xFF455A64.toInt())
                setPadding(dp(12), dp(10), dp(12), dp(10))
                addView(titleTv(title, 11f))
                addView(value)
            }
            return boxL to value
        }

        fun newRow(): LinearLayout = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(6) }
        }

        fun fillRow(r: LinearLayout, vararg cards: LinearLayout) {
            cards.forEachIndexed { i, c ->
                c.layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    if (i < cards.size - 1) marginEnd = dp(6)
                }
                r.addView(c)
            }
            rootPanel.addView(r)
        }

        val (cAddr, vAddr) = cardBox("Address")
        val (cUp, vUp) = cardBox("Uptime")
        val (cCpu, vCpu) = cardBox("CPU Load")
        val (cMem, vMem) = cardBox("Memory")
        val (cDisk, vDisk) = cardBox("Disk")
        val (cIn, vIn) = cardBox("Network (Inbound)")
        val (cOut, vOut) = cardBox("Network (Outbound)")

        fillRow(newRow(), cAddr, cUp)
        fillRow(newRow(), cCpu, cMem)
        fillRow(newRow(), cDisk, cIn)
        fillRow(newRow(), cOut, LinearLayout(activity))

        fun sparkCard(title: String): Pair<LinearLayout, SparkView> {
            val sv = SparkView(activity)
            val boxL = LinearLayout(activity).apply {
                orientation = LinearLayout.VERTICAL
                setBackgroundColor(0xFF455A64.toInt())
                setPadding(dp(12), dp(10), dp(12), dp(10))
                addView(titleTv(title, 12f))
                addView(sv, LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, dp(80)).apply { topMargin = dp(6) })
            }
            boxL.layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(6) }
            rootPanel.addView(boxL)
            return boxL to sv
        }

        val (_, sCpu) = sparkCard("CPU Load")
        val (_, sMem) = sparkCard("Memory")
        val (_, sNet) = sparkCard("Network")

        return rootPanel to StatsViews(vAddr, vUp, vCpu, vMem, vDisk, vIn, vOut, sCpu, sMem, sNet)
    }
}