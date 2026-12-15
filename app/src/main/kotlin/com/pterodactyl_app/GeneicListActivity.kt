package com.pterodactyl_app

import android.app.AlertDialog
import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.gson.JsonObject
import com.pterodactyl_app.adapter.TwoLineAdapter
import com.pterodactyl_app.model.*
import okhttp3.ResponseBody
import retrofit2.Call
import retrofit2.Callback
import retrofit2.Response

class GenericListActivity : AppCompatActivity() {

    private lateinit var uuid: String
    private lateinit var type: String
    private lateinit var progress: ProgressBar
    private lateinit var tvEmpty: TextView
    private lateinit var btnCreate: Button
    private var lastStartup: JsonObject? = null
    private val adapter = TwoLineAdapter()

    private val allPerms = listOf(
        "control.console", "control.start", "control.stop", "control.restart",
        "user.create", "user.read", "user.update", "user.delete",
        "file.create", "file.read", "file.update", "file.delete", "file.archive", "file.sftp",
        "backup.create", "backup.read", "backup.update", "backup.delete", "backup.download",
        "allocation.create", "allocation.read", "allocation.update", "allocation.delete",
        "startup.read", "startup.update",
        "database.create", "database.read", "database.update", "database.delete",
        "schedule.create", "schedule.read", "schedule.update", "schedule.delete"
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Insets.edgeToEdge(this)
        setContentView(R.layout.activity_generic_list)

        uuid = intent.getStringExtra("server_uuid") ?: ""
        type = intent.getStringExtra("type") ?: ""
        ServerTabs.install(this,
            if (type in listOf("backups", "databases", "subusers", "schedules", "allocations")) type else "startup")

        // Padding insets di wrapper ServerTabs: tab bar turun dari status bar,
        // daftar tidak ketiban navigation bar.
        Insets.padForInsets(
            findViewById<android.view.ViewGroup>(android.R.id.content).getChildAt(0))
     
        progress = findViewById(R.id.progressBar)
        tvEmpty = findViewById(R.id.tvEmpty)
        btnCreate = findViewById(R.id.btnCreate)

        findViewById<TextView>(R.id.tvTitle).text = when (type) {
            "backups" -> "Backups"
            "databases" -> "Databases"
            "subusers" -> "Subusers"
            "schedules" -> "Schedules"
            "allocations" -> "Network / Allocations"
            else -> "Startup & Variables"
        }

        val rv = findViewById<RecyclerView>(R.id.rv)
        rv.layoutManager = LinearLayoutManager(this)
        rv.adapter = adapter
        adapter.onClick = { onItemClicked(it) }
        adapter.onLongClick = { onItemLong(it) }

        setupCreate()
        load()
    }

    private fun setupCreate() {
        btnCreate.visibility = View.VISIBLE
        when (type) {
            "backups" -> {
                btnCreate.text = "+ BACKUP"
                btnCreate.setOnClickListener {
                    apiCall(RetrofitClient.clientApi().createBackup(uuid,
                        BackupBody("backup-" + System.currentTimeMillis())), "Backup dibuat")
                }
            }
            "databases" -> {
                btnCreate.text = "+ DATABASE"
                btnCreate.setOnClickListener {
                    input("Database baru", listOf("Nama database")) { v ->
                        apiCall(RetrofitClient.clientApi().createDatabase(uuid,
                            CreateDatabaseBody(v[0], "%")), "Database dibuat")
                    }
                }
            }
            "subusers" -> {
                btnCreate.text = "+ SUBUSER"
                btnCreate.setOnClickListener {
                    input("Subuser baru (semua permission)", listOf("Email user")) { v ->
                        apiCall(RetrofitClient.clientApi().createSubuser(uuid,
                            CreateSubuserBody(v[0], allPerms)), "Undangan subuser dikirim")
                    }
                }
            }
            "schedules" -> {
                btnCreate.text = "+ SCHEDULE"
                btnCreate.setOnClickListener {
                    input("Schedule baru",
                        listOf("Nama", "Minute", "Hour", "Day of month", "Month", "Day of week"),
                        listOf("", "*/5", "*", "*", "*", "*")) { v ->
                        apiCall(RetrofitClient.clientApi().createSchedule(uuid,
                            CreateScheduleBody(v[0], true, v[1], v[2], v[3], v[4], v[5])), "Schedule dibuat")
                    }
                }
            }
            "allocations" -> {
                btnCreate.text = "+ ALLOCATION"
                btnCreate.setOnClickListener {
                    AlertDialog.Builder(this).setMessage("Assign allocation baru dari node?")
                        .setPositiveButton("Ya") { _, _ ->
                            apiCall(RetrofitClient.clientApi().assignAllocation(uuid), "Allocation baru ditambahkan")
                        }.setNegativeButton("Batal", null).show()
                }
            }
            else -> btnCreate.visibility = View.GONE
        }
    }

    private fun onItemClicked(item: TwoLineAdapter.Item) {
        when (type) {
            "allocations" -> {
                val a = item.tag as? AllocationItem ?: return
                if (!a.isDefault) {
                    AlertDialog.Builder(this).setMessage("Jadikan ${a.ip}:${a.port} allocation utama?")
                        .setPositiveButton("Ya") { _, _ ->
                            apiCall(RetrofitClient.clientApi().setPrimaryAllocation(uuid, a.id), "Primary diubah")
                        }.setNegativeButton("Batal", null).show()
                }
            }
            "startup" -> {
                if (item.tag is Map<*, *>) {
                    @Suppress("UNCHECKED_CAST")
                    val map = item.tag as Map<String, String>
                    val names = map.keys.toList()
                    AlertDialog.Builder(this).setTitle("Pilih Docker Image")
                        .setItems(names.toTypedArray()) { _, i ->
                            changeImage(names[i], map[names[i]] ?: "")
                        }
                        .setNegativeButton("Batal", null).show()
                    return
                }
                val v = item.tag as? StartupVariable ?: return
                if (!v.editable) { toast("Variabel ini tidak bisa diedit"); return }
                input("Ubah ${v.name}", listOf("Nilai baru"), listOf(v.serverValue ?: "")) { nv ->
                    apiCall(RetrofitClient.clientApi().updateVariable(uuid,
                        UpdateVariableBody(v.env, nv[0])), "Variabel diperbarui")
                }
            }
        }
    }

    private fun onItemLong(item: TwoLineAdapter.Item) {
        when (type) {
            "backups" -> {
                val b = item.tag as? BackupItem ?: return
                AlertDialog.Builder(this).setTitle("Hapus backup \"${b.name}\"?")
                    .setPositiveButton("Hapus") { _, _ ->
                        apiCall(RetrofitClient.clientApi().deleteBackup(uuid, b.uuid), "Backup dihapus")
                    }.setNegativeButton("Batal", null).show()
            }
            "databases" -> {
                val d = item.tag as? DatabaseItem ?: return
                if (d.id.isEmpty()) { toast("ID database tidak terbaca"); return }
                AlertDialog.Builder(this).setTitle("Hapus database \"${d.name}\"?")
                    .setMessage("Database ${d.name} beserta user ${d.username} akan dihapus permanen.")
                    .setPositiveButton("Hapus") { _, _ ->
                        apiCall(RetrofitClient.clientApi().deleteDatabase(uuid, d.id), "Database dihapus")
                    }.setNegativeButton("Batal", null).show()
            }
            "subusers" -> {
                val s = item.tag as? SubuserItem ?: return
                if (s.uuid.isEmpty()) { toast("UUID subuser tidak terbaca"); return }
                AlertDialog.Builder(this).setTitle("Hapus subuser?")
                    .setMessage("${s.email} kehilangan akses ke server ini.")
                    .setPositiveButton("Hapus") { _, _ ->
                        apiCall(RetrofitClient.clientApi().deleteSubuser(uuid, s.uuid), "Subuser dihapus")
                    }.setNegativeButton("Batal", null).show()
            }
            "schedules" -> {
                val sc = item.tag as? ScheduleItem ?: return
                AlertDialog.Builder(this).setTitle("Hapus schedule \"${sc.name}\"?")
                    .setPositiveButton("Hapus") { _, _ ->
                        apiCall(RetrofitClient.clientApi().deleteSchedule(uuid, sc.id), "Schedule dihapus")
                    }.setNegativeButton("Batal", null).show()
            }
            "allocations" -> {
                val a = item.tag as? AllocationItem ?: return
                if (a.isDefault) { toast("Allocation utama tidak bisa dihapus"); return }
                AlertDialog.Builder(this).setTitle("Hapus ${a.ip}:${a.port}?")
                    .setPositiveButton("Hapus") { _, _ ->
                        apiCall(RetrofitClient.clientApi().deleteAllocation(uuid, a.id), "Allocation dihapus")
                    }.setNegativeButton("Batal", null).show()
            }
        }
    }

    private fun changeImage(name: String, uri: String) {
        val root = lastStartup ?: return
        val env = mutableMapOf<String, String>()
        parseVariables(root).forEach { v -> env[v.env] = v.serverValue ?: v.defaultValue ?: "" }
        val body = UpdateStartupBody(startupCommandOf(root), env, uri)
        AlertDialog.Builder(this)
            .setMessage("Ganti Docker Image ke \"$name\"?\nPerubahan berlaku saat server start berikutnya.")
            .setPositiveButton("Ya") { _, _ ->
                apiCall(RetrofitClient.clientApi().updateStartup(uuid, body), "Docker image diganti ke $name")
            }.setNegativeButton("Batal", null).show()
    }

    private fun load() {
        progress.visibility = View.VISIBLE
        tvEmpty.visibility = View.GONE
        val api = RetrofitClient.clientApi()
        when (type) {
            "backups" -> api.getBackups(uuid).enqueue(object : Callback<BackupListData> {
                override fun onResponse(c: Call<BackupListData>, r: Response<BackupListData>) =
                    done(r) { list -> list.data.map {
                        TwoLineAdapter.Item(it.attributes.name,
                            "${formatBytes(it.attributes.bytes)} • ${if (it.attributes.success) "sukses" else "gagal"} • ${it.attributes.created ?: ""}",
                            it.attributes) } }
                override fun onFailure(c: Call<BackupListData>, t: Throwable) = fail(t.message)
            })
            "databases" -> api.getDatabases(uuid).enqueue(object : Callback<DatabaseListData> {
                override fun onResponse(c: Call<DatabaseListData>, r: Response<DatabaseListData>) =
                    done(r) { list -> list.data.map {
                        TwoLineAdapter.Item(it.attributes.name,
                            "user: ${it.attributes.username} • ${it.attributes.host?.address}:${it.attributes.host?.port} • tahan = hapus",
                            it.attributes) } }
                override fun onFailure(c: Call<DatabaseListData>, t: Throwable) = fail(t.message)
            })
            "subusers" -> api.getSubusers(uuid).enqueue(object : Callback<SubuserListData> {
                override fun onResponse(c: Call<SubuserListData>, r: Response<SubuserListData>) =
                    done(r) { list -> list.data.map {
                        TwoLineAdapter.Item(it.attributes.email,
                            "username: ${it.attributes.username} • tahan = hapus", it.attributes) } }
                override fun onFailure(c: Call<SubuserListData>, t: Throwable) = fail(t.message)
            })
            "schedules" -> api.getSchedules(uuid).enqueue(object : Callback<ScheduleListData> {
                override fun onResponse(c: Call<ScheduleListData>, r: Response<ScheduleListData>) =
                    done(r) { list -> list.data.map {
                        TwoLineAdapter.Item(it.attributes.name,
                            if (it.attributes.active) "aktif • next: ${it.attributes.nextRun ?: "-"} • tahan = hapus"
                            else "nonaktif • tahan = hapus", it.attributes) } }
                override fun onFailure(c: Call<ScheduleListData>, t: Throwable) = fail(t.message)
            })
            "allocations" -> api.getAllocations(uuid).enqueue(object : Callback<AllocationListData> {
                override fun onResponse(c: Call<AllocationListData>, r: Response<AllocationListData>) =
                    done(r) { list -> list.data.map {
                        TwoLineAdapter.Item("${it.attributes.ip}:${it.attributes.port}",
                            if (it.attributes.isDefault) "PRIMARY (utama)"
                            else "ketuk = jadikan primary • tahan = hapus", it.attributes) } }
                override fun onFailure(c: Call<AllocationListData>, t: Throwable) = fail(t.message)
            })
            else -> api.getStartup(uuid).enqueue(object : Callback<JsonObject> {
                override fun onResponse(c: Call<JsonObject>, r: Response<JsonObject>) =
                    done(r) { root ->
                        lastStartup = root
                        val rows = mutableListOf(TwoLineAdapter.Item("Startup Command",
                            startupCommandOf(root).ifEmpty { "-" }))
                        val imgs = dockerImageMap(root)
                        if (imgs.isNotEmpty()) {
                            rows.add(TwoLineAdapter.Item("Docker Image",
                                "ketuk untuk pilih • " + imgs.keys.joinToString(" • "), imgs))
                        }
                        parseVariables(root).forEach { v ->
                            rows.add(TwoLineAdapter.Item(v.name,
                                "${v.env} = ${v.serverValue ?: "-"}" + if (v.editable) " • ketuk untuk edit" else "", v))
                        }
                        rows
                    }
                override fun onFailure(c: Call<JsonObject>, t: Throwable) = fail(t.message)
            })
        }
    }

    private fun <T> done(r: Response<T>, map: (T) -> List<TwoLineAdapter.Item>) {
        progress.visibility = View.GONE
        if (r.isSuccessful && r.body() != null) {
            val rows = map(r.body()!!)
            adapter.submit(rows)
            tvEmpty.visibility = if (rows.isEmpty()) View.VISIBLE else View.GONE
        } else {
            if (handleApiError(r.code())) return
            toast("Gagal memuat (HTTP ${r.code()})")
            tvEmpty.visibility = View.VISIBLE
        }
    }

    private fun fail(msg: String?) {
        progress.visibility = View.GONE
        toast("Error: $msg")
        tvEmpty.visibility = View.VISIBLE
    }

    private fun apiCall(call: Call<ResponseBody>, successMsg: String) {
        progress.visibility = View.VISIBLE
        call.enqueue(object : Callback<ResponseBody> {
            override fun onResponse(c: Call<ResponseBody>, r: Response<ResponseBody>) {
                progress.visibility = View.GONE
                if (r.isSuccessful || r.code() == 204 || r.code() == 201) {
                    toast(successMsg); load()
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

    private fun input(title: String, hints: List<String>, prefill: List<String> = emptyList(), ok: (List<String>) -> Unit) {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(48, 28, 48, 8) }
        val edits = hints.mapIndexed { i, h ->
            EditText(this).apply { hint = h; setText(prefill.getOrElse(i) { "" }) }.also { box.addView(it) }
        }
        AlertDialog.Builder(this).setTitle(title).setView(box)
            .setPositiveButton("Simpan") { _, _ -> ok(edits.map { it.text.toString().trim() }) }
            .setNegativeButton("Batal", null).show()
    }

    private fun findKey(el: com.google.gson.JsonElement?, key: String): com.google.gson.JsonElement? {
        if (el == null || el.isJsonNull) return null
        if (el.isJsonObject) {
            val o = el.asJsonObject
            o.get(key)?.let { if (!it.isJsonNull) return it }
            for ((_, v) in o.entrySet()) {
                val r = findKey(v, key)
                if (r != null) return r
            }
            return null
        }
        if (el.isJsonArray) {
            for (v in el.asJsonArray) {
                val r = findKey(v, key)
                if (r != null) return r
            }
        }
        return null
    }

    private fun startupCommandOf(root: JsonObject): String {
        listOf("startup_command", "raw_startup_command", "startup", "command").forEach { k ->
            val e = findKey(root, k)
            if (e != null && e.isJsonPrimitive && e.asJsonPrimitive.isString) {
                val s = e.asString
                if (s.isNotBlank()) return s
            }
        }
        return ""
    }

    private fun dockerImageMap(root: JsonObject): Map<String, String> {
        val e = findKey(root, "docker_images") ?: return emptyMap()
        if (!e.isJsonObject) return emptyMap()
        val out = LinkedHashMap<String, String>()
        e.asJsonObject.entrySet().forEach { (k, v) ->
            out[k] = if (v.isJsonPrimitive) v.asString else ""
        }
        return out
    }

    private fun str(o: JsonObject, key: String): String =
        o.get(key)?.takeIf { it.isJsonPrimitive }?.asString ?: ""

    private fun parseVariables(root: JsonObject): List<StartupVariable> {
        val out = mutableListOf<StartupVariable>()
        val arrEl = findKey(root, "variables")
            ?: root.get("data")?.takeIf { it.isJsonArray }
        val arr = arrEl?.takeIf { it.isJsonArray }?.asJsonArray ?: return out
        arr.forEach { el ->
            if (!el.isJsonObject) return@forEach
            val entry = el.asJsonObject
            val v = entry.get("attributes")?.takeIf { it.isJsonObject }?.asJsonObject ?: entry
            out.add(StartupVariable(
                name = str(v, "name"),
                description = str(v, "description"),
                env = str(v, "env_variable"),
                defaultValue = str(v, "default_value"),
                serverValue = v.get("server_value")?.takeIf { it.isJsonPrimitive }?.asString,
                editable = v.get("is_editable")?.takeIf { it.isJsonPrimitive }?.asBoolean ?: false
            ))
        }
        return out
    }
}
