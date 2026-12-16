package com.smartstudy.keyboard.data

import kotlinx.coroutines.flow.Flow

class ClipRepository(private val clips: ClipDao, private val folders: FolderDao) {

    fun observeClips(query: String = "", folderId: Long? = null): Flow<List<ClipItem>> =
        clips.observeClips(query.trim(), folderId)

    fun observeFolders(): Flow<List<Folder>> = folders.observeFolders()

    suspend fun save(content: String, title: String = "", folderId: Long? = null, id: Long = 0): Long {
        val trimmed = content.trim()
        require(trimmed.isNotEmpty()) { "content empty" }
        val now = System.currentTimeMillis()
        return if (id == 0L) {
            clips.insert(ClipItem(content = trimmed, title = title.trim(), folderId = folderId,
                createdAt = now, updatedAt = now, lastUsedAt = now))
        } else {
            val old = clips.getById(id)
            val item = (old ?: ClipItem(id = id, content = trimmed)).copy(
                content = trimmed, title = title.trim(), folderId = folderId, updatedAt = now)
            clips.update(item)
            item.id
        }
    }

    suspend fun delete(item: ClipItem) = clips.delete(item)
    suspend fun setPinned(id: Long, pinned: Boolean) = clips.setPinned(id, pinned)
    suspend fun touch(id: Long) = clips.touch(id)
    suspend fun getClip(id: Long): ClipItem? = clips.getById(id)

    suspend fun createFolder(name: String): Long {
        val clean = name.trim()
        require(clean.isNotEmpty()) { "folder name empty" }
        return folders.insert(Folder(name = clean))
    }

    suspend fun renameFolder(folder: Folder, newName: String) {
        val clean = newName.trim()
        require(clean.isNotEmpty()) { "folder name empty" }
        folders.update(folder.copy(name = clean))
    }

    suspend fun deleteFolder(folder: Folder) = folders.delete(folder)
    suspend fun allClips(): List<ClipItem> = clips.getAll()
    suspend fun allFolders(): List<Folder> = folders.getAll()
    suspend fun clearClips() = clips.deleteAll()

    suspend fun importAll(items: List<ClipItem>, folderNames: List<String>) {
        for (name in folderNames.distinct()) {
            if (folders.countByName(name) == 0) folders.insert(Folder(name = name))
        }
        items.forEach { clips.insert(it) }
    }
}
