package com.smartstudy.keyboard.ime

import android.graphics.Typeface
import android.view.Gravity
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.smartstudy.keyboard.data.ClipItem

class ClipPanelAdapter(
    private val onInsert: (ClipItem) -> Unit,
    private val onGradual: (ClipItem) -> Unit,
    private val onPin: (ClipItem) -> Unit
) : RecyclerView.Adapter<ClipPanelAdapter.VH>() {

    private var items: List<ClipItem> = emptyList()

    fun submit(list: List<ClipItem>) {
        items = list
        notifyDataSetChanged()
    }

    class VH(val root: LinearLayout, val content: TextView, val badge: TextView,
             val insert: TextView, val gradual: TextView, val pin: TextView) : RecyclerView.ViewHolder(root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val ctx = parent.context
        val d = ctx.resources.displayMetrics.density
        val root = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding((12 * d).toInt(), (8 * d).toInt(), (12 * d).toInt(), (8 * d).toInt())
            layoutParams = RecyclerView.LayoutParams(
                RecyclerView.LayoutParams.MATCH_PARENT,
                RecyclerView.LayoutParams.WRAP_CONTENT)
            setBackgroundColor(0xFF1D2140.toInt())
        }
        val content = TextView(ctx).apply {
            setTextColor(0xFFECEFF8.toInt())
            textSize = 13f
            maxLines = 2
            gravity = Gravity.START
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val badge = TextView(ctx).apply {
            setTextColor(0xFFF0B429.toInt())
            textSize = 11f
            setPadding((6 * d).toInt(), 0, (6 * d).toInt(), 0)
        }
        fun btn(txt: String, color: Int): TextView = TextView(ctx).apply {
            text = txt
            setTextColor(color)
            textSize = 13f
            setTypeface(typeface, Typeface.BOLD)
            setPadding((10 * d).toInt(), (8 * d).toInt(), (10 * d).toInt(), (8 * d).toInt())
        }
        val insert = btn("إدراج", 0xFF22C55E.toInt())
        val gradual = btn("▶", 0xFF9AA2C8.toInt())
        val pin = btn("★", 0xFFF0B429.toInt())
        root.addView(content)
        root.addView(badge)
        root.addView(insert)
        root.addView(gradual)
        root.addView(pin)
        return VH(root, content, badge, insert, gradual, pin)
    }

    override fun getItemCount(): Int = items.size

    override fun onBindViewHolder(holder: VH, position: Int) {
        val item = items[position]
        holder.content.text = item.content
        holder.badge.text = if (item.pinned) "★" else ""
        holder.insert.setOnClickListener { onInsert(item) }
        holder.gradual.setOnClickListener { onGradual(item) }
        holder.pin.setOnClickListener { onPin(item) }
        holder.root.setOnClickListener { onInsert(item) }
        holder.root.setOnLongClickListener { onGradual(item); true }
    }
}
