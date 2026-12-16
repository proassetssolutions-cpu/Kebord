package com.smartstudy.keyboard.ui

import android.os.Bundle
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.Spinner
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.smartstudy.keyboard.App
import com.smartstudy.keyboard.R
import com.smartstudy.keyboard.data.Folder
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class EditClipActivity : AppCompatActivity() {

    private val repo get() = (application as App).repository
    private var clipId = 0L
    private var folders: List<Folder> = emptyList()
    private lateinit var spinner: Spinner

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_edit)
        title = getString(R.string.app_name)

        val editTitle = findViewById<EditText>(R.id.editTitle)
        val editContent = findViewById<EditText>(R.id.editContent)
        spinner = findViewById(R.id.folderSpinner)

        clipId = intent.getLongExtra("id", 0L)
        editTitle.setText(intent.getStringExtra("title") ?: "")
        editContent.setText(intent.getStringExtra("content") ?: "")
        val folderId = intent.getLongExtra("folderId", -1L)

        lifecycleScope.launch {
            folders = repo.observeFolders().first()
            val labels = listOf("بدون مجلد") + folders.map { it.name }
            spinner.adapter = ArrayAdapter(
                this@EditClipActivity,
                android.R.layout.simple_spinner_dropdown_item, labels)
            val idx = folders.indexOfFirst { it.id == folderId }
            if (idx >= 0) spinner.setSelection(idx + 1)
        }

        findViewById<Button>(R.id.btnSave).setOnClickListener {
            val content = editContent.text.toString()
            if (content.isBlank()) {
                Toast.makeText(this, "النص فارغ", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            val pos = spinner.selectedItemPosition
            val fid: Long? = if (pos <= 0) null else folders.getOrNull(pos - 1)?.id
            lifecycleScope.launch {
                try {
                    repo.save(content, editTitle.text.toString(), fid, clipId)
                    finish()
                } catch (e: Exception) {
                    Toast.makeText(this@EditClipActivity, "تعذر الحفظ: ${e.message}", Toast.LENGTH_SHORT).show()
                }
            }
        }

        findViewById<Button>(R.id.btnDelete).setOnClickListener {
            if (clipId == 0L) { finish(); return@setOnClickListener }
            AlertDialog.Builder(this)
                .setTitle(R.string.delete)
                .setPositiveButton(R.string.delete) { _, _ ->
                    lifecycleScope.launch {
                        repo.getClip(clipId)?.let { repo.delete(it) }
                        finish()
                    }
                }
                .setNegativeButton(R.string.cancel, null)
                .show()
        }
    }
}
