package com.pterodactyl_app.adapter

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.pterodactyl_app.R

class TwoLineAdapter : RecyclerView.Adapter<TwoLineAdapter.VH>() {

    class Item(val title: String, val subtitle: String, val tag: Any? = null)

    var onClick: ((Item) -> Unit)? = null
    var onLongClick: ((Item) -> Unit)? = null

    private val items = mutableListOf<Item>()

    fun submit(list: List<Item>) {
        items.clear()
        items.addAll(list)
        notifyDataSetChanged()
    }

    class VH(v: View) : RecyclerView.ViewHolder(v) {
        val tvTitle: TextView = v.findViewById(R.id.tvTitle)
        val tvSub: TextView = v.findViewById(R.id.tvSubtitle)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val v = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_two_line, parent, false)
        return VH(v)
    }

    override fun getItemCount(): Int = items.size

    override fun onBindViewHolder(h: VH, pos: Int) {
        val item = items[pos]
        h.tvTitle.text = item.title
        h.tvSub.text = item.subtitle
        h.itemView.setOnClickListener { _ -> onClick?.invoke(item) }
        h.itemView.setOnLongClickListener { _ ->
            onLongClick?.invoke(item)
            true
        }
    }
}
