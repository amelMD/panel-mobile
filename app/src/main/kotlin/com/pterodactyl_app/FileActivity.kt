package com.pterodactyl_app

import android.app.AlertDialog
import android.content.Context
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.pterodactyl_app.adapter.TwoLineAdapter
import com.pterodactyl_app.model.DeleteBody
import com.pterodactyl_app.model.FileItem
import com.pterodactyl_app.model.FileListData
import com.pterodactyl_app.model.FolderBody
import com.pterodactyl_app.model.RootFilesBody
import com.pterodactyl_app.model.SignedUrlData
import com.pterodactyl_app.model.RenameBody
import com.pterodactyl_app.model.RenameEntry

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.ResponseBody
import retrofit2.Call
import retrofit2.Callback
import retrofit2.Response

class FileActivity : AppCompatActivity() {

    private lateinit var uuid: String
    private var dir = "/"
    private var selecting = false
    private val selected = mutableSetOf<String>()
    private val pendingMove = mutableListOf<String>()
    private lateinit var layPaste: LinearLayout

    private var currentFiles: List<FileItem> = emptyList()
    private lateinit var tvPath: TextView
    private lateinit var progress: ProgressBar
    private lateinit var tvEmpty: TextView
    private lateinit var layNormal: LinearLayout
    private lateinit var laySelect: LinearLayout
    private val adapter = TwoLineAdapter()

    private val pickFile = registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) startUpload(uri)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Insets.edgeToEdge(this)
        setContentView(R.layout.activity_files)
        ServerTabs.install(this, "files")

        // Padding insets di wrapper ServerTabs supaya tab bar turun dari status bar
        // dan bar aksi bawah tidak ketiban navigation bar.
        Insets.padForInsets(
            findViewById<android.view.ViewGroup>(android.R.id.content).getChildAt(0))

        uuid = intent.getStringExtra("server_uuid") ?: ""
        tvPath = findViewById(R.id.tvPath)
        progress = findViewById(R.id.progressBar)
        tvEmpty = findViewById(R.id.tvEmpty)
        layNormal = findViewById(R.id.layNormal)
        laySelect = findViewById(R.id.laySelect)
        layPaste = findViewById(R.id.layPaste)


        val rv = findViewById<RecyclerView>(R.id.rv)
        rv.layoutManager = LinearLayoutManager(this)
        rv.adapter = adapter

        findViewById<Button>(R.id.btnUp).setOnClickListener { goUp() }
        findViewById<Button>(R.id.btnNewFolder).setOnClickListener { dialogCreate(true) }
        findViewById<Button>(R.id.btnNewFile).setOnClickListener { dialogCreate(false) }
        findViewById<Button>(R.id.btnUpload).setOnClickListener { pickFile.launch("*/*") }

        findViewById<Button>(R.id.btnSelect).setOnClickListener {
            selecting = true
            selected.clear()
            layNormal.visibility = View.GONE
            laySelect.visibility = View.VISIBLE
            refreshList()
        }
        findViewById<Button>(R.id.btnCancelSelect).setOnClickListener { exitSelect() }
        findViewById<Button>(R.id.btnSelectAll).setOnClickListener {
            if (selected.size == currentFiles.size) selected.clear()
            else { selected.clear(); selected.addAll(currentFiles.map { it.name }) }
            refreshList()
        }
        findViewById<Button>(R.id.btnDeleteSel).setOnClickListener {
            if (selected.isEmpty()) { toast("Pilih file/folder dulu"); return@setOnClickListener }
            confirmDeleteSelected()
        }
        findViewById<Button>(R.id.btnArchive).setOnClickListener {
            if (selected.isEmpty()) { toast("Pilih file/folder dulu"); return@setOnClickListener }
            compress(selected.toList())
        }
        findViewById<Button>(R.id.btnDownloadSel).setOnClickListener {
            val files = currentFiles.filter { selected.contains(it.name) && !it.isDir }
            if (files.isEmpty()) { toast("Tidak ada FILE terpilih (folder tidak bisa download)"); return@setOnClickListener }
            files.forEach { download(it.name) }
            exitSelect()
        }
        findViewById<Button>(R.id.btnMoveSel).setOnClickListener {
            if (selected.isEmpty()) { toast("Pilih file/folder dulu"); return@setOnClickListener }
            pendingMove.clear()
            pendingMove.addAll(selected.map { joinPath(dir, it) })
            exitSelect()
            updatePasteBar()
            toast("Buka folder tujuan, lalu ketuk TEMPEL DI SINI")
        }
        findViewById<Button>(R.id.btnPaste).setOnClickListener { pasteHere() }
        findViewById<Button>(R.id.btnCancelMove).setOnClickListener {
            pendingMove.clear()
            updatePasteBar()
        }


        adapter.onClick = { item ->
            val f = item.tag as FileItem
            if (selecting) {
                if (!selected.remove(f.name)) selected.add(f.name)
                refreshList()
            } else {
                val path = joinPath(dir, f.name)
                if (f.isDir) { dir = path; load() } else viewFile(path)
            }
        }

        adapter.onLongClick = longClick@{ item ->
            if (selecting) return@longClick

            val f = item.tag as FileItem
            val actions = mutableListOf<Pair<String, () -> Unit>>()
            if (!f.isDir) {
                actions.add("Lihat isi" to { viewFile(joinPath(dir, f.name)) })
                actions.add("Edit file" to { editFile(joinPath(dir, f.name)) })
                actions.add("Download" to { download(f.name) })
                if (isArchive(f.name)) actions.add("Ekstrak di sini" to { decompress(f.name) })
            }
            actions.add("Ganti nama" to { renameDialog(f) })
            actions.add("Pindahkan" to {
                pendingMove.clear()
                pendingMove.add(joinPath(dir, f.name))
                updatePasteBar()
                toast("Buka folder tujuan, lalu ketuk TEMPEL DI SINI")
            })
            actions.add("Arsipkan (compress)" to { compress(listOf(f.name)) })
            // Folder juga bisa dihapus — API panel sama-sama menerima direktori di array `files`.
            actions.add((if (f.isDir) "Hapus folder" else "Hapus file") to { confirmDelete(f.name) })

            AlertDialog.Builder(this).setTitle(f.name)
                .setItems(actions.map { it.first }.toTypedArray()) { _, i -> actions[i].second() }
                .show()
        }
        installBackHandler()
        load()
    }

    private fun installBackHandler() {
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                when {
                    selecting -> exitSelect()
                    dir != "/" -> goUp()
                    else -> {
                        // Matikan callback dulu supaya tidak berputar ke diri sendiri,
                        // lalu teruskan ke perilaku bawaan (tutup activity).
                        isEnabled = false
                        onBackPressedDispatcher.onBackPressed()
                    }
                }
            }
        })
    }

    private fun exitSelect() {
        selecting = false
        selected.clear()
        layNormal.visibility = View.VISIBLE
        laySelect.visibility = View.GONE
        refreshList()
    }

    private fun goUp() { dir = parentPath(dir); load() }

    private fun isArchive(name: String): Boolean {
        val n = name.lowercase()
        return n.endsWith(".zip") || n.endsWith(".tar") || n.endsWith(".gz") ||
                n.endsWith(".tgz") || n.endsWith(".bz2") || n.endsWith(".xz") ||
                n.endsWith(".rar") || n.endsWith(".7z")
    }

    private fun load() {
        tvPath.text = dir
        progress.visibility = View.VISIBLE
        tvEmpty.visibility = View.GONE
        RetrofitClient.clientApi().listFiles(uuid, dir).enqueue(object : Callback<FileListData> {
            override fun onResponse(c: Call<FileListData>, r: Response<FileListData>) {
                progress.visibility = View.GONE
                if (r.isSuccessful && r.body() != null) {
                    currentFiles = r.body()!!.data.map { it.attributes }.sortedByDescending { it.isDir }
                    refreshList()
                } else {
                    if (handleApiError(r.code())) return
                    toast("Gagal memuat file (HTTP ${r.code()})")
                }
            }
            override fun onFailure(c: Call<FileListData>, t: Throwable) {
                progress.visibility = View.GONE
                toast("Error: ${t.message}")
            }
        })
    }

    private fun refreshList() {
        adapter.submit(currentFiles.map { f ->
            val mark = if (selecting) (if (selected.contains(f.name)) "✔ " else "☐ ") else ""
            TwoLineAdapter.Item(
                mark + (if (f.isDir) "[DIR]  " else "[FILE] ") + f.name,
                if (f.isDir) "folder • ketuk untuk masuk" else formatBytes(f.size), f)
        })
        tvEmpty.visibility = if (currentFiles.isEmpty()) View.VISIBLE else View.GONE
    }

    // ===== UPLOAD =====
    private fun startUpload(uri: Uri) {
        val bytes = try {
            contentResolver.openInputStream(uri)?.use { it.readBytes() }
        } catch (e: Exception) { null }
        if (bytes == null) { toast("Gagal membaca file di HP"); return }
        val name = queryName(uri)
        progress.visibility = View.VISIBLE
        RetrofitClient.clientApi().getUploadUrl(uuid).enqueue(object : Callback<SignedUrlData> {
            override fun onResponse(c: Call<SignedUrlData>, r: Response<SignedUrlData>) {
                val url = r.body()?.attributes?.url
                if (!r.isSuccessful || url == null) {
                    progress.visibility = View.GONE
                    if (handleApiError(r.code())) return
                    toast("Gagal ambil URL upload (HTTP ${r.code()})")
                    return
                }
                val part = MultipartBody.Part.createFormData(
                    "files", name, bytes.toRequestBody("application/octet-stream".toMediaType()))
                RetrofitClient.clientApi().uploadToUrl(url, part)
                    .enqueue(object : Callback<ResponseBody> {
                        override fun onResponse(c2: Call<ResponseBody>, r2: Response<ResponseBody>) {
                            progress.visibility = View.GONE
                            if (r2.isSuccessful) { toast("Upload berhasil: $name"); load() }
                            else {
                                if (handleApiError(r2.code())) return
                                toast("Upload gagal (HTTP ${r2.code()})")
                            }
                        }
                        override fun onFailure(c2: Call<ResponseBody>, t: Throwable) {
                            progress.visibility = View.GONE
                            toast("Upload error: ${t.message}")
                        }
                    })
            }
            override fun onFailure(c: Call<SignedUrlData>, t: Throwable) {
                progress.visibility = View.GONE
                toast("Error: ${t.message}")
            }
        })
    }

    private fun queryName(uri: Uri): String {
        var name = "upload-" + System.currentTimeMillis()
        try {
            contentResolver.query(uri, null, null, null, null)?.use { cur ->
                val idx = cur.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0 && cur.moveToFirst()) name = cur.getString(idx) ?: name
            }
        } catch (e: Exception) { }
        return name
    }

    // ===== EKSTRAK & ARSIP =====
    private fun decompress(name: String) {
        progress.visibility = View.VISIBLE
        toast("Mengekstrak $name ...")
        RetrofitClient.clientApi().decompress(uuid, RootFilesBody(dir, listOf(name)))
            .enqueue(object : Callback<ResponseBody> {
                override fun onResponse(c: Call<ResponseBody>, r: Response<ResponseBody>) {
                    progress.visibility = View.GONE
                    if (r.isSuccessful || r.code() == 204) { toast("Ekstrak selesai"); load() }
                    else {
                        if (handleApiError(r.code())) return
                        toast("Ekstrak gagal (HTTP ${r.code()}) — format mungkin tidak didukung")
                    }
                }
                override fun onFailure(c: Call<ResponseBody>, t: Throwable) {
                    progress.visibility = View.GONE
                    toast("Error: ${t.message}")
                }
            })
    }

    private fun compress(names: List<String>) {
        progress.visibility = View.VISIBLE
        toast("Membungkus ${names.size} item...")
        RetrofitClient.clientApi().compress(uuid, RootFilesBody(dir, names))
            .enqueue(object : Callback<ResponseBody> {
                override fun onResponse(c: Call<ResponseBody>, r: Response<ResponseBody>) {
                    progress.visibility = View.GONE
                    if (r.isSuccessful || r.code() == 204) {
                        toast("Arsip dibuat: archive-*.tar.gz")
                        exitSelect()
                        load()
                    } else {
                        if (handleApiError(r.code())) return
                        toast("Compress gagal (HTTP ${r.code()})")
                    }
                }
                override fun onFailure(c: Call<ResponseBody>, t: Throwable) {
                    progress.visibility = View.GONE
                    toast("Error: ${t.message}")
                }
            })
    }

    // ===== DOWNLOAD =====
    private fun download(name: String) {
        progress.visibility = View.VISIBLE
        RetrofitClient.clientApi().getDownloadUrl(uuid, joinPath(dir, name))
            .enqueue(object : Callback<SignedUrlData> {
                override fun onResponse(c: Call<SignedUrlData>, r: Response<SignedUrlData>) {
                    progress.visibility = View.GONE
                    val url = r.body()?.attributes?.url
                    if (!r.isSuccessful || url == null) {
                        if (handleApiError(r.code())) return
                        toast("Gagal ambil link download (HTTP ${r.code()})")
                        return
                    }
                    downloadViaManager(url, name)
                }
                override fun onFailure(c: Call<SignedUrlData>, t: Throwable) {
                    progress.visibility = View.GONE
                    toast("Error: ${t.message}")
                }
            })
    }

    private fun downloadViaManager(url: String, name: String) {
        try {
            val dm = getSystemService(Context.DOWNLOAD_SERVICE) as android.app.DownloadManager
            val req = android.app.DownloadManager.Request(Uri.parse(url))
                .setTitle(name)
                .setDescription("Download dari server")
                .setNotificationVisibility(
                    android.app.DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            dm.enqueue(req)
            toast("Download dimulai: $name (lihat notifikasi)")
        } catch (e: Exception) {
            startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, Uri.parse(url)))
        }
    }

    // ===== RENAME & PINDAH =====
    private fun rel(p: String): String = p.trimStart('/')

    private fun updatePasteBar() {
        layPaste.visibility = if (pendingMove.isEmpty()) View.GONE else View.VISIBLE
        findViewById<Button>(R.id.btnPaste).text =
            "TEMPEL DI SINI (${pendingMove.size} item)"
    }

    private fun renameDialog(f: FileItem) {
        val et = EditText(this).apply { setText(f.name) }
        AlertDialog.Builder(this).setTitle("Ganti nama: " + f.name)
            .setView(et)
            .setPositiveButton("Simpan") { _, _ ->
                val newName = et.text.toString().trim()
                if (newName.isEmpty() || newName.contains("/")) {
                    toast("Nama tidak boleh kosong atau mengandung /")
                    return@setPositiveButton
                }
                if (newName == f.name) return@setPositiveButton
                doRename(listOf(RenameEntry(
                    rel(joinPath(dir, f.name)), rel(joinPath(dir, newName)))))
            }
            .setNegativeButton("Batal", null).show()
    }

    private fun pasteHere() {
        val entries = pendingMove.map { src ->
            val name = src.substringAfterLast('/')
            RenameEntry(rel(src), rel(joinPath(dir, name)))
        }.filter { it.from != it.to }
        pendingMove.clear()
        updatePasteBar()
        if (entries.isEmpty()) { toast("Tujuan sama dengan asal"); return }
        doRename(entries)
    }

    private fun doRename(entries: List<RenameEntry>) {
        progress.visibility = View.VISIBLE
        RetrofitClient.clientApi().renameFiles(uuid, RenameBody("/", entries))
            .enqueue(object : Callback<ResponseBody> {
                override fun onResponse(c: Call<ResponseBody>, r: Response<ResponseBody>) {
                    progress.visibility = View.GONE
                    if (r.isSuccessful || r.code() == 204) { toast("Berhasil"); load() }
                    else {
                        if (handleApiError(r.code())) return
                        val sebab = when (r.code()) {
                            404 -> "path asal tidak ditemukan di panel"
                            405 -> "panel menolak metode PUT (rename tidak didukung)"
                            422 -> "nama dipakai / isian tidak valid"
                            403 -> "akun tidak punya izin files.update"
                            else -> "cek nama tujuan"
                        }
                        toast("Gagal (HTTP ${r.code()}) — $sebab")
                    }
                }
                override fun onFailure(c: Call<ResponseBody>, t: Throwable) {
                    progress.visibility = View.GONE
                    toast("Error: ${t.message}")
                }
            })
    }


    // ===== LAMA (view/edit/buat/hapus) =====
    private fun viewFile(path: String) {
        progress.visibility = View.VISIBLE
        RetrofitClient.clientApi().fileContents(uuid, path).enqueue(object : Callback<ResponseBody> {
            override fun onResponse(c: Call<ResponseBody>, r: Response<ResponseBody>) {
                progress.visibility = View.GONE
                if (!r.isSuccessful) {
                    if (handleApiError(r.code())) return
                    if (r.code() == 500 || r.code() == 502) {
                        toast("Ternyata folder — membuka isinya")
                        dir = path
                        load()
                        return
                    }
                    toast("Gagal membaca file (HTTP ${r.code()})")
                    return
                }
                val content = r.body()?.string() ?: ""
                val tv = TextView(this@FileActivity).apply {
                    text = content; setTextIsSelectable(true); setPadding(32, 32, 32, 32); textSize = 12f
                }
                val scroll = android.widget.ScrollView(this@FileActivity).apply { addView(tv) }
                AlertDialog.Builder(this@FileActivity)
                    .setTitle(path.substringAfterLast('/'))
                    .setView(scroll)
                    .setPositiveButton("Tutup", null)
                    .setNegativeButton("Edit") { _, _ -> editFile(path) }
                    .show()
            }
            override fun onFailure(c: Call<ResponseBody>, t: Throwable) {
                progress.visibility = View.GONE
                toast("Error: ${t.message}")
            }
        })
    }

    private fun editFile(path: String) {
        progress.visibility = View.VISIBLE
        RetrofitClient.clientApi().fileContents(uuid, path).enqueue(object : Callback<ResponseBody> {
            override fun onResponse(c: Call<ResponseBody>, r: Response<ResponseBody>) {
                progress.visibility = View.GONE
                if (!r.isSuccessful) {
                    if (handleApiError(r.code())) return
                    toast("Gagal membaca file (HTTP ${r.code()})")
                    return
                }
                val current = r.body()?.string() ?: ""
                val et = EditText(this@FileActivity).apply {
                    setText(current); minLines = 6; gravity = Gravity.TOP; textSize = 12f
                }
                val scroll = android.widget.ScrollView(this@FileActivity).apply { addView(et) }
                AlertDialog.Builder(this@FileActivity)
                    .setTitle("Edit: " + path.substringAfterLast('/'))
                    .setView(scroll)
                    .setPositiveButton("Simpan") { _, _ ->
                        val body = et.text.toString().toRequestBody("text/plain".toMediaType())
                        simpleCall(RetrofitClient.clientApi().writeFile(uuid, path, body))
                    }
                    .setNegativeButton("Batal", null)
                    .show()
            }
            override fun onFailure(c: Call<ResponseBody>, t: Throwable) {
                progress.visibility = View.GONE
                toast("Error: ${t.message}")
            }
        })
    }

    private fun dialogCreate(isFolder: Boolean) {
        val etName = EditText(this).apply { hint = "Nama" }
        var etContent: EditText? = null
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding(40, 20, 40, 0); addView(etName)
            if (!isFolder) {
                etContent = EditText(this@FileActivity).apply { hint = "Isi file (boleh kosong)"; minLines = 3 }
                addView(etContent)
            }
        }
        AlertDialog.Builder(this)
            .setTitle(if (isFolder) "Folder baru" else "File baru")
            .setView(layout)
            .setPositiveButton("Buat") { _, _ ->
                val name = etName.text.toString().trim()
                if (name.isEmpty()) return@setPositiveButton
                if (isFolder) simpleCall(RetrofitClient.clientApi().createFolder(uuid, FolderBody(dir, name)))
                else {
                    val body = (etContent?.text?.toString() ?: "").toRequestBody("text/plain".toMediaType())
                    simpleCall(RetrofitClient.clientApi().writeFile(uuid, joinPath(dir, name), body))
                }
            }
            .setNegativeButton("Batal", null).show()
    }

    private fun confirmDelete(name: String) {
        AlertDialog.Builder(this).setTitle("Hapus \"$name\"?")
            .setMessage("Tindakan ini tidak bisa dibatalkan.")
            .setPositiveButton("Hapus") { _, _ ->
                simpleCall(RetrofitClient.clientApi().deleteFiles(uuid, DeleteBody(dir, listOf(name))))
            }.setNegativeButton("Batal", null).show()
    }

    /**
     * Hapus banyak item sekaligus, folder maupun file.
     * Endpoint panel menerima keduanya di array `files` selama `root` benar,
     * jadi satu request cukup — tidak perlu membedakan isi.
     */
    private fun confirmDeleteSelected() {
        val names = currentFiles.filter { selected.contains(it.name) }
            .map { it.name }
        if (names.isEmpty()) { toast("Tidak ada yang terpilih"); return }
        val folders = currentFiles.count { selected.contains(it.name) && it.isDir }
        val files = names.size - folders
        val rincian = buildList {
            if (files > 0) add("$files file")
            if (folders > 0) add("$folders folder")
        }.joinToString(" + ")

        AlertDialog.Builder(this)
            .setTitle("Hapus ${names.size} item?")
            .setMessage("$rincian akan dihapus permanen dari $dir\n" +
                    "Isi folder ikut terhapus. Tidak bisa dibatalkan.")
            .setPositiveButton("Hapus") { _, _ ->
                simpleCall(
                    RetrofitClient.clientApi().deleteFiles(uuid, DeleteBody(dir, names)),
                    onSuccess = { exitSelect() }
                )
            }
            .setNegativeButton("Batal", null).show()
    }

    private fun simpleCall(call: Call<ResponseBody>, onSuccess: (() -> Unit)? = null) {
        progress.visibility = View.VISIBLE
        call.enqueue(object : Callback<ResponseBody> {
            override fun onResponse(c: Call<ResponseBody>, r: Response<ResponseBody>) {
                progress.visibility = View.GONE
                if (r.isSuccessful || r.code() == 204) {
                    toast("Berhasil")
                    onSuccess?.invoke()
                    load()
                } else {
                    if (handleApiError(r.code())) return
                    toast("Gagal (HTTP ${r.code()})")
                }
            }
            override fun onFailure(c: Call<ResponseBody>, t: Throwable) {
                progress.visibility = View.GONE
                toast("Error: ${t.message}")
            }
        })
    }
}
