package com.pterodactyl_app

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView

object ServerTabs {

    private val tabs = listOf(
        "detail" to "Overview",
        "console" to "Console",
        "files" to "Files",
        "backups" to "Backups",
        "databases" to "Databases",
        "subusers" to "Subusers",
        "schedules" to "Schedules",
        "allocations" to "Network",
        "startup" to "Startup"
    )

    fun install(activity: Activity, current: String) {
        val uuid = activity.intent.getStringExtra("server_uuid") ?: ""
        val content = activity.findViewById<FrameLayout>(android.R.id.content)
        val oldRoot = content.getChildAt(0) ?: return
        content.removeView(oldRoot)

        val wrapper = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT)
        }
        val hsv = HorizontalScrollView(activity).apply {
            setBackgroundColor(0xFF263238.toInt())
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT)
        }
        val row = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
        }

        var selected: TextView? = null
        tabs.forEach { (key, label) ->
            if (key != current && intentFor(activity, key, uuid) == null) return@forEach
            val tv = TextView(activity).apply {
                text = label
                textSize = 13f
                setPadding(dp(activity, 16), dp(activity, 11), dp(activity, 16), dp(activity, 11))
                if (key == current) {
                    setTextColor(Color.WHITE)
                    setTypeface(typeface, Typeface.BOLD)
                    setBackgroundColor(0xFF1976D2.toInt())
                    selected = this
                } else {
                    setTextColor(0xFFCFD8DC.toInt())
                    setOnClickListener {
                        intentFor(activity, key, uuid)?.let { activity.startActivity(it) }
                    }
                }
            }
            row.addView(tv)
        }

        hsv.addView(row)
        wrapper.addView(hsv)
        wrapper.addView(oldRoot)
        content.addView(wrapper)
        hsv.post { selected?.let { hsv.smoothScrollTo(maxOf(0, it.left - dp(activity, 40)), 0) } }
        if (current == "detail") hideOldMenu(activity)
    }

    private fun intentFor(activity: Activity, key: String, uuid: String): Intent? {
        val cls: Class<*> = when (key) {
            "detail" -> ServerDetailActivity::class.java
            "backups", "databases", "subusers", "schedules", "allocations", "startup" ->
                GenericListActivity::class.java
            "console" -> findClass("ConsoleActivity", "ConsoleLogActivity", "LiveConsoleActivity")
                ?: return null
            "files" -> findClass("FileManagerActivity", "FileActivity", "FilesActivity", "FileBrowserActivity")
                ?: return null
            else -> return null
        }
        val intent = Intent(activity, cls)
            .putExtra("server_uuid", uuid)
            .putExtra("type", key)
        if (key == "detail") {
            intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }
        return intent
    }

    private fun findClass(vararg names: String): Class<*>? {
        for (n in names) {
            try {
                return Class.forName("com.pterodactyl_app.$n")
            } catch (e: Throwable) {
            }
        }
        return null
    }

    private fun hideOldMenu(activity: Activity) {
        val labels = setOf(
            "MENU SERVER", "CONSOLE / LOG LIVE", "FILE MANAGER", "BACKUPS",
            "DATABASES", "SUBUSERS", "SCHEDULES", "NETWORK ALLOCATIONS",
            "STARTUP DAN VARIABLES"
        )
        fun walk(v: View) {
            if (v is TextView && v.text.toString().trim().uppercase() in labels) {
                v.visibility = View.GONE
            }
            if (v is ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))
        }
        walk(activity.findViewById(android.R.id.content))
    }

    private fun dp(a: Activity, v: Int): Int =
        (v * a.resources.displayMetrics.density).toInt()
}
