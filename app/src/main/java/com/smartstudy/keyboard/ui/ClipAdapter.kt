package com.smartstudy.keyboard.ui

import android.view.LayoutInflater
import android.view.ViewGroup
import android.widget.Button
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.smartstudy.keyboard.R
import com.smartstudy.keyboard.data.ClipItem

class ClipAdapter(
    private val onCopy: (ClipItem) -> Unit,
    private val onPin: (ClipItem) -> Unit,
    private val onEdit: (ClipItem) -> Unit
) : RecyclerView.Adapter<ClipAdapter.VH>() {

    private var items: List<ClipItem> = emptyList()
    private var folderNames: Map<Long, String> = emptyMap()

    fun submit(list: List<ClipItem>, folders: Map<Long, String>) {
        items = list
        folderNames = folders
        notifyDataSetChanged()
    }

    class VH(v: android.view.View) : RecyclerView.ViewHolder(v) {
        val title: TextView = v.findViewById(R.id.itemTitle)
        val content: TextView = v.findViewById(R.id.itemContent)
        val folder: TextView = v.findViewById(R.id.itemFolder)
        val pin: TextView = v.findViewById(R.id.itemPin)
        val btnCopy: Button = v.findViewById(R.id.btnCopy)
        val btnPin: Button = v.findViewById(R.id.btnPin)
        val btnEdit: Button = v.findViewById(R.id.btnEdit)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val v = LayoutInflater.from(parent.context).inflate(R.layout.item_clip, parent, false)
        return VH(v)
    }

    override fun getItemCount() = items.size

    override fun onBindViewHolder(holder: VH, position: Int) {
        val item = items[position]
        holder.title.text = item.title.ifEmpty { item.content.take(40) }
        holder.content.text = item.content
        holder.folder.text = item.folderId?.let { folderNames[it] } ?: ""
        holder.pin.text = if (item.pinned) "★" else "☆"
        holder.btnCopy.setOnClickListener { onCopy(item) }
        holder.btnPin.setOnClickListener { onPin(item) }
        holder.btnEdit.setOnClickListener { onEdit(item) }
        holder.itemView.setOnClickListener { onEdit(item) }
    }
}
