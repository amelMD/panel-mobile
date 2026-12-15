package com.pterodactyl_app

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.ProgressBar
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout
import com.pterodactyl_app.model.ResourceData
import com.pterodactyl_app.model.Server
import com.pterodactyl_app.model.ServerListData
import com.pterodactyl_app.model.UserData
import retrofit2.Call
import retrofit2.Callback
import retrofit2.Response

class DashboardActivity : AppCompatActivity() {

    private lateinit var rv: RecyclerView
    private lateinit var swipe: SwipeRefreshLayout
    private lateinit var progress: ProgressBar
    private lateinit var tvEmpty: TextView
    private lateinit var tvCount: TextView
    private val adapter = ServerAdapter()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Insets.edgeToEdge(this)
        setContentView(R.layout.activity_dashboard)

        rv = findViewById(R.id.rv)
        swipe = findViewById(R.id.swipe)
        progress = findViewById(R.id.progressBar)
        tvEmpty = findViewById(R.id.tvEmpty)
        tvCount = findViewById(R.id.tvCount)

        rv.layoutManager = LinearLayoutManager(this)
        rv.adapter = adapter

        // Root dashboard adalah LinearLayout vertikal: header biru di atas, list penuh di bawah.
        // Padding atas = status bar, bawah = navigation bar, supaya header tidak ketiban jam.
        Insets.padForInsets(findViewById(R.id.rootDashboard))

        findViewById<Button>(R.id.btnLogout).setOnClickListener {
            getSharedPreferences("PterodactylPrefs", Context.MODE_PRIVATE)
                .edit().remove("api_key").apply()
            startActivity(Intent(this, LoginActivity::class.java))
            finish()
        }

        swipe.setOnRefreshListener { loadServers() }
        adapter.onClick = { server ->
            startActivity(
                Intent(this, ServerDetailActivity::class.java)
                    .putExtra("server_uuid", server.uuid)
                    .putExtra("server_name", server.name)
            )
        }
        loadAccount()
        loadServers()
    }

    private fun loadAccount() {
        RetrofitClient.clientApi().getAccount().enqueue(object : Callback<UserData> {
            override fun onResponse(c: Call<UserData>, r: Response<UserData>) {
                if (r.isSuccessful) {
                    findViewById<TextView>(R.id.tvWelcome).text =
                        "Halo, " + (r.body()?.attributes?.username ?: "")
                    findViewById<TextView>(R.id.tvEmail).text = r.body()?.attributes?.email ?: ""
                } else handleApiError(r.code())
            }
            override fun onFailure(c: Call<UserData>, t: Throwable) { }
        })
    }

    private fun loadServers() {
        progress.visibility = View.VISIBLE
        tvEmpty.visibility = View.GONE
        RetrofitClient.clientApi().getServers().enqueue(object : Callback<ServerListData> {
            override fun onResponse(c: Call<ServerListData>, r: Response<ServerListData>) {
                swipe.isRefreshing = false
                progress.visibility = View.GONE
                if (r.isSuccessful && r.body() != null) {
                    val list = r.body()!!.data.map { it.attributes }
                    adapter.submit(list)
                    tvCount.text = "Total ${list.size} server • ketuk server untuk mengelola"
                    tvEmpty.visibility = if (list.isEmpty()) View.VISIBLE else View.GONE
                    list.forEach { fetchState(it.identifier) }
                } else {
                    if (handleApiError(r.code())) return
                    toast("Gagal memuat server (HTTP ${r.code()})")
                    tvEmpty.visibility = View.VISIBLE
                }
            }
            override fun onFailure(c: Call<ServerListData>, t: Throwable) {
                swipe.isRefreshing = false
                progress.visibility = View.GONE
                toast("Error: ${t.message}")
                tvEmpty.visibility = View.VISIBLE
            }
        })
    }

    private fun fetchState(identifier: String) {
        RetrofitClient.clientApi().getResources(identifier)
            .enqueue(object : Callback<ResourceData> {
                override fun onResponse(c: Call<ResourceData>, r: Response<ResourceData>) {
                    if (!r.isSuccessful) {
                        if (handleApiError(r.code())) return
                        if (r.code() >= 500) {
                            adapter.updateState(identifier,
                                "DAEMON OFFLINE (node tidak merespons) • $identifier", Color.GRAY)
                        }
                        return
                    }
                    val a = r.body()?.attributes ?: return
                    val warna = when (a.state) {
                        "running" -> Color.parseColor("#4CAF50")
                        "offline" -> Color.RED
                        else -> Color.parseColor("#FF9800")
                    }
                    adapter.updateState(identifier,
                        "${a.state.uppercase()} • RAM ${formatBytes(a.resources.memory)}" +
                        " • Disk ${formatBytes(a.resources.disk)}" +
                        " • CPU ${String.format("%.1f", a.resources.cpu)}%" +
                        " • $identifier", warna)
                }
                override fun onFailure(c: Call<ResourceData>, t: Throwable) {
                    adapter.updateState(identifier,
                        "STATUS TIDAK DIKETAHUI • $identifier", Color.GRAY)
                }
            })
    }

    class ServerAdapter : RecyclerView.Adapter<ServerAdapter.VH>() {
        private val items = mutableListOf<Server>()
        private val liveText = mutableMapOf<String, String>()
        private val liveColor = mutableMapOf<String, Int>()
        var onClick: ((Server) -> Unit)? = null

        fun submit(list: List<Server>) {
            items.clear(); items.addAll(list)
            liveText.clear(); liveColor.clear()
            notifyDataSetChanged()
        }

        fun updateState(identifier: String, text: String, color: Int) {
            liveText[identifier] = text
            liveColor[identifier] = color
            val idx = items.indexOfFirst { it.identifier == identifier }
            if (idx >= 0) notifyItemChanged(idx)
        }

        class VH(v: View) : RecyclerView.ViewHolder(v) {
            val name: TextView = v.findViewById(R.id.tvTitle)
            val sub: TextView = v.findViewById(R.id.tvSubtitle)
        }

        override fun onCreateViewHolder(p: ViewGroup, t: Int): VH =
            VH(LayoutInflater.from(p.context).inflate(R.layout.item_two_line, p, false))

        override fun getItemCount() = items.size

        override fun onBindViewHolder(h: VH, pos: Int) {
            val s = items[pos]
            h.name.text = s.name
            h.name.setTextColor(Color.BLACK)
            val live = liveText[s.identifier]
            if (live != null) {
                h.sub.text = live
                h.sub.setTextColor(liveColor[s.identifier] ?: Color.GRAY)
            } else {
                h.sub.text = if (s.suspended) "SUSPENDED • ${s.identifier}"
                             else "Memuat status... • ${s.identifier}"
                h.sub.setTextColor(if (s.suspended) Color.RED else Color.GRAY)
            }
            h.itemView.setOnClickListener { onClick?.invoke(s) }
        }
    }
}
