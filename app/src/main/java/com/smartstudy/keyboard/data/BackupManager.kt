package com.smartstudy.keyboard.data

import android.content.Context
import android.net.Uri
import com.smartstudy.keyboard.core.BackupClip
import com.smartstudy.keyboard.core.BackupCodec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class BackupManager(private val context: Context, private val repo: ClipRepository) {

    suspend fun exportTo(uri: Uri): Int = withContext(Dispatchers.IO) {
        val items = repo.allClips()
        val folders = repo.allFolders().map { it.name }
        val backupItems = items.map { c ->
            BackupClip(
                content = c.content,
                title = c.title,
                folderName = c.folderId?.let { id -> repo.allFolders().firstOrNull { it.id == id }?.name },
                pinned = c.pinned,
                createdAt = c.createdAt
            )
        }
        val json = BackupCodec.encode(backupItems, folders)
        context.contentResolver.openOutputStream(uri, "wt")?.use { out ->
            out.write(json.toByteArray(Charsets.UTF_8))
        } ?: throw IllegalStateException("تعذر فتح الملف للكتابة")
        items.size
    }

    suspend fun importFrom(uri: Uri): Int = withContext(Dispatchers.IO) {
        val json = context.contentResolver.openInputStream(uri)?.use { input ->
            input.readBytes().toString(Charsets.UTF_8)
        } ?: throw IllegalStateException("تعذر فتح الملف للقراءة")
        val (items, folders) = BackupCodec.decode(json)
        val folderIdByName = mutableMapOf<String, Long?>()
        for (name in folders) {
            repo.createFolder(name)
        }
        for (f in repo.allFolders()) folderIdByName[f.name] = f.id
        items.forEach { b ->
            repo.save(
                content = b.content,
                title = b.title,
                folderId = b.folderName?.let { folderIdByName[it] },
                id = 0
            ).also { newId ->
                if (b.pinned) repo.setPinned(newId, true)
            }
        }
        items.size
    }
}
