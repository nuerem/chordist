package com.fretflow.app.updater

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.updateDataStore by preferencesDataStore(name = "fretflow_updates")

data class UpdatePrefs(
    val autoCheckEnabled: Boolean = true,
    val lastCheckAt: Long = 0L,
    val skippedVersion: String = "",
    val remindAt: Long = 0L,
)

/**
 * Update-check cadence: a silent check at most once per 24 hours, and only
 * when auto-check is enabled. Skip stamps the exact tag; Remind Later defers
 * by 24 hours. All decisions persist locally - no account, no tracking.
 */
class UpdateStore(context: Context) {
    private val store = context.applicationContext.updateDataStore

    private object Keys {
        val AUTO = booleanPreferencesKey("auto_check")
        val LAST_CHECK = longPreferencesKey("last_check_at")
        val SKIPPED = stringPreferencesKey("skipped_version")
        val REMIND_AT = longPreferencesKey("remind_at")
    }

    val prefs: Flow<UpdatePrefs> = store.data.map { p ->
        UpdatePrefs(
            autoCheckEnabled = p[Keys.AUTO] ?: true,
            lastCheckAt = p[Keys.LAST_CHECK] ?: 0L,
            skippedVersion = p[Keys.SKIPPED] ?: "",
            remindAt = p[Keys.REMIND_AT] ?: 0L,
        )
    }

    suspend fun snapshot(): UpdatePrefs = prefs.first()

    /** True when a silent check is due right now (24h gate + remind gate). */
    fun isCheckDue(p: UpdatePrefs, now: Long = System.currentTimeMillis()): Boolean {
        if (!p.autoCheckEnabled) return false
        if (p.remindAt > now) return false
        if (p.lastCheckAt == 0L) return true
        return now - p.lastCheckAt >= DAY_MS
    }

    suspend fun markChecked() = store.edit { it[Keys.LAST_CHECK] = System.currentTimeMillis() }

    suspend fun skipVersion(tag: String) = store.edit {
        it[Keys.SKIPPED] = tag
        it[Keys.REMIND_AT] = 0L
        it[Keys.LAST_CHECK] = System.currentTimeMillis()
    }

    suspend fun remindLater() = store.edit {
        it[Keys.REMIND_AT] = System.currentTimeMillis() + DAY_MS
    }

    suspend fun setAutoCheck(enabled: Boolean) = store.edit { it[Keys.AUTO] = enabled }

    suspend fun clearSkip() = store.edit {
        it[Keys.SKIPPED] = ""
        it[Keys.REMIND_AT] = 0L
    }

    companion object { const val DAY_MS = 24L * 60L * 60L * 1000L }
}
