package com.smartstudy.keyboard.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "smart_study_settings")

class SettingsStore(private val context: Context) {

    companion object {
        val SPEED_LEVEL = intPreferencesKey("speed_level")        // 1..5
        val DEFAULT_LANG = stringPreferencesKey("default_lang")   // "ar" | "en"
        val CHUNK_SIZE = intPreferencesKey("chunk_size")          // chars per step

        const val MIN_SPEED = 1
        const val MAX_SPEED = 5

        /** delay in ms between chunks for a speed level 1..5 */
        fun delayForLevel(level: Int): Long = when (level.coerceIn(1, 5)) {
            1 -> 220L
            2 -> 140L
            3 -> 90L
            4 -> 55L
            else -> 30L
        }
    }

    val speedLevel: Flow<Int> = context.dataStore.data.map { it[SPEED_LEVEL] ?: 3 }
    val defaultLang: Flow<String> = context.dataStore.data.map { it[DEFAULT_LANG] ?: "ar" }
    val chunkSize: Flow<Int> = context.dataStore.data.map { it[CHUNK_SIZE] ?: 1 }

    suspend fun setSpeedLevel(level: Int) {
        context.dataStore.edit { it[SPEED_LEVEL] = level.coerceIn(MIN_SPEED, MAX_SPEED) }
    }

    suspend fun setDefaultLang(lang: String) {
        context.dataStore.edit { it[DEFAULT_LANG] = if (lang == "en") "en" else "ar" }
    }

    suspend fun setChunkSize(size: Int) {
        context.dataStore.edit { it[CHUNK_SIZE] = size.coerceIn(1, 10) }
    }

    suspend fun currentSpeedLevel(): Int = speedLevel.first()
    suspend fun currentChunkSize(): Int = chunkSize.first()
}
