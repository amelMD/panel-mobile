package com.pterodactyl_app

import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.text.InputType
import android.view.View
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.gson.JsonObject
import com.pterodactyl_app.adapter.TwoLineAdapter
import com.pterodactyl_app.model.*
import okhttp3.ResponseBody
import retrofit2.Call
import retrofit2.Callback
import retrofit2.Response

class AdminActivity : AppCompatActivity() {

    private var tab = "servers"
    private lateinit var progress: ProgressBar
    private lateinit var tvEmpty: TextView
    private lateinit var btnCreate: Button
    private lateinit var tabServers: Button
    private lateinit var tabUsers: Button
    private lateinit var tabNodes: Button
    private val adapter = TwoLineAdapter()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_admin)

        val rootAdmin = findViewById<LinearLayout>(R.id.rootAdmin)
        ViewCompat.setOnApplyWindowInsetsListener(rootAdmin) { v, insets ->
            val sys = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(sys.left, sys.top, sys.right, sys.bottom)
            insets
        }

        progress = findViewById(R.id.progressBar)
        tvEmpty = findViewById(R.id.tvEmpty)
        btnCreate = findViewById(R.id.btnCreate)
        tabServers = findViewById(R.id.tabServers)
        tabUsers = findViewById(R.id.tabUsers)
        tabNodes = findViewById(R.id.tabNodes)

        val rv = findViewById<RecyclerView>(R.id.rv)
        rv.layoutManager = LinearLayoutManager(this)
        rv.adapter = adapter

        tabServers.setOnClickListener { tab = "servers"; updateTabs(); load() }
        tabUsers.setOnClickListener { tab = "users"; updateTabs(); load() }
        tabNodes.setOnClickListener { tab = "nodes"; updateTabs(); load() }
        findViewById<Button>(R.id.btnLogout).setOnClickListener {
            getSharedPreferences("PterodactylPrefs", Context.MODE_PRIVATE)
                .edit().remove("api_key").apply()
            startActivity(Intent(this, LoginActivity::class.java)); finish()
        }

        btnCreate.setOnClickListener {
            when (tab) {
                "users" -> dialogCreateUser()
                "servers" -> dialogCreateServer()
            }
        }

        adapter.onClick = { item ->
            when (tab) {
                "servers" -> (item.tag as? AdminServer)?.let { dialogServerMenu(it) }
                "users" -> (item.tag as? AdminUser)?.let { dialogUserMenu(it) }
                else -> (item.tag as? AdminNode)?.let { dialogNodeMenu(it) }
            }
        }

        adapter.onLongClick = { item ->
            when (tab) {
                "servers" -> {
                    val s = item.tag as AdminServer
                    val actions = if (s.suspended) arrayOf("Unsuspend", "Hapus server")
                                   else arrayOf("Suspend", "Hapus server")
                    AlertDialog.Builder(this).setTitle(s.name).setItems(actions) { _, which ->
                        if (which == 0) {
                            val call = if (s.suspended) RetrofitClient.adminApi().unsuspendServer(s.id)
                                       else RetrofitClient.adminApi().suspendServer(s.id)
                            apiCall(call, "Status server diubah")
                        } else confirmDeleteServer(s)
                    }.show()
                }
                "users" -> {
                    val u = item.tag as AdminUser
                    confirmDeleteUser(u)
                }
            }
        }

        updateTabs()
        load()
    }

    private fun updateTabs() {
        fun paint(b: Button, active: Boolean) {
            b.setBackgroundColor(if (active) Color.parseColor("#1976D2") else Color.TRANSPARENT)
        }
        paint(tabServers, tab == "servers")
        paint(tabUsers, tab == "users")
        paint(tabNodes, tab == "nodes")
        when (tab) {
            "servers" -> { btnCreate.visibility = View.VISIBLE; btnCreate.text = "+ ADD SERVER" }
            "users" -> { btnCreate.visibility = View.VISIBLE; btnCreate.text = "+ ADD USER" }
            else -> btnCreate.visibility = View.GONE
        }
    }

    // ============ MENU SERVER ============

    private fun dialogServerMenu(s: AdminServer) {
        val suspendLabel = if (s.suspended) "Unsuspend" else "Suspend"
        val actions = arrayOf(
            "Edit nama & deskripsi",
            "Ganti owner",
            "Edit build (RAM/disk/CPU/allocation)",
            suspendLabel,
            "Hapus server"
        )
        AlertDialog.Builder(this).setTitle(s.name).setItems(actions) { _, which ->
            when (which) {
                0 -> dialogEditServerDetails(s)
                1 -> dialogEditServerOwner(s)
                2 -> dialogEditServerBuild(s)
                3 -> {
                    val call = if (s.suspended) RetrofitClient.adminApi().unsuspendServer(s.id)
                               else RetrofitClient.adminApi().suspendServer(s.id)
                    apiCall(call, "Status server diubah")
                }
                4 -> confirmDeleteServer(s)
            }
        }.show()
    }

    private fun dialogEditServerDetails(s: AdminServer) {
        val etName = EditText(this).apply { setText(s.name); hint = "nama server" }
        val etDesc = EditText(this).apply { setText(s.description ?: ""); hint = "deskripsi (boleh kosong)" }
        val lay = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding(40, 20, 40, 0)
            addView(etName); addView(etDesc)
        }
        AlertDialog.Builder(this).setTitle("Edit server").setView(lay)
            .setPositiveButton("Simpan") { _, _ ->
                val name = etName.text.toString().trim()
                if (name.isEmpty()) { toast("Nama wajib diisi"); return@setPositiveButton }
                apiCall(RetrofitClient.adminApi().updateServerDetails(
                    s.id, ServerDetailsBody(name, etDesc.text.toString().trim())),
                    "Server diperbarui ✔")
            }
            .setNegativeButton("Batal", null).show()
    }

    private fun dialogEditServerOwner(s: AdminServer) {
        val etOwner = EditText(this).apply {
            hint = "ID user owner baru"
            inputType = InputType.TYPE_CLASS_NUMBER
            s.user?.let { setText(it.toString()) }
        }
        val lay = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding(40, 20, 40, 0)
            addView(etOwner)
        }
        AlertDialog.Builder(this).setTitle("Ganti owner ${s.name}").setView(lay)
            .setPositiveButton("Simpan") { _, _ ->
                val uid = etOwner.text.toString().trim().toIntOrNull()
                if (uid == null) { toast("ID user tidak valid"); return@setPositiveButton }
                apiCall(RetrofitClient.adminApi().updateServerOwner(s.id, ServerOwnerBody(uid)),
                    "Owner dipindah ✔")
            }
            .setNegativeButton("Batal", null).show()
    }

    private fun dialogEditServerBuild(s: AdminServer) {
        RetrofitClient.adminApi().getServer(s.id).enqueue(object : Callback<JsonObject> {
            override fun onResponse(c: Call<JsonObject>, r: Response<JsonObject>) {
                val attrs = r.body()?.getAsJsonObject("attributes")
                val limits = attrs?.get("limits")?.takeIf { it.isJsonObject }?.asJsonObject
                val allocId = attrs?.get("relationships")?.takeIf { it.isJsonObject }?.asJsonObject
                    ?.get("allocations")?.takeIf { it.isJsonObject }?.asJsonObject
                    ?.get("data")?.takeIf { it.isJsonArray }?.asJsonArray
                    ?.firstOrNull()?.asJsonObject
                    ?.get("attributes")?.asJsonObject
                    ?.get("id")?.takeIf { it.isJsonPrimitive }?.asInt
                runOnUiThread { showBuildDialog(s, limits, allocId) }
            }
            override fun onFailure(c: Call<JsonObject>, t: Throwable) {
                runOnUiThread { toast("Error: ${t.message}") }
            }
        })
    }

    private fun showBuildDialog(s: AdminServer, limits: JsonObject?, allocId: Int?) {
        val d = resources.displayMetrics.density
        fun dp(v: Int) = (v * d).toInt()
        val lay = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding(dp(20), dp(10), dp(20), 0)
        }
        fun field(labelText: String, hint: String, def: String = ""): EditText {
            lay.addView(TextView(this).apply {
                text = labelText; textSize = 11f
                setTextColor(Color.parseColor("#607D8B")); setPadding(0, dp(6), 0, 0)
            })
            val et = EditText(this).apply {
                setHint(hint); if (def.isNotEmpty()) setText(def)
                inputType = InputType.TYPE_CLASS_NUMBER; textSize = 14f
            }
            lay.addView(et)
            return et
        }
        val etAlloc = field("Default Allocation ID (lihat allocations node)", "mis. 1", allocId?.toString() ?: "")
        val etCpu = field("CPU Limit (%) — 0 = tanpa batas; 100 = 1 core", "mis. 100",
            (limits?.get("cpu")?.takeIf { it.isJsonPrimitive }?.asLong ?: 100).toString())
        val etMem = field("Memory / RAM (MiB) — 0 = tanpa batas", "mis. 512",
            (limits?.get("memory")?.takeIf { it.isJsonPrimitive }?.asLong ?: 512).toString())
        val etDisk = field("Disk Space (MiB) — 0 = tanpa batas", "mis. 1024",
            (limits?.get("disk")?.takeIf { it.isJsonPrimitive }?.asLong ?: 1024).toString())
        AlertDialog.Builder(this).setTitle("Build ${s.name}").setView(lay)
            .setPositiveButton("Simpan") { _, _ ->
                val alloc = etAlloc.text.toString().trim().toIntOrNull()
                if (alloc == null) { toast("ID allocation wajib (lihat allocations node)"); return@setPositiveButton }
                val body = ServerBuildBody(
                    allocation = alloc,
                    memory = etMem.text.toString().trim().toLongOrNull() ?: 512,
                    disk = etDisk.text.toString().trim().toLongOrNull() ?: 1024,
                    cpu = etCpu.text.toString().trim().toLongOrNull() ?: 100
                )
                apiCall(RetrofitClient.adminApi().updateServerBuild(s.id, body), "Build diperbarui ✔")
            }
            .setNegativeButton("Batal", null).show()
    }

    private fun confirmDeleteServer(s: AdminServer) {
        AlertDialog.Builder(this)
            .setTitle("Hapus server \"${s.name}\"?")
            .setMessage("Server akan dihapus permanen dari panel.")
            .setPositiveButton("Hapus") { _, _ ->
                apiCall(RetrofitClient.adminApi().deleteServer(s.id), "Server dihapus")
            }.setNegativeButton("Batal", null).show()
    }

    // ============ BUAT SERVER (LENGKAP + BERLABEL) ============

    private fun dialogCreateServer() {
        val d = resources.displayMetrics.density
        fun dp(v: Int) = (v * d).toInt()

        fun section(t: String) = TextView(this).apply {
            text = t; textSize = 13f; setTextColor(Color.parseColor("#1976D2"))
            setPadding(0, dp(10), 0, dp(4))
        }

        val lay = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding(dp(20), dp(10), dp(20), 0)
        }

        // Field berlabel permanen (label tidak hilang walau field terisi)
        fun field(parent: LinearLayout, labelText: String, hint: String, def: String = "", number: Boolean = false): EditText {
            parent.addView(TextView(this).apply {
                text = labelText; textSize = 11f
                setTextColor(Color.parseColor("#607D8B")); setPadding(0, dp(6), 0, 0)
            })
            val et = EditText(this).apply {
                setHint(hint)
                if (def.isNotEmpty()) setText(def)
                if (number) inputType = InputType.TYPE_CLASS_NUMBER
                textSize = 14f
            }
            parent.addView(et)
            return et
        }

        // ---- CORE DETAILS
        lay.addView(section("CORE DETAILS"))
        val etName = field(lay, "Server Name", "nama server")
        val etOwner = field(lay, "Server Owner — ID user, lihat tab Users", "mis. 1", number = true)
        val etDesc = field(lay, "Server Description (opsional)", "deskripsi singkat")
        val cbStart = CheckBox(this).apply { text = "Start server when installed"; isChecked = true }
        lay.addView(cbStart)

        // ---- NEST & EGG
        lay.addView(section("NEST & EGG"))
        val btnPickNest = Button(this).apply { text = "PILIH NEST" }
        lay.addView(btnPickNest)
        val etNest = field(lay, "Nest ID", "mis. 1", number = true)
        val btnPickEgg = Button(this).apply { text = "PILIH EGG" }
        lay.addView(btnPickEgg)
        val etEgg = field(lay, "Egg ID", "mis. 1", number = true)
        val cbSkip = CheckBox(this).apply { text = "Skip egg install script" }
        lay.addView(cbSkip)
        val btnLoadEgg = Button(this).apply { text = "MUAT IMAGE + STARTUP + VARIABEL DARI EGG" }
        lay.addView(btnLoadEgg)

        // ---- DOCKER & STARTUP
        lay.addView(section("DOCKER & STARTUP"))
        val etImage = field(lay, "Docker Image", "mis. ghcr.io/pterodactyl/yolks:nodejs_22")
        val etStartup = field(lay, "Startup Command", "perintah start server")
        val tvEnvTitle = TextView(this).apply { text = "Service variables: (muat dari egg dulu)"; textSize = 12f }
        val envBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        lay.addView(tvEnvTitle); lay.addView(envBox)

        // ---- ALLOCATION
        lay.addView(section("ALLOCATION"))
        val etNode = field(lay, "Node ID — lihat tab Nodes", "mis. 1", number = true)
        val btnLoadAlloc = Button(this).apply { text = "MUAT ALLOCATIONS NODE" }
        val btnPickDef = Button(this).apply { text = "PILIH DEFAULT ALLOCATION" }
        val btnPickAdd = Button(this).apply { text = "PILIH ADDITIONAL ALLOCATION" }
        val tvAllocInfo = TextView(this).apply { text = "Default: -\nAdditional: -"; textSize = 12f }
        lay.addView(btnLoadAlloc); lay.addView(btnPickDef); lay.addView(btnPickAdd); lay.addView(tvAllocInfo)

        // ---- RESOURCE LIMITS (keterangan ala web)
        lay.addView(section("RESOURCE LIMITS"))
        val etCpu = field(lay, "CPU Limit (%) — 0 = tanpa batas; 100 = 1 core; 200 = 2 core", "mis. 100", "100", true)
        val etThreads = field(lay, "CPU Pinning / Threads (opsional) — core yang diizinkan, mis. 0,1; kosongkan = semua core", "mis. 0,1")
        val etMem = field(lay, "Memory / RAM (MiB) — 0 = tanpa batas", "mis. 512", "512", true)
        val etSwap = field(lay, "Swap (MiB) — 0 = swap mati; -1 = tanpa batas", "0", "0", true)
        val etDisk = field(lay, "Disk Space (MiB) — 0 = tanpa batas", "mis. 1024", "1024", true)
        val etIo = field(lay, "Block IO Weight (10–1000) — prioritas kecepatan disk, bawaan 500", "500", "500", true)
        val cbOom = CheckBox(this).apply { text = "Enable OOM killer — server dimatikan otomatis bila RAM melewati limit" }
        lay.addView(cbOom)

        // ---- FEATURE LIMITS
        lay.addView(section("FEATURE LIMITS"))
        val etDbL = field(lay, "Database Limit — jumlah database maksimal server ini", "0", "0", true)
        val etAllocL = field(lay, "Allocation Limit — jumlah allocation tambahan maksimal", "0", "0", true)
        val etBakL = field(lay, "Backup Limit — jumlah backup maksimal", "0", "0", true)

        var defaultAllocId: Int? = null
        val additionalIds = mutableListOf<Int>()
        var allocPool: List<AdminAllocation> = emptyList()
        val envFields = linkedMapOf<String, EditText>()

        fun allocLabel(a: AdminAllocation) =
            "${a.alias ?: a.ip}:${a.port} (ID ${a.id})" + if (a.assigned) "  (terpakai)" else ""

        fun updateAllocInfo() {
            val def = allocPool.firstOrNull { it.id == defaultAllocId }
            tvAllocInfo.text = "Default: ${def?.let { allocLabel(it) } ?: "-"}\n" +
                "Additional: " + (additionalIds.joinToString(", ") { id ->
                    allocPool.firstOrNull { it.id == id }?.let { "${it.alias ?: it.ip}:${it.port}" } ?: "$id"
                }.ifEmpty { "-" })
        }

        val scroll = ScrollView(this).apply { addView(lay) }

        AlertDialog.Builder(this).setTitle("Server baru").setView(scroll)
            .setPositiveButton("Buat") { _, _ ->
                val name = etName.text.toString().trim()
                val owner = etOwner.text.toString().trim().toIntOrNull()
                val egg = etEgg.text.toString().trim().toIntOrNull()
                val image = etImage.text.toString().trim()
                val startup = etStartup.text.toString().trim()
                val defAlloc = defaultAllocId
                if (name.isEmpty() || owner == null || egg == null ||
                    image.isEmpty() || startup.isEmpty()) {
                    toast("Lengkapi: nama, owner, egg, image, startup")
                    return@setPositiveButton
                }
                if (defAlloc == null) { toast("Pilih default allocation dulu"); return@setPositiveButton }
                val env = linkedMapOf<String, String>()
                for ((k, et) in envFields) env[k] = et.text.toString()
                val body = CreateServerBody(
                    name = name,
                    user = owner,
                    egg = egg,
                    docker_image = image,
                    startup = startup,
                    environment = env,
                    limits = AdminServerLimits(
                        memory = etMem.text.toString().trim().toLongOrNull() ?: 512,
                        swap = etSwap.text.toString().trim().toLongOrNull() ?: 0,
                        disk = etDisk.text.toString().trim().toLongOrNull() ?: 1024,
                        io = etIo.text.toString().trim().toLongOrNull() ?: 500,
                        cpu = etCpu.text.toString().trim().toLongOrNull() ?: 100,
                        threads = etThreads.text.toString().trim().ifEmpty { null }
                    ),
                    feature_limits = FeatureLimits(
                        databases = etDbL.text.toString().trim().toIntOrNull() ?: 0,
                        allocations = etAllocL.text.toString().trim().toIntOrNull() ?: 0,
                        backups = etBakL.text.toString().trim().toIntOrNull() ?: 0
                    ),
                    allocation = AllocationAssign(default = defAlloc, additional = additionalIds.toList()),
                    description = etDesc.text.toString().trim(),
                    start_on_completion = cbStart.isChecked,
                    skip_scripts = cbSkip.isChecked,
                    oom_killer = cbOom.isChecked
                )
                apiCall(RetrofitClient.adminApi().createServer(body), "Server dibuat ✔")
            }
            .setNegativeButton("Batal", null).show()

        // ---- Picker nest
        btnPickNest.setOnClickListener {
            RetrofitClient.adminApi().getNests().enqueue(object : Callback<JsonObject> {
                override fun onResponse(c: Call<JsonObject>, r: Response<JsonObject>) {
                    val arr = r.body()?.getAsJsonArray("data")
                    if (!r.isSuccessful || arr == null) {
                        runOnUiThread { toast("Gagal memuat nests (HTTP ${r.code()})") }; return
                    }
                    val nests = mutableListOf<Pair<Int, String>>()
                    for (e in arr) {
                        val a = e.asJsonObject.get("attributes")?.takeIf { it.isJsonObject }?.asJsonObject ?: continue
                        nests.add((a.get("id")?.takeIf { it.isJsonPrimitive }?.asInt ?: 0) to
                            (a.get("name")?.takeIf { it.isJsonPrimitive }?.asString ?: "?"))
                    }
                    runOnUiThread {
                        AlertDialog.Builder(this@AdminActivity).setTitle("Pilih nest")
                            .setItems(nests.map { "ID ${it.first} • ${it.second}" }.toTypedArray()) { _, w ->
                                etNest.setText(nests[w].first.toString())
                            }.show()
                    }
                }
                override fun onFailure(c: Call<JsonObject>, t: Throwable) {
                    runOnUiThread { toast("Error: ${t.message}") }
                }
            })
        }

        // ---- Picker egg
        btnPickEgg.setOnClickListener {
            val nest = etNest.text.toString().trim().toIntOrNull()
            if (nest == null) { toast("Isi/pilih nest dulu"); return@setOnClickListener }
            RetrofitClient.adminApi().getEggs(nest).enqueue(object : Callback<JsonObject> {
                override fun onResponse(c: Call<JsonObject>, r: Response<JsonObject>) {
                    val arr = r.body()?.getAsJsonArray("data")
                    if (!r.isSuccessful || arr == null) {
                        runOnUiThread { toast("Gagal memuat eggs (HTTP ${r.code()})") }; return
                    }
                    val eggs = mutableListOf<Pair<Int, String>>()
                    for (e in arr) {
                        val a = e.asJsonObject.get("attributes")?.takeIf { it.isJsonObject }?.asJsonObject ?: continue
                        eggs.add((a.get("id")?.takeIf { it.isJsonPrimitive }?.asInt ?: 0) to
                            (a.get("name")?.takeIf { it.isJsonPrimitive }?.asString ?: "?"))
                    }
                    runOnUiThread {
                        AlertDialog.Builder(this@AdminActivity).setTitle("Pilih egg (nest $nest)")
                            .setItems(eggs.map { "ID ${it.first} • ${it.second}" }.toTypedArray()) { _, w ->
                                etEgg.setText(eggs[w].first.toString())
                            }.show()
                    }
                }
                override fun onFailure(c: Call<JsonObject>, t: Throwable) {
                    runOnUiThread { toast("Error: ${t.message}") }
                }
            })
        }

        // ---- Muat default egg + service variables (berlabel)
        btnLoadEgg.setOnClickListener {
            val nest = etNest.text.toString().trim().toIntOrNull()
            val egg = etEgg.text.toString().trim().toIntOrNull()
            if (nest == null || egg == null) { toast("Isi nest ID & egg ID dulu"); return@setOnClickListener }
            RetrofitClient.adminApi().getEgg(nest, egg).enqueue(object : Callback<JsonObject> {
                override fun onResponse(c: Call<JsonObject>, r: Response<JsonObject>) {
                    val attrs = r.body()?.getAsJsonObject("attributes")
                    if (!r.isSuccessful || attrs == null) {
                        runOnUiThread { toast("Gagal ambil egg (HTTP ${r.code()})") }
                        return
                    }
                    val imgEl = attrs.get("docker_image")
                    val img = when {
                        imgEl == null -> ""
                        imgEl.isJsonPrimitive -> imgEl.asString
                        imgEl.isJsonObject -> imgEl.asJsonObject.entrySet()
                            .firstOrNull()?.value?.asString ?: ""
                        else -> ""
                    }
                    val startup = attrs.get("startup")?.takeIf { it.isJsonPrimitive }?.asString ?: ""
                    val vars = mutableListOf<Triple<String, String, String>>()
                    val varsArr = attrs.get("relationships")?.takeIf { it.isJsonObject }?.asJsonObject
                        ?.get("variables")?.takeIf { it.isJsonObject }?.asJsonObject
                        ?.get("data")?.takeIf { it.isJsonArray }?.asJsonArray
                    if (varsArr != null) for (v in varsArr) {
                        val va = v.asJsonObject.get("attributes")
                            ?.takeIf { it.isJsonObject }?.asJsonObject ?: continue
                        val key = va.get("env_variable")?.takeIf { it.isJsonPrimitive }?.asString ?: continue
                        val def = va.get("default_value")?.takeIf { it.isJsonPrimitive }?.asString ?: ""
                        val desc = va.get("description")?.takeIf { it.isJsonPrimitive }?.asString ?: ""
                        vars.add(Triple(key, def, desc))
                    }
                    runOnUiThread {
                        etImage.setText(img)
                        etStartup.setText(startup)
                        envBox.removeAllViews()
                        envFields.clear()
                        for ((key, def, desc) in vars) {
                            envFields[key] = field(envBox, key, if (desc.isEmpty()) "nilai" else desc, def)
                        }
                        tvEnvTitle.text = "Service variables: ${vars.size} item (boleh diedit)"
                        toast("Default egg dimuat (${vars.size} variabel)")
                    }
                }
                override fun onFailure(c: Call<JsonObject>, t: Throwable) {
                    runOnUiThread { toast("Error: ${t.message}") }
                }
            })
        }

        // ---- Muat allocations node
        btnLoadAlloc.setOnClickListener {
            val node = etNode.text.toString().trim().toIntOrNull()
            if (node == null) { toast("Isi node ID dulu"); return@setOnClickListener }
            RetrofitClient.adminApi().getNodeAllocations(node)
                .enqueue(object : Callback<AdminAllocationListData> {
                    override fun onResponse(c: Call<AdminAllocationListData>, r: Response<AdminAllocationListData>) {
                        runOnUiThread {
                            if (!r.isSuccessful) { toast("Gagal memuat allocations (HTTP ${r.code()})"); return@runOnUiThread }
                            allocPool = (r.body()?.data ?: emptyList()).map { it.attributes }
                            defaultAllocId = null
                            additionalIds.clear()
                            updateAllocInfo()
                            toast("${allocPool.size} allocation dimuat")
                        }
                    }
                    override fun onFailure(c: Call<AdminAllocationListData>, t: Throwable) {
                        runOnUiThread { toast("Error: ${t.message}") }
                    }
                })
        }

        // ---- Pilih default allocation
        btnPickDef.setOnClickListener {
            if (allocPool.isEmpty()) { toast("Muat allocations node dulu"); return@setOnClickListener }
            AlertDialog.Builder(this).setTitle("Default allocation")
                .setItems(allocPool.map { allocLabel(it) }.toTypedArray()) { _, w ->
                    defaultAllocId = allocPool[w].id
                    additionalIds.remove(allocPool[w].id)
                    updateAllocInfo()
                }.show()
        }

        // ---- Pilih additional allocations
        btnPickAdd.setOnClickListener {
            if (allocPool.isEmpty()) { toast("Muat allocations node dulu"); return@setOnClickListener }
            val checked = BooleanArray(allocPool.size) { i -> additionalIds.contains(allocPool[i].id) }
            AlertDialog.Builder(this).setTitle("Additional allocations")
                .setMultiChoiceItems(allocPool.map { allocLabel(it) }.toTypedArray(), checked) { _, which, isCh ->
                    checked[which] = isCh
                }
                .setPositiveButton("OK") { _, _ ->
                    additionalIds.clear()
                    allocPool.forEachIndexed { i, a ->
                        if (checked[i] && a.id != defaultAllocId && !a.assigned) additionalIds.add(a.id)
                    }
                    updateAllocInfo()
                }
                .setNegativeButton("Batal", null).show()
        }
    }

    // ============ MENU USER ============

    private fun dialogUserMenu(u: AdminUser) {
        AlertDialog.Builder(this).setTitle(u.username)
            .setItems(arrayOf("Edit user", "Hapus user")) { _, which ->
                if (which == 0) dialogEditUser(u) else confirmDeleteUser(u)
            }.show()
    }

    private fun dialogEditUser(u: AdminUser) {
        val etUser = EditText(this).apply { setText(u.username); hint = "username" }
        val etEmail = EditText(this).apply { setText(u.email); hint = "email" }
        val etFirst = EditText(this).apply { setText(u.first); hint = "nama depan" }
        val etLast = EditText(this).apply { setText(u.last); hint = "nama belakang" }
        val etPass = EditText(this).apply { hint = "password baru (kosongkan = tidak ganti)" }
        val lay = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding(40, 20, 40, 0)
            listOf(etUser, etEmail, etFirst, etLast, etPass).forEach { addView(it) }
        }
        AlertDialog.Builder(this).setTitle("Edit user").setView(lay)
            .setPositiveButton("Simpan") { _, _ ->
                val username = etUser.text.toString().trim()
                val email = etEmail.text.toString().trim()
                if (username.isEmpty() || email.isEmpty()) { toast("Username & email wajib"); return@setPositiveButton }
                apiCall(RetrofitClient.adminApi().updateUser(u.id, UpdateUserBody(
                    username = username,
                    email = email,
                    first = etFirst.text.toString().trim(),
                    last = etLast.text.toString().trim(),
                    password = etPass.text.toString().trim().ifEmpty { null }
                )), "User diperbarui ✔")
            }
            .setNegativeButton("Batal", null).show()
    }

    private fun confirmDeleteUser(u: AdminUser) {
        AlertDialog.Builder(this).setTitle("Hapus user ${u.username}?")
            .setMessage("User akan dihapus permanen dari panel.")
            .setPositiveButton("Hapus") { _, _ ->
                apiCall(RetrofitClient.adminApi().deleteUser(u.id), "User dihapus")
            }.setNegativeButton("Batal", null).show()
    }

    private fun dialogCreateUser() {
        val etUser = EditText(this).apply { hint = "username" }
        val etEmail = EditText(this).apply { hint = "email" }
        val etFirst = EditText(this).apply { hint = "nama depan" }
        val etLast = EditText(this).apply { hint = "nama belakang" }
        val etPass = EditText(this).apply { hint = "password (kosongkan = acak)" }
        val lay = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding(40, 20, 40, 0)
            listOf(etUser, etEmail, etFirst, etLast, etPass).forEach { addView(it) }
        }
        AlertDialog.Builder(this).setTitle("User baru").setView(lay)
            .setPositiveButton("Buat") { _, _ ->
                val body = CreateUserBody(
                    username = etUser.text.toString().trim(),
                    email = etEmail.text.toString().trim(),
                    first = etFirst.text.toString().trim(),
                    last = etLast.text.toString().trim(),
                    password = etPass.text.toString().trim().ifEmpty { null }
                )
                if (body.username.isEmpty() || body.email.isEmpty()) { toast("Username & email wajib"); return@setPositiveButton }
                apiCall(RetrofitClient.adminApi().createUser(body), "User dibuat ✔")
            }
            .setNegativeButton("Batal", null).show()
    }

    // ============ MENU NODE & ALLOCATIONS ============

    private fun dialogNodeMenu(n: AdminNode) {
        AlertDialog.Builder(this).setTitle(n.name)
            .setItems(arrayOf("Kelola allocations", "Hapus node")) { _, which ->
                if (which == 0) dialogAllocations(n) else confirmDeleteNode(n)
            }.show()
    }

    private fun confirmDeleteNode(n: AdminNode) {
        AlertDialog.Builder(this).setTitle("Hapus node \"${n.name}\"?")
            .setMessage("Node hanya bisa dihapus jika tidak ada server di dalamnya.")
            .setPositiveButton("Hapus") { _, _ ->
                apiCall(RetrofitClient.adminApi().deleteNode(n.id), "Node dihapus")
            }.setNegativeButton("Batal", null).show()
    }

    private fun dialogAllocations(n: AdminNode) {
        progress.visibility = View.VISIBLE
        RetrofitClient.adminApi().getNodeAllocations(n.id)
            .enqueue(object : Callback<AdminAllocationListData> {
                override fun onResponse(c: Call<AdminAllocationListData>, r: Response<AdminAllocationListData>) {
                    runOnUiThread {
                        progress.visibility = View.GONE
                        if (!r.isSuccessful) { toast("Gagal memuat allocations (HTTP ${r.code()})"); return@runOnUiThread }
                        val list = r.body()?.data ?: emptyList()
                        if (list.isEmpty()) {
                            AlertDialog.Builder(this@AdminActivity)
                                .setTitle("Allocations ${n.name}")
                                .setMessage("Belum ada allocation di node ini.")
                                .setPositiveButton("Tambah") { _, _ -> dialogAddAllocation(n) }
                                .setNegativeButton("Tutup", null).show()
                            return@runOnUiThread
                        }
                        val labels = list.map {
                            "ID ${it.attributes.id} • ${it.attributes.alias ?: it.attributes.ip}:${it.attributes.port}" +
                                if (it.attributes.assigned) "  (terpakai)" else ""
                        }.toTypedArray()
                        AlertDialog.Builder(this@AdminActivity)
                            .setTitle("Allocations ${n.name} — klik untuk hapus")
                            .setItems(labels) { _, which ->
                                val a = list[which]
                                if (a.attributes.assigned) {
                                    toast("Allocation terpakai oleh server — tidak bisa dihapus")
                                    return@setItems
                                }
                                AlertDialog.Builder(this@AdminActivity)
                                    .setTitle("Hapus ${a.attributes.ip}:${a.attributes.port}?")
                                    .setPositiveButton("Hapus") { _, _ ->
                                        apiCall(RetrofitClient.adminApi().deleteAllocation(n.id, a.attributes.id),
                                            "Allocation dihapus")
                                    }.setNegativeButton("Batal", null).show()
                            }
                            .setNeutralButton("Tambah port") { _, _ -> dialogAddAllocation(n) }
                            .setNegativeButton("Tutup", null).show()
                    }
                }
                override fun onFailure(c: Call<AdminAllocationListData>, t: Throwable) {
                    runOnUiThread { progress.visibility = View.GONE; toast("Error: ${t.message}") }
                }
            })
    }

    private fun dialogAddAllocation(n: AdminNode) {
        val etIp = EditText(this).apply { hint = "IP node (mis. ${n.fqdn})" }
        val etPorts = EditText(this).apply { hint = "port, pisahkan koma (mis. 25570,25571)" }
        val lay = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding(40, 20, 40, 0)
            addView(etIp); addView(etPorts)
        }
        AlertDialog.Builder(this).setTitle("Allocation baru di ${n.name}").setView(lay)
            .setPositiveButton("Tambah") { _, _ ->
                val ports = etPorts.text.toString().split(",", " ")
                    .map { it.trim().toIntOrNull() }.filterNotNull()
                if (ports.isEmpty()) { toast("Isi minimal satu port"); return@setPositiveButton }
                apiCall(RetrofitClient.adminApi().createAllocation(n.id,
                    CreateAllocationBody(ip = etIp.text.toString().trim().ifEmpty { null }, ports = ports)),
                    "Allocation ditambah ✔")
            }
            .setNegativeButton("Batal", null).show()
    }

    // ============ LOAD DATA ============

    private fun load() {
        progress.visibility = View.VISIBLE
        tvEmpty.visibility = View.GONE
        val api = RetrofitClient.adminApi()
        when (tab) {
            "servers" -> api.getServers().enqueue(object : Callback<AdminServerListData> {
                override fun onResponse(c: Call<AdminServerListData>, r: Response<AdminServerListData>) {
                    finishLoad(r.isSuccessful, r.body()?.data?.map {
                        TwoLineAdapter.Item(
                            (if (it.attributes.suspended) "🚫 " else "🖥 ") + it.attributes.name,
                            "ID ${it.attributes.id} • node ${it.attributes.node} • owner id ${it.attributes.user}",
                            it.attributes)
                    })
                }
                override fun onFailure(c: Call<AdminServerListData>, t: Throwable) = fail(t.message)
            })
            "users" -> api.getUsers().enqueue(object : Callback<AdminUserListData> {
                override fun onResponse(c: Call<AdminUserListData>, r: Response<AdminUserListData>) {
                    finishLoad(r.isSuccessful, r.body()?.data?.map {
                        TwoLineAdapter.Item(
                            (if (it.attributes.rootAdmin) "⭐ " else "👤 ") + it.attributes.username,
                            "${it.attributes.email} • ID ${it.attributes.id}",
                            it.attributes)
                    })
                }
                override fun onFailure(c: Call<AdminUserListData>, t: Throwable) = fail(t.message)
            })
            else -> api.getNodes().enqueue(object : Callback<AdminNodeListData> {
                override fun onResponse(c: Call<AdminNodeListData>, r: Response<AdminNodeListData>) {
                    finishLoad(r.isSuccessful, r.body()?.data?.map {
                        TwoLineAdapter.Item(
                            (if (it.attributes.maintenance) "🔧 " else "🟢 ") + it.attributes.name,
                            "${it.attributes.scheme}://${it.attributes.fqdn} • RAM ${formatBytes(it.attributes.memory)} • Disk ${formatBytes(it.attributes.disk)}",
                            it.attributes)
                    })
                }
                override fun onFailure(c: Call<AdminNodeListData>, t: Throwable) = fail(t.message)
            })
        }
    }

    private fun finishLoad(ok: Boolean, rows: List<TwoLineAdapter.Item>?) {
        progress.visibility = View.GONE
        if (ok) {
            adapter.submit(rows ?: emptyList())
            tvEmpty.visibility = if (rows.isNullOrEmpty()) View.VISIBLE else View.GONE
        } else { toast("Gagal memuat (HTTP?)"); tvEmpty.visibility = View.VISIBLE }
    }

    private fun fail(msg: String?) {
        progress.visibility = View.GONE
        toast("Error: $msg"); tvEmpty.visibility = View.VISIBLE
    }

    private fun apiCall(call: Call<ResponseBody>, successMsg: String) {
        progress.visibility = View.VISIBLE
        call.enqueue(object : Callback<ResponseBody> {
            override fun onResponse(c: Call<ResponseBody>, r: Response<ResponseBody>) {
                progress.visibility = View.GONE
                val ok = r.isSuccessful || r.code() == 204 || r.code() == 201
                toast(if (ok) successMsg else "Gagal (HTTP ${r.code()})")
                if (ok) load()
            }
            override fun onFailure(c: Call<ResponseBody>, t: Throwable) {
                progress.visibility = View.GONE
                toast("Error: ${t.message}")
            }
        })
    }
}
