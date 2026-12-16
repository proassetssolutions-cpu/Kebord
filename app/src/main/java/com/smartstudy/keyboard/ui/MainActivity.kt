package com.smartstudy.keyboard.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.smartstudy.keyboard.App
import com.smartstudy.keyboard.R
import com.smartstudy.keyboard.data.BackupManager
import com.smartstudy.keyboard.data.ClipItem
import com.smartstudy.keyboard.data.Folder
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

class MainActivity : AppCompatActivity() {

    private val repo get() = (application as App).repository
    private val settings get() = (application as App).settings
    private lateinit var backup: BackupManager
    private lateinit var adapter: ClipAdapter
    private lateinit var recycler: RecyclerView
    private lateinit var emptyView: TextView
    private lateinit var searchBox: EditText
    private lateinit var folderChips: LinearLayout

    private var selectedFolderId: Long? = null
    private var currentFolders: List<Folder> = emptyList()

    private val exportLauncher = registerForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri == null) return@registerForActivityResult
        lifecycleScope.launch {
            try {
                val n = backup.exportTo(uri)
                toast("تم تصدير $n نصاً")
            } catch (e: Exception) {
                toast("فشل التصدير: ${e.message}")
            }
        }
    }

    private val importLauncher = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@registerForActivityResult
        lifecycleScope.launch {
            try {
                val n = backup.importFrom(uri)
                toast("تم استيراد $n نصاً")
            } catch (e: Exception) {
                toast("فشل الاستيراد: ${e.message}")
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        backup = BackupManager(this, repo)

        recycler = findViewById(R.id.clipRecycler)
        emptyView = findViewById(R.id.emptyView)
        searchBox = findViewById(R.id.searchBox)
        folderChips = findViewById(R.id.folderChips)

        adapter = ClipAdapter(
            onCopy = { item ->
                val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                cm.setPrimaryClip(ClipData.newPlainText("smart-study", item.content))
                toast("تم نسخ النص")
            },
            onPin = { item ->
                lifecycleScope.launch {
                    repo.setPinned(item.id, !item.pinned)
                }
            },
            onEdit = { item -> openEdit(item) }
        )
        recycler.layoutManager = LinearLayoutManager(this)
        recycler.adapter = adapter

        findViewById<Button>(R.id.btnAdd).setOnClickListener { openEdit(null) }
        findViewById<Button>(R.id.btnExport).setOnClickListener {
            exportLauncher.launch("smart-study-backup-${System.currentTimeMillis()}.json")
        }
        findViewById<Button>(R.id.btnImport).setOnClickListener {
            importLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
        }
        findViewById<Button>(R.id.btnImeSettings).setOnClickListener {
            startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS))
        }
        findViewById<Button>(R.id.btnFolders).setOnClickListener { showFoldersDialog() }

        searchBox.addTextChangedListener(SimpleTextWatcher { observeClips() })

        lifecycleScope.launch {
            repo.observeFolders().collectLatest { folders ->
                currentFolders = folders
                renderChips()
            }
        }
        observeClips()
    }

    private fun observeClips() {
        lifecycleScope.launch {
            repo.observeClips(searchBox.text?.toString() ?: "", selectedFolderId)
                .collectLatest { list ->
                    adapter.submit(list, currentFolders.associateBy({ it.id }, { it.name }))
                    emptyView.visibility = if (list.isEmpty()) android.view.View.VISIBLE else android.view.View.GONE
                }
        }
    }

    private fun renderChips() {
        folderChips.removeAllViews()
        val d = resources.displayMetrics.density
        fun chip(label: String, selected: Boolean, onClick: () -> Unit) {
            val tv = TextView(this).apply {
                text = label
                setTextColor(if (selected) 0xFF14172B.toInt() else 0xFFECEFF8.toInt())
                setBackgroundColor(if (selected) 0xFFF0B429.toInt() else 0xFF1D2140.toInt())
                setPadding((14 * d).toInt(), (8 * d).toInt(), (14 * d).toInt(), (8 * d).toInt())
                val lp = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                lp.marginEnd = (8 * d).toInt()
                layoutParams = lp
                setOnClickListener { onClick() }
            }
            folderChips.addView(tv)
        }
        chip(getString(R.string.all_folders), selectedFolderId == null) {
            selectedFolderId = null; renderChips(); observeClips()
        }
        for (f in currentFolders) {
            chip(f.name, selectedFolderId == f.id) {
                selectedFolderId = f.id; renderChips(); observeClips()
            }
        }
    }

    private fun openEdit(item: ClipItem?) {
        val i = Intent(this, EditClipActivity::class.java)
        if (item != null) {
            i.putExtra("id", item.id)
            i.putExtra("title", item.title)
            i.putExtra("content", item.content)
            i.putExtra("folderId", item.folderId ?: -1L)
        }
        startActivity(i)
    }

    private fun showFoldersDialog() {
        val names = currentFolders.map { it.name }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle(R.string.folders)
            .setItems(names + arrayOf("➕ مجلد جديد…", "✏️ إعادة تسمية المحدد", "🗑 حذف المحدد")) { _, which ->
                when {
                    which < currentFolders.size -> {
                        selectedFolderId = currentFolders[which].id
                        renderChips(); observeClips()
                    }
                    which == currentFolders.size -> promptNewFolder()
                    which == currentFolders.size + 1 -> promptRenameFolder()
                    else -> confirmDeleteFolder()
                }
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun promptNewFolder() {
        val input = EditText(this)
        AlertDialog.Builder(this)
            .setTitle("مجلد جديد")
            .setView(input)
            .setPositiveButton(R.string.save) { _, _ ->
                lifecycleScope.launch {
                    try { repo.createFolder(input.text.toString()); toast("تم إنشاء المجلد") }
                    catch (e: Exception) { toast("اسم مستخدم أو غير صالح") }
                }
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun promptRenameFolder() {
        val f = currentFolders.firstOrNull { it.id == selectedFolderId } ?: return toast("اختر مجلداً أولاً")
        val input = EditText(this).apply { setText(f.name) }
        AlertDialog.Builder(this)
            .setTitle("إعادة تسمية")
            .setView(input)
            .setPositiveButton(R.string.save) { _, _ ->
                lifecycleScope.launch {
                    try { repo.renameFolder(f, input.text.toString()); toast("تم") }
                    catch (e: Exception) { toast("اسم غير صالح") }
                }
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun confirmDeleteFolder() {
        val f = currentFolders.firstOrNull { it.id == selectedFolderId } ?: return toast("اختر مجلداً أولاً")
        AlertDialog.Builder(this)
            .setTitle("حذف المجلد؟")
            .setMessage("ستبقى النصوص بدون مجلد.")
            .setPositiveButton(R.string.delete) { _, _ ->
                lifecycleScope.launch {
                    repo.deleteFolder(f)
                    selectedFolderId = null
                }
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun toast(msg: String) = Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
}

class SimpleTextWatcher(private val on: () -> Unit) : android.text.TextWatcher {
    override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
    override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
    override fun afterTextChanged(s: android.text.Editable?) { on() }
}
