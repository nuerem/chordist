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
import com.fretflow.app.data.prefs.V2PrefsStore
import com.fretflow.app.data.repository.BeginnerSongRepository
import com.fretflow.app.data.repository.ChangelogRepository
import com.fretflow.app.data.repository.MegaChordRepository
import com.fretflow.app.data.repository.OnboardingRepository
import com.fretflow.app.data.repository.TabSampleRepository
import com.fretflow.app.BuildConfig
import com.fretflow.app.updater.AppRelease
import com.fretflow.app.updater.GitHubUpdateManager
import com.fretflow.app.updater.UpdateCheck
import com.fretflow.app.updater.UpdateStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob

/** Manual DI container (no codegen): one graph for the whole app lifetime. */
class AppContainer(context: Context) {
    val appContext: Context = context.applicationContext
    val scope: CoroutineScope = CoroutineScope(SupervisorJob() + com.fretflow.app.core.util.MainHandlerDispatcher())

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

    // v2.0: songs library, mega chords, tab samples, onboarding, updater.
    val beginnerSongRepo = BeginnerSongRepository(jsonLoader)
    val changelogRepo = ChangelogRepository(jsonLoader)
    val onboardingRepo = OnboardingRepository(jsonLoader)
    val megaChordRepo = MegaChordRepository(jsonLoader)
    val tabSampleRepo = TabSampleRepository(appContext)
    val v2Prefs = V2PrefsStore(appContext)
    val updateStore = UpdateStore(appContext)
    val updateManager = GitHubUpdateManager()

    /** v2.0: update sheet target + share-intent navigation signal. */
    val pendingUpdate = MutableStateFlow<AppRelease?>(null)
    val importSignal = MutableStateFlow(0)

    fun checkForUpdatesNow(manual: Boolean = false) {
        scope.launch {
          try {
            val prefs = updateStore.snapshot()
            val skipped = prefs.skippedVersion.ifBlank { null }
            when (val r = updateManager.checkForUpdate(BuildConfig.VERSION_NAME, skipped)) {
                is UpdateCheck.Available -> pendingUpdate.value = r.release
                is UpdateCheck.Failed -> if (manual) {
                    android.widget.Toast.makeText(appContext, r.message, android.widget.Toast.LENGTH_LONG).show()
                }
                UpdateCheck.UpToDate -> if (manual) {
                    android.widget.Toast.makeText(
                        appContext,
                        "FretFlow 3D v${BuildConfig.VERSION_NAME} is up to date.",
                        android.widget.Toast.LENGTH_SHORT,
                    ).show()
                }
            }
            updateStore.markChecked()
          } catch (t: Throwable) {
            // Update checks are best-effort background work: never crash.
            if (manual) {
                android.widget.Toast.makeText(appContext, "Update check failed: ${t.message}", android.widget.Toast.LENGTH_LONG).show()
            }
          }
        }
    }

    fun maybeSilentUpdateCheck() {
        scope.launch {
            if (updateStore.isCheckDue(updateStore.snapshot())) checkForUpdatesNow()
        }
    }

    val guitarAudio = GuitarAudioEngine(appContext, scope)
    val bridge3d = Guitar3DBridge()
    val metronome = MetronomeEngine(scope, guitarAudio) { _, accented, _ ->
        if (haptics.enabled) haptics.beat(accented)
    }
    val tuner = TunerAudioController(appContext, scope, guitarAudio) {
        haptics.lockOn()
    }

    init {
        // Audio warm-up must never block or crash launch: samples load
        // asynchronously and every failure falls back to synthesis.
        runCatching { guitarAudio.loadSamples() }
        runCatching { guitarAudio.preloadFretted() }
    }
}
