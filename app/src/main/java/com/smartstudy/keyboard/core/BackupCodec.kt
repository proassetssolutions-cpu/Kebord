package com.smartstudy.keyboard.core

import org.json.JSONArray
import org.json.JSONObject

data class BackupClip(
    val content: String,
    val title: String,
    val folderName: String?,
    val pinned: Boolean,
    val createdAt: Long
)

/** Pure JSON encode/decode for backup files (no Android dependencies). */
object BackupCodec {

    const val VERSION = 1

    fun encode(clips: List<BackupClip>, folderNames: List<String>): String {
        val root = JSONObject()
        root.put("version", VERSION)
        root.put("app", "SmartStudyKeyboard")
        root.put("exportedAt", System.currentTimeMillis())
        val foldersArr = JSONArray()
        folderNames.forEach { foldersArr.put(it) }
        root.put("folders", foldersArr)
        val clipsArr = JSONArray()
        clips.forEach { c ->
            val o = JSONObject()
            o.put("content", c.content)
            o.put("title", c.title)
            o.put("folder", c.folderName ?: JSONObject.NULL)
            o.put("pinned", c.pinned)
            o.put("createdAt", c.createdAt)
            clipsArr.put(o)
        }
        root.put("clips", clipsArr)
        return root.toString(2)
    }

    fun decode(json: String): Pair<List<BackupClip>, List<String>> {
        val root = JSONObject(json)
        val folders = mutableListOf<String>()
        root.optJSONArray("folders")?.let { arr ->
            for (i in 0 until arr.length()) folders.add(arr.getString(i))
        }
        val clips = mutableListOf<BackupClip>()
        root.optJSONArray("clips")?.let { arr ->
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val content = o.getString("content")
                if (content.isBlank()) continue
                clips.add(
                    BackupClip(
                        content = content,
                        title = o.optString("title", ""),
                        folderName = if (o.isNull("folder")) null else o.optString("folder"),
                        pinned = o.optBoolean("pinned", false),
                        createdAt = o.optLong("createdAt", 0L)
                    )
                )
            }
        }
        return clips to folders
    }
}
