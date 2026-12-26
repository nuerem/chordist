package com.fretflow.app.di

import android.content.Context
import androidx.room.Room
import com.fretflow.app.audio.GuitarAudioEngine
import com.fretflow.app.audio.MetronomeEngine
import com.fretflow.app.audio.TunerAudioController
import com.fretflow.app.bridge.Guitar3DBridge
import com.fretflow.app.core.util.Haptics
import com.fretflow.app.data.local.FretFlowDatabase
import com.fretflow.app.data.prefs.SettingsStore
import com.fretflow.app.data.repository.AssetJsonLoader
import com.fretflow.app.data.repository.ChordRepository
import com.fretflow.app.data.repository.LessonRepository
import com.fretflow.app.data.repository.PracticeRepository
import com.fretflow.app.data.repository.ScaleRepository
import com.fretflow.app.data.repository.SongRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/** Manual DI container (no codegen): one graph for the whole app lifetime. */
class AppContainer(context: Context) {
    val appContext: Context = context.applicationContext
    val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    val database: FretFlowDatabase = Room.databaseBuilder(
        appContext, FretFlowDatabase::class.java, "fretflow.db"
    ).fallbackToDestructiveMigration().build()

    val settingsStore = SettingsStore(appContext)
    val haptics = Haptics(appContext)
    val jsonLoader = AssetJsonLoader(appContext)

    val chordRepo = ChordRepository(jsonLoader)
    val scaleRepo = ScaleRepository(jsonLoader)
    val lessonRepo = LessonRepository(jsonLoader)
    val songRepo = SongRepository(jsonLoader, database)
    val practiceRepo = PracticeRepository(database)

    val guitarAudio = GuitarAudioEngine(appContext, scope)
    val bridge3d = Guitar3DBridge()
    val metronome = MetronomeEngine(scope, guitarAudio) { _, accented, _ ->
        if (haptics.enabled) haptics.beat(accented)
    }
    val tuner = TunerAudioController(appContext, scope, guitarAudio) {
        haptics.lockOn()
    }

    init {
        guitarAudio.loadSamples()
        guitarAudio.preloadFretted()
    }
}
