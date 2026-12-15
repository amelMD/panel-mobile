package com.pterodactyl_app

import android.graphics.Typeface
import android.os.Bundle
import android.view.View
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import com.google.gson.JsonObject
import com.pterodactyl_app.model.StartupVariable
import com.pterodactyl_app.model.UpdateVariableBody
import okhttp3.ResponseBody
import retrofit2.Call
import retrofit2.Callback
import retrofit2.Response

class StartupActivity : AppCompatActivity() {

    private lateinit var uuid: String
    private lateinit var tvCmd: TextView
    private lateinit var tvDocker: TextView
    private lateinit var container: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Insets.edgeToEdge(this)
        setContentView(R.layout.activity_startup)
        ServerTabs.install(this, "startup")

        // Padding insets di wrapper ServerTabs: tab bar turun dari status bar,
        // daftar variabel tidak ketiban navigation bar.
        Insets.padForInsets(
            (findViewById<android.view.ViewGroup>(android.R.id.content)).getChildAt(0))

        uuid = intent.getStringExtra("server_uuid") ?: ""
        tvCmd = findViewById(R.id.tvStartupCmd)
        tvDocker = findViewById(R.id.tvDockerImage)
        container = findViewById(R.id.containerVariables)
        load()
    }

    private fun load() {
        RetrofitClient.clientApi().getStartup(uuid).enqueue(object : Callback<JsonObject> {
            override fun onResponse(c: Call<JsonObject>, r: Response<JsonObject>) {
                val root = r.body()
                if (!r.isSuccessful || root == null) {
                    if (handleApiError(r.code())) return
                    toast("Gagal memuat startup (HTTP ${r.code()})")
                    return
                }
                val cmd = startupCommandOf(root)
                tvCmd.text = cmd.ifEmpty { "-" }
                tvDocker.text = dockerImagesOf(root).joinToString(", ").ifEmpty { "-" }
                val vars = parseVariables(root)
                container.removeAllViews()
                vars.forEach { container.addView(cardVariable(it)) }
                if (cmd.isEmpty() && vars.isEmpty()) showRaw(root)
            }
            override fun onFailure(c: Call<JsonObject>, t: Throwable) {
                toast("Error: ${t.message}")
            }
        })
    }

    private fun showRaw(root: JsonObject) {
        val tv = TextView(this).apply {
            text = root.toString().take(1800)
            setTextIsSelectable(true)
            textSize = 10f
            setPadding(24, 24, 24, 24)
        }
        val scroll = android.widget.ScrollView(this).apply { addView(tv) }
        AlertDialog.Builder(this)
            .setTitle("Debug: JSON startup mentah")
            .setView(scroll)
            .setPositiveButton("Tutup", null)
            .show()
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

    private fun dockerImagesOf(root: JsonObject): List<String> {
        val e = findKey(root, "docker_images") ?: return emptyList()
        if (!e.isJsonObject) return emptyList()
        return e.asJsonObject.entrySet().map { it.key }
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

    private fun cardVariable(v: StartupVariable): View {
        val density = resources.displayMetrics.density
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(0xFFFFFFFF.toInt())
            val p = (12 * density).toInt()
            setPadding(p, p, p, p)
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT)
            lp.bottomMargin = (10 * density).toInt()
            layoutParams = lp
        }
        val tvName = TextView(this).apply {
            text = v.name
            setTextColor(0xFF37474F.toInt())
            textSize = 14f
            setTypeface(typeface, Typeface.BOLD)
        }
        val nilai = v.serverValue ?: v.defaultValue ?: ""
        val tvValue = TextView(this).apply {
            text = "Nilai: " + nilai.ifEmpty { "(kosong)" }
            setTextColor(0xFF1976D2.toInt())
            textSize = 13f
            setPadding(0, (6 * density).toInt(), 0, 0)
        }
        val tvDesc = TextView(this).apply {
            text = v.description
            setTextColor(0xFF78909C.toInt())
            textSize = 11f
            setPadding(0, (4 * density).toInt(), 0, 0)
        }
        val tvEnv = TextView(this).apply {
            text = "ENV: " + v.env + if (v.editable) "  •  ketuk untuk edit" else "  •  terkunci"
            setTextColor(0xFF90A4AE.toInt())
            textSize = 10f
            setPadding(0, (4 * density).toInt(), 0, 0)
        }
        card.addView(tvName); card.addView(tvValue); card.addView(tvDesc); card.addView(tvEnv)
        if (v.editable) card.setOnClickListener { editDialog(v) } else card.alpha = 0.7f
        return card
    }

    private fun editDialog(v: StartupVariable) {
        val et = EditText(this).apply {
            setText(v.serverValue ?: v.defaultValue ?: "")
            textSize = 13f
        }
        AlertDialog.Builder(this)
            .setTitle(v.name)
            .setMessage(v.description + "\nENV: " + v.env)
            .setView(et)
            .setPositiveButton("Simpan") { _, _ -> saveVariable(v.env, et.text.toString()) }
            .setNegativeButton("Batal", null)
            .show()
    }

    private fun saveVariable(key: String, value: String) {
        RetrofitClient.clientApi().updateVariable(uuid, UpdateVariableBody(key, value))
            .enqueue(object : Callback<ResponseBody> {
                override fun onResponse(c: Call<ResponseBody>, r: Response<ResponseBody>) {
                    if (r.isSuccessful || r.code() == 204) { toast("Variabel disimpan"); load() }
                    else {
                        if (handleApiError(r.code())) return
                        toast("Gagal simpan (HTTP ${r.code()})")
                    }
                }
                override fun onFailure(c: Call<ResponseBody>, t: Throwable) {
                    toast("Error: ${t.message}")
                }
            })
    }
}
