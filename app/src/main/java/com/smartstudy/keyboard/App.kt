package com.smartstudy.keyboard

import android.app.Application
import com.smartstudy.keyboard.data.AppDatabase
import com.smartstudy.keyboard.data.ClipRepository
import com.smartstudy.keyboard.data.SettingsStore

class App : Application() {
    val database: AppDatabase by lazy { AppDatabase.get(this) }
    val repository: ClipRepository by lazy { ClipRepository(database.clipDao(), database.folderDao()) }
    val settings: SettingsStore by lazy { SettingsStore(this) }
}
