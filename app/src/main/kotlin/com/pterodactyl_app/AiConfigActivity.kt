package com.pterodactyl_app

import android.content.Context
import android.os.Bundle
import android.view.View
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.ProgressBar
import android.widget.Spinner
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.pterodactyl_app.model.AiMessage
import com.pterodactyl_app.model.AiRequest
import com.pterodactyl_app.model.AiResponse
import com.pterodactyl_app.model.FileItem
import com.pterodactyl_app.model.FileListData
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.ResponseBody
import retrofit2.Call
import retrofit2.Callback
import retrofit2.Response

/**
 * Bantu bikin file konfigurasi server lewat model AI.
 *
 * Alur: pilih jenis server + nama file + kebutuhan -> minta ke model ->
 * hasil muncul di kotak yang bisa diedit -> simpan langsung ke server lewat
 * endpoint files/write yang sudah dipakai editor file biasa.
 */
class AiConfigActivity : AppCompatActivity() {

    private lateinit var uuid: String
    private lateinit var spGame: Spinner
    private lateinit var etTargetFile: EditText
    private lateinit var etPrompt: EditText
    private lateinit var etResult: EditText
    private lateinit var progress: ProgressBar
    private lateinit var tvStatus: TextView
    private lateinit var tvContext: TextView
    private lateinit var btnGenerate: Button
    private lateinit var btnSave: Button

    /** Isi file yang dibaca dari server, dipakai sebagai konteks prompt. */
    private var serverFileContent: String = ""
    private var serverFileLoaded: String = ""

    /** Path penuh file yang dipilih lewat penjelajah, mis. "/dashboard/play.js". */
    private var selectedPath: String = ""

    /** Jawaban terkumpul lintas putaran lanjutan; dipakai juga sebagai konteks lanjut. */
    private val aiText = StringBuilder()

    /** Batas berapa kali minta sambungan sebelum menyerah. */
    private val MAX_CONTINUATIONS = 6

    private var continuationCount = 0
    private var lastUserPrompt = ""
    private var lastFileName = ""

    // Jenis berkas yang lazim di panel Pterodactyl — termasuk aplikasi Node.js,
    // karena banyak panel dipakai untuk bot/backend, bukan cuma server game.
    private val games = listOf(
        "Node.js — package.json",
        "Node.js — config.json",
        "Node.js — .env",
        "Node.js — index.js (kode)",
        "Node.js — config.js (kode)",
        "Docker / Compose — docker-compose.yml",
        "YAML umum — config.yml",
        "Minecraft (Java) — server.properties",
        "Rust — server.cfg",
        "CS2 / CS:GO — server.cfg",
        "ARK — GameUserSettings.ini",
        "Terraria — serverconfig.txt",
        "Lainnya (isi nama sendiri)"
    )

    private val defaultFiles = mapOf(
        "Node.js — package.json" to "package.json",
        "Node.js — config.json" to "config.json",
        "Node.js — .env" to ".env",
        "Node.js — index.js (kode)" to "index.js",
        "Node.js — config.js (kode)" to "config.js",
        "Docker / Compose — docker-compose.yml" to "docker-compose.yml",
        "YAML umum — config.yml" to "config.yml",
        "Minecraft (Java) — server.properties" to "server.properties",
        "Rust — server.cfg" to "server.cfg",
        "CS2 / CS:GO — server.cfg" to "server.cfg",
        "ARK — GameUserSettings.ini" to "GameUserSettings.ini",
        "Terraria — serverconfig.txt" to "serverconfig.txt",
        "Lainnya (isi nama sendiri)" to ""
    )

    /** Ekstensi -> bahasa, dipakai menyusun aturan format di system prompt. */
    private fun langOf(fileName: String): String {
        val n = fileName.lowercase()
        return when {
            n.endsWith(".json") -> "JSON"
            n.endsWith(".js") || n.endsWith(".mjs") || n.endsWith(".cjs") -> "JavaScript (Node.js)"
            n.endsWith(".ts") -> "TypeScript"
            n.endsWith(".yml") || n.endsWith(".yaml") -> "YAML"
            n.endsWith(".env") || n.startsWith(".env") -> "dotenv (.env)"
            n.endsWith(".ini") -> "INI"
            n.endsWith(".properties") -> "Java .properties"
            n.endsWith(".cfg") || n.endsWith(".conf") -> "config teks"
            n.endsWith(".toml") -> "TOML"
            n.endsWith(".xml") -> "XML"
            n.endsWith(".sh") -> "shell script"
            else -> "teks biasa"
        }
    }

    /** Aturan format spesifik per bahasa, supaya model tidak mencampur sintaks. */
    private fun formatRule(lang: String): String = when (lang) {
        "JSON" -> "Keluaran HARUS JSON valid. Tanpa komentar, tanpa koma menggantung."
        "JavaScript (Node.js)" ->
            "Keluaran HARUS JavaScript valid untuk Node.js. Gunakan module.exports atau " +
            "export sesuai gaya file lama. Tanpa sintaks browser (window, document)."
        "TypeScript" -> "Keluaran HARUS TypeScript valid. Sertakan tipe yang jelas."
        "YAML" ->
            "Keluaran HARUS YAML valid. Indentasi 2 spasi, tanpa tab, tanpa karakter liar."
        "dotenv (.env)" ->
            "Format KEY=value satu per baris. Tanpa tanda kutip kecuali nilai berspasi. " +
            "Jangan pernah menulis nilai rahasia sungguhan — pakai placeholder."
        "INI" -> "Format [section] lalu key=value. Tanpa koma di akhir baris."
        "Java .properties" -> "Format key=value satu per baris. Tanpa tanda kutip."
        "TOML" -> "Keluaran HARUS TOML valid. Section memakai [section]."
        "XML" -> "Keluaran HARUS XML valid dengan satu root element."
        "shell script" -> "Keluaran HARUS shell script valid. Sertakan shebang bila perlu."
        else -> "Ikuti format yang benar-benar dipakai file itu."
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Insets.edgeToEdge(this)
        setContentView(R.layout.activity_ai_config)

        uuid = intent.getStringExtra("server_uuid") ?: ""
        spGame = findViewById(R.id.spGame)
        etTargetFile = findViewById(R.id.etTargetFile)
        etPrompt = findViewById(R.id.etAiPrompt)
        etResult = findViewById(R.id.etAiResult)
        progress = findViewById(R.id.progressAi)
        tvStatus = findViewById(R.id.tvAiStatus)
        tvContext = findViewById(R.id.tvAiContext)
        btnGenerate = findViewById(R.id.btnAiGenerate)
        btnSave = findViewById(R.id.btnAiSave)

        Insets.padForInsets(findViewById(R.id.rootAi))

        spGame.adapter = ArrayAdapter(
            this, android.R.layout.simple_spinner_dropdown_item, games)
        spGame.setSelection(0, false)

        spGame.onItemSelectedListener = object :
            android.widget.AdapterView.OnItemSelectedListener {
            override fun onItemSelected(
                parent: android.widget.AdapterView<*>?, v: View?, pos: Int, id: Long
            ) {
                etTargetFile.setText(defaultFiles[games[pos]] ?: "config.txt")
            }
            override fun onNothingSelected(parent: android.widget.AdapterView<*>?) {}
        }

        findViewById<Button>(R.id.btnAiBack).setOnClickListener { finish() }
        findViewById<Button>(R.id.btnAiSettings).setOnClickListener {
            startActivity(android.content.Intent(this, AiSettingsActivity::class.java))
        }
        findViewById<Button>(R.id.btnAiCopy).setOnClickListener {
            val text = etResult.text.toString()
            if (text.isBlank()) { toast("Belum ada hasil"); return@setOnClickListener }
            val cm = getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
            @Suppress("UsePropertyAccessSyntax")
            cm.setPrimaryClip(android.content.ClipData.newPlainText("konfigurasi", text))
            toast("Disalin")
        }

        btnGenerate.setOnClickListener { generate() }
        btnSave.setOnClickListener { saveToServer() }
        findViewById<Button>(R.id.btnAiRead).setOnClickListener { pickFileFromServer() }

        if (!AiConfig.isConfigured(this)) {
            tvStatus.text = "API key belum diisi. Buka ⚙ untuk mengatur."
        }
    }

    override fun onResume() {
        super.onResume()
        // Kembali dari layar pengaturan: beri tahu bila key sudah masuk.
        if (AiConfig.isConfigured(this) && tvStatus.text.startsWith("API key belum")) {
            tvStatus.text = "Siap. Model: ${AiConfig.model(this)}"
        }
    }

    private fun systemPrompt(fileName: String): String {
        val lang = langOf(fileName)
        return """
            Kamu adalah asisten konfigurasi yang menulis ISI FILE untuk server Pterodactyl.

            File target: "$fileName"
            Bahasa/format yang dituntut: $lang
            ${formatRule(lang)}

            Aturan wajib:
            - Balas HANYA isi file. Tanpa penjelasan, tanpa markdown, tanpa pagar kode.
            - Jangan pernah mengarang nama kunci, opsi, atau fungsi yang tidak ada.
            - Nilai harus aman untuk produksi, jangan eksperimental.
            - Bila isi file lama diberikan, PERTAHANKAN semua isi yang tidak diminta
              untuk diubah. Jangan menghapus setting atau fungsi yang sudah ada.
            - Bila menambah baris, taruh di tempat yang rapi sesuai struktur file.
        """.trimIndent()
    }

    /**
     * Telusuri file di server lalu pilih satu. Ini menghindari user menebak path:
     * endpoint files/contents balas 500 bila file tidak ada atau path salah bentuk.
     */
    private fun pickFileFromServer() {
        progress.visibility = View.VISIBLE
        RetrofitClient.clientApi().listFiles(uuid, "/")
            .enqueue(object : Callback<FileListData> {
                override fun onResponse(c: Call<FileListData>, r: Response<FileListData>) {
                    progress.visibility = View.GONE
                    if (!r.isSuccessful || r.body() == null) {
                        if (!r.isSuccessful && handleApiError(r.code())) return
                        toast("Gagal membaca daftar file (HTTP ${r.code()})")
                        return
                    }
                    val entries = r.body()!!.data.map { it.attributes }
                    showBrowseDialog("/", entries)
                }

                override fun onFailure(c: Call<FileListData>, t: Throwable) {
                    progress.visibility = View.GONE
                    toast("Error: ${t.message}")
                }
            })
    }

    private fun showBrowseDialog(dir: String, entries: List<FileItem>) {
        val labels = entries.map { f ->
            if (f.isDir) "[DIR]  ${f.name}"
            else "[FILE] ${f.name}  (${formatBytes(f.size)})"
        }.toTypedArray()

        android.app.AlertDialog.Builder(this)
            .setTitle(dir)
            .setItems(labels) { _, i ->
                val f = entries[i]
                if (f.isDir) {
                    val nextDir = joinPath(dir, f.name)
                    if (nextDir.count { it == '/' } > MAX_DEPTH) {
                        toast("Terlalu dalam, kembali ke root dulu")
                        return@setItems
                    }
                    loadDir(nextDir)
                } else {
                    val fullPath = joinPath(dir, f.name)
                    selectedPath = fullPath
                    etTargetFile.setText(f.name)
                    readPathFromServer(fullPath)
                }
            }
            .setNeutralButton("Root") { _, _ -> loadDir("/") }
            .setNegativeButton("Batal", null)
            .show()
    }

    private fun loadDir(dir: String) {
        progress.visibility = View.VISIBLE
        RetrofitClient.clientApi().listFiles(uuid, dir)
            .enqueue(object : Callback<FileListData> {
                override fun onResponse(c: Call<FileListData>, r: Response<FileListData>) {
                    progress.visibility = View.GONE
                    if (!r.isSuccessful || r.body() == null) {
                        if (!r.isSuccessful && handleApiError(r.code())) return
                        toast("Gagal membuka $dir (HTTP ${r.code()})")
                        return
                    }
                    showBrowseDialog(dir, r.body()!!.data.map { it.attributes })
                }

                override fun onFailure(c: Call<FileListData>, t: Throwable) {
                    progress.visibility = View.GONE
                    toast("Error: ${t.message}")
                }
            })
    }

    /**
     * Ambil isi file dari server lewat endpoint files/contents yang sudah dipakai
     * editor file. Isinya disimpan sebagai konteks dan disuntikkan ke prompt,
     * supaya model mengubah setting yang ada, bukan membuat dari nol.
     *
     * Path penuh dipakai apa adanya. Versi sebelumnya hanya memakai nama file
     * sehingga file di dalam folder selalu dibaca sebagai "/nama.js" dan panel
     * membalas 500 karena path itu tidak ada di root.
     */
    private fun readPathFromServer(path: String) {
        if (path.isEmpty()) { toast("Nama file belum diisi"); return }

        progress.visibility = View.VISIBLE
        tvContext.setTextColor(0xFF757575.toInt())
        tvContext.text = "Membaca $path ..."

        RetrofitClient.clientApi().fileContents(uuid, path)
            .enqueue(object : Callback<ResponseBody> {
                override fun onResponse(
                    c: Call<ResponseBody>, r: Response<ResponseBody>
                ) {
                    progress.visibility = View.GONE
                    if (!r.isSuccessful) {
                        if (handleApiError(r.code())) return
                        if (r.code() == 404) {
                            serverFileContent = ""
                            serverFileLoaded = ""
                            tvContext.setTextColor(0xFF757575.toInt())
                            tvContext.text =
                                "File $path belum ada di server. AI akan membuat baru."
                        } else {
                            tvContext.setTextColor(0xFFD32F2F.toInt())
                            tvContext.text = when (r.code()) {
                                500 -> "Gagal baca (HTTP 500). Panel gagal membuka file ini — " +
                                        "pastikan path-nya benar dan file tidak terkunci proses lain. " +
                                        "Coba tombol PILIH & BACA FILE."
                                403 -> "Gagal baca (HTTP 403). Akun tidak punya izin file.read."
                                else -> "Gagal baca (HTTP ${r.code()})"
                            }
                        }
                        return
                    }
                    val body = r.body()?.string() ?: ""
                    if (body.isBlank()) {
                        serverFileContent = ""
                        serverFileLoaded = ""
                        tvContext.setTextColor(0xFF757575.toInt())
                        tvContext.text = "File kosong. AI akan membuat dari nol."
                        return
                    }
                    // Batasi supaya prompt tidak meledak; file konfigurasi jarang
                    // melebihi ini, dan model punya batas konteks.
                    val clipped = if (body.length > MAX_CONTEXT) {
                        body.substring(0, MAX_CONTEXT) + "\n... (dipotong)"
                    } else body
                    serverFileContent = clipped
                    serverFileLoaded = path
                    tvContext.setTextColor(0xFF4CAF50.toInt())
                    tvContext.text =
                        "Terbaca: $path (${body.length} karakter). " +
                        "AI akan mempertahankan setting yang tidak diubah."
                }

                override fun onFailure(c: Call<ResponseBody>, t: Throwable) {
                    progress.visibility = View.GONE
                    tvContext.setTextColor(0xFFD32F2F.toInt())
                    tvContext.text = "Error: ${t.message}"
                }
            })
    }

    private val MAX_CONTEXT = 6000
    private val MAX_DEPTH = 5

    private fun generate() {
        if (!AiConfig.isConfigured(this)) {
            toast("Isi API key dulu lewat tombol ⚙")
            startActivity(android.content.Intent(this, AiSettingsActivity::class.java))
            return
        }
        val fileName = etTargetFile.text.toString().trim()
        if (fileName.isEmpty()) { toast("Nama file belum diisi"); return }
        val kebutuhan = etPrompt.text.toString().trim()

        // Path yang dibaca lewat penjelajah dipakai sebagai acuan konteks.
        // Bila user mengetik nama file lain secara manual, konteks lama diabaikan.
        val contextKey = if (selectedPath.isNotEmpty()) selectedPath else "/$fileName"

        // Susun pesan user: kebutuhan + isi file lama bila sudah dibaca.
        val pesanUser = buildString {
            if (kebutuhan.isEmpty()) {
                append("Buat konfigurasi standar yang aman.")
            } else {
                append(kebutuhan)
            }
            if (serverFileContent.isNotEmpty() && serverFileLoaded == contextKey) {
                append("\n\n=== ISI $contextKey SAAT INI DI SERVER ===\n")
                append(serverFileContent)
                append("\n=== AKHIR ISI FILE ===\n")
                append("Ubah sesuai kebutuhan di atas. Pertahankan semua bagian ")
                append("yang tidak disebut.")
            }
        }

        progress.visibility = View.VISIBLE
        btnGenerate.isEnabled = false
        btnSave.isEnabled = false
        etResult.setText("")
        aiText.setLength(0)
        continuationCount = 0
        lastUserPrompt = pesanUser
        lastFileName = fileName
        tvStatus.text = "Meminta ke ${AiConfig.model(this)} ..."
        requestChunk()
    }

    private fun requestChunk() {
        val request = AiRequest(
            model = AiConfig.model(this),
            messages = buildList {
                add(AiMessage("system", systemPrompt(lastFileName)))
                add(AiMessage("user", lastUserPrompt))
                // Putaran lanjutan: sertakan yang sudah dihasilkan agar model
                // melanjutkan dari titik terakhir, bukan mengulang dari awal.
                    if (aiText.isNotEmpty()) {
                    add(AiMessage("assistant", aiText.toString()))
                    add(AiMessage("user",
                        "Jawaban sebelumnya terpotong. Lanjutkan TEPAT dari karakter " +
                        "terakhir. Jangan mengulang bagian yang sudah ada, jangan " +
                        "menambahkan penjelasan, lanjutkan langsung isi file."))
                }
            }
        )

        AiConfig.api(this).chat("Bearer ${AiConfig.apiKey(this)}", body = request)
            .enqueue(object : Callback<AiResponse> {
                override fun onResponse(c: Call<AiResponse>, r: Response<AiResponse>) {
                    if (!r.isSuccessful) {
                        progress.visibility = View.GONE
                        btnGenerate.isEnabled = true
                        btnSave.isEnabled = true
                        val detail = r.errorBody()?.string()?.take(300)
                        tvStatus.text = "Gagal (HTTP ${r.code()})"
                        tvStatus.setTextColor(0xFFD32F2F.toInt())
                        if (r.code() == 401) toast("API key ditolak (401)")
                        else toast(detail ?: "Gagal (HTTP ${r.code()})")
                        return
                    }

                    val body = r.body()
                    if (body?.error != null && body.error.message.isNotBlank()) {
                        progress.visibility = View.GONE
                        btnGenerate.isEnabled = true
                        btnSave.isEnabled = true
                        tvStatus.text = "Error: ${body.error.message}"
                        tvStatus.setTextColor(0xFFD32F2F.toInt())
                        return
                    }

                    val choice = body?.choices?.firstOrNull()
                    val chunk = choice?.message?.content
                    if (chunk.isNullOrBlank()) {
                        finishGeneration(truncated = false)
                        return
                    }

                    // Sambungan tidak boleh dibungkus pagar sendiri di tengah file.
                    aiText.append(stripFences(chunk))

                    etResult.setText(aiText.toString())
                    etResult.setSelection(etResult.text.length)

                    if (choice.finishReason == "length" &&
                        continuationCount < MAX_CONTINUATIONS
                    ) {
                        continuationCount++
                        tvStatus.setTextColor(0xFFE65100.toInt())
                        tvStatus.text = "Jawaban terpotong — meminta sambungan " +
                                "($continuationCount/$MAX_CONTINUATIONS)..."
                        requestChunk()
                    } else {
                        finishGeneration(
                            truncated = choice.finishReason == "length"
                        )
                    }
                }

                override fun onFailure(c: Call<AiResponse>, t: Throwable) {
                    progress.visibility = View.GONE
                    btnGenerate.isEnabled = true
                    btnSave.isEnabled = true
                    tvStatus.text = "Error: ${t.message}"
                    tvStatus.setTextColor(0xFFD32F2F.toInt())
                }
            })
    }

    private fun finishGeneration(truncated: Boolean) {
        progress.visibility = View.GONE
        btnGenerate.isEnabled = true
        btnSave.isEnabled = true
        etResult.setText(aiText.toString())
        etResult.setSelection(etResult.text.length)

        if (truncated) {
            tvStatus.text = "MASIH TERPOTONG setelah $MAX_CONTINUATIONS sambungan. " +
                    "Perkecil permintaan atau bagi file menjadi beberapa bagian."
            tvStatus.setTextColor(0xFFD32F2F.toInt())
            toast("Masih terpotong setelah beberapa sambungan")
        } else {
            tvStatus.text = "Selesai (${aiText.length} karakter, " +
                    "$continuationCount sambungan). Periksa sebelum disimpan."
            tvStatus.setTextColor(0xFF4CAF50.toInt())
        }
    }

    /**
     * Model kadang membungkus jawaban dengan pagar kode meski sudah dilarang.
     *
     * Versi lama memotong dari backtick pertama sampai terakhir. Itu menghapus
     * hampir seluruh isi file JavaScript yang memakai template string (`...`),
     * karena backtick memang bagian sah dari kodenya.
     *
     * Sekarang hanya pagar di AWAL dan AKHIR yang dibuang, dan hanya bila
     * keduanya memang ada sebagai baris tersendiri.
     */
    private fun stripFences(s: String): String {
        val lines = s.trim().lines().toMutableList()
        if (lines.isEmpty()) return s.trim()

        // Buang baris pagar pembuka: ``` atau ```js atau ```javascript
        if (lines.first().trimStart().startsWith("```")) {
            lines.removeAt(0)
        }
        // Buang baris pagar penutup, hanya bila baris terakhir memang pagar.
        if (lines.isNotEmpty() && lines.last().trim().matches(Regex("^`{3,}\\s*$"))) {
            lines.removeAt(lines.size - 1)
        }
        return lines.joinToString("\n").trim()
    }

    private fun saveToServer() {
        val content = etResult.text.toString()
        if (content.isBlank()) { toast("Belum ada konfigurasi untuk disimpan"); return }
        val fileName = etTargetFile.text.toString().trim()
        if (fileName.isEmpty()) { toast("Nama file kosong"); return }

        // Simpan ke path yang benar-benar dipilih lewat penjelajah. Sebelumnya
        // selalu menulis ke "/$fileName", sehingga file di dalam folder tertulis
        // ke root — nama sama, lokasi salah, file asli tidak tersentuh.
        val target = if (selectedPath.isNotEmpty()) selectedPath else "/$fileName"

        android.app.AlertDialog.Builder(this)
            .setTitle("Timpa \"$target\"?")
            .setMessage("Isi $target di server akan diganti dengan hasil ini. " +
                    "Tidak bisa dibatalkan.")
            .setPositiveButton("Simpan") { _, _ ->
                progress.visibility = View.VISIBLE
                RetrofitClient.clientApi().writeFile(
                    uuid, target, content.toRequestBody("text/plain".toMediaType())
                ).enqueue(object : Callback<ResponseBody> {
                    override fun onResponse(c: Call<ResponseBody>, r: Response<ResponseBody>) {
                        progress.visibility = View.GONE
                        if (r.isSuccessful || r.code() == 204) {
                            toast("Tersimpan: $target")
                            tvStatus.text = "Tersimpan ke $target"
                            tvStatus.setTextColor(0xFF4CAF50.toInt())
                        } else {
                            if (handleApiError(r.code())) return
                            toast("Gagal simpan (HTTP ${r.code()})")
                        }
                    }

                    override fun onFailure(c: Call<ResponseBody>, t: Throwable) {
                        progress.visibility = View.GONE
                        toast("Error: ${t.message}")
                    }
                })
            }
            .setNegativeButton("Batal", null)
            .show()
    }
}
