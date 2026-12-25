package com.example

import android.app.Application
import androidx.room.Room
import com.dwgpro.engine.DwgEngineManager
import com.example.data.CadDatabase
import com.example.data.DrawingRepository
import com.example.data.SettingsRepository

class AppContainer(application: Application) {
    val database: CadDatabase = Room.databaseBuilder(
        application,
        CadDatabase::class.java,
        "dwg_pro_editor.db"
    ).fallbackToDestructiveMigration(dropAllTables = true).build()

    val drawingRepository = DrawingRepository(application, database.cadDao())
    val settingsRepository = SettingsRepository(application)

    init {
        DwgEngineManager.initialize(context = application)
    }
}

class CadApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
