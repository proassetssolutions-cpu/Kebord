package com.smartstudy.keyboard.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface ClipDao {
    @Query("""
        SELECT * FROM clips
        WHERE (:folderId IS NULL OR folder_id = :folderId)
          AND (:query = '' OR content LIKE '%' || :query || '%' OR title LIKE '%' || :query || '%')
        ORDER BY pinned DESC, last_used_at DESC
    """)
    fun observeClips(query: String, folderId: Long?): Flow<List<ClipItem>>

    @Query("SELECT * FROM clips WHERE id = :id")
    suspend fun getById(id: Long): ClipItem?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(item: ClipItem): Long

    @Update
    suspend fun update(item: ClipItem)

    @Delete
    suspend fun delete(item: ClipItem)

    @Query("UPDATE clips SET last_used_at = :ts WHERE id = :id")
    suspend fun touch(id: Long, ts: Long = System.currentTimeMillis())

    @Query("UPDATE clips SET pinned = :pinned WHERE id = :id")
    suspend fun setPinned(id: Long, pinned: Boolean)

    @Query("SELECT COUNT(*) FROM clips")
    suspend fun count(): Int

    @Query("SELECT * FROM clips")
    suspend fun getAll(): List<ClipItem>

    @Query("DELETE FROM clips")
    suspend fun deleteAll()
}

@Dao
interface FolderDao {
    @Query("SELECT * FROM folders ORDER BY name")
    fun observeFolders(): Flow<List<Folder>>

    @Query("SELECT * FROM folders ORDER BY name")
    suspend fun getAll(): List<Folder>

    @Query("SELECT * FROM folders WHERE id = :id")
    suspend fun getById(id: Long): Folder?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(folder: Folder): Long

    @Update
    suspend fun update(folder: Folder)

    @Delete
    suspend fun delete(folder: Folder)

    @Query("SELECT COUNT(*) FROM folders WHERE name = :name")
    suspend fun countByName(name: String): Int
}
