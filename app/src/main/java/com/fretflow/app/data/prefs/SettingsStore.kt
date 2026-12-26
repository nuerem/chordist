package com.fretflow.app.data.prefs

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.fretflow.app.domain.model.AppThemeMode
import com.fretflow.app.domain.model.BodyTone
import com.fretflow.app.domain.model.CameraView
import com.fretflow.app.domain.model.HandStyle
import com.fretflow.app.domain.model.HighlightMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "fretflow_settings")

data class AppSettings(
    val theme: AppThemeMode = AppThemeMode.DARK,
    val leftHanded: Boolean = false,
    val defaultCamera: CameraView = CameraView.PLAYER,
    val handStyle: HandStyle = HandStyle.GHOST,
    val highlightMode: HighlightMode = HighlightMode.FINGER,
    val bodyTone: BodyTone = BodyTone.DREADNOUGHT,
    val masterVolume: Float = 0.85f,
    val metronomeVolume: Float = 0.8f,
    val hapticsEnabled: Boolean = true,
    val fretFocusLighting: Boolean = true,
    val autoStrumSpeed: Float = 1.0f,
    val dailyGoalMinutes: Int = 20,
    val metronomeSubdivision: String = "quarter",
    val metronomeTimeSignature: String = "4/4",
)

class SettingsStore(context: Context) {
    private val store = context.applicationContext.dataStore

    private object Keys {
        val THEME = stringPreferencesKey("theme")
        val LEFT_HANDED = booleanPreferencesKey("left_handed")
        val CAMERA = stringPreferencesKey("camera")
        val HAND = stringPreferencesKey("hand_style")
        val HIGHLIGHT = stringPreferencesKey("highlight")
        val TONE = stringPreferencesKey("body_tone")
        val MASTER_VOL = floatPreferencesKey("master_volume")
        val METRO_VOL = floatPreferencesKey("metronome_volume")
        val HAPTICS = booleanPreferencesKey("haptics")
        val FRET_FOCUS = booleanPreferencesKey("fret_focus")
        val AUTO_SPEED = floatPreferencesKey("auto_speed")
        val DAILY_GOAL = intPreferencesKey("daily_goal")
        val METRO_SUB = stringPreferencesKey("metro_subdivision")
        val METRO_SIG = stringPreferencesKey("metro_signature")
    }

    val settings: Flow<AppSettings> = store.data.map { p ->
        AppSettings(
            theme = runCatching { AppThemeMode.valueOf(p[Keys.THEME] ?: "DARK") }.getOrDefault(AppThemeMode.DARK),
            leftHanded = p[Keys.LEFT_HANDED] ?: false,
            defaultCamera = runCatching { CameraView.valueOf(p[Keys.CAMERA] ?: "PLAYER") }.getOrDefault(CameraView.PLAYER),
            handStyle = runCatching { HandStyle.valueOf(p[Keys.HAND] ?: "GHOST") }.getOrDefault(HandStyle.GHOST),
            highlightMode = runCatching { HighlightMode.valueOf(p[Keys.HIGHLIGHT] ?: "FINGER") }.getOrDefault(HighlightMode.FINGER),
            bodyTone = runCatching { BodyTone.valueOf(p[Keys.TONE] ?: "DREADNOUGHT") }.getOrDefault(BodyTone.DREADNOUGHT),
            masterVolume = p[Keys.MASTER_VOL] ?: 0.85f,
            metronomeVolume = p[Keys.METRO_VOL] ?: 0.8f,
            hapticsEnabled = p[Keys.HAPTICS] ?: true,
            fretFocusLighting = p[Keys.FRET_FOCUS] ?: true,
            autoStrumSpeed = p[Keys.AUTO_SPEED] ?: 1.0f,
            dailyGoalMinutes = p[Keys.DAILY_GOAL] ?: 20,
            metronomeSubdivision = p[Keys.METRO_SUB] ?: "quarter",
            metronomeTimeSignature = p[Keys.METRO_SIG] ?: "4/4",
        )
    }

    suspend fun update(transform: (AppSettings) -> AppSettings) {
        store.edit { p ->
            val cur = AppSettings(
                theme = runCatching { AppThemeMode.valueOf(p[Keys.THEME] ?: "DARK") }.getOrDefault(AppThemeMode.DARK),
                leftHanded = p[Keys.LEFT_HANDED] ?: false,
                defaultCamera = runCatching { CameraView.valueOf(p[Keys.CAMERA] ?: "PLAYER") }.getOrDefault(CameraView.PLAYER),
                handStyle = runCatching { HandStyle.valueOf(p[Keys.HAND] ?: "GHOST") }.getOrDefault(HandStyle.GHOST),
                highlightMode = runCatching { HighlightMode.valueOf(p[Keys.HIGHLIGHT] ?: "FINGER") }.getOrDefault(HighlightMode.FINGER),
                bodyTone = runCatching { BodyTone.valueOf(p[Keys.TONE] ?: "DREADNOUGHT") }.getOrDefault(BodyTone.DREADNOUGHT),
                masterVolume = p[Keys.MASTER_VOL] ?: 0.85f,
                metronomeVolume = p[Keys.METRO_VOL] ?: 0.8f,
                hapticsEnabled = p[Keys.HAPTICS] ?: true,
                fretFocusLighting = p[Keys.FRET_FOCUS] ?: true,
                autoStrumSpeed = p[Keys.AUTO_SPEED] ?: 1.0f,
                dailyGoalMinutes = p[Keys.DAILY_GOAL] ?: 20,
                metronomeSubdivision = p[Keys.METRO_SUB] ?: "quarter",
                metronomeTimeSignature = p[Keys.METRO_SIG] ?: "4/4",
            )
            val n = transform(cur)
            p[Keys.THEME] = n.theme.name; p[Keys.LEFT_HANDED] = n.leftHanded
            p[Keys.CAMERA] = n.defaultCamera.name; p[Keys.HAND] = n.handStyle.name
            p[Keys.HIGHLIGHT] = n.highlightMode.name; p[Keys.TONE] = n.bodyTone.name
            p[Keys.MASTER_VOL] = n.masterVolume; p[Keys.METRO_VOL] = n.metronomeVolume
            p[Keys.HAPTICS] = n.hapticsEnabled; p[Keys.FRET_FOCUS] = n.fretFocusLighting
            p[Keys.AUTO_SPEED] = n.autoStrumSpeed; p[Keys.DAILY_GOAL] = n.dailyGoalMinutes
            p[Keys.METRO_SUB] = n.metronomeSubdivision; p[Keys.METRO_SIG] = n.metronomeTimeSignature
        }
    }
}
