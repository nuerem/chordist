package com.fretflow.app.data.prefs

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.v2DataStore by preferencesDataStore(name = "fretflow_v2")

/** v2.0 preferences: onboarding outcome, guitar finish, focus goals and the
 *  optional user-supplied Gemini key (stored only on-device). */
data class V2Prefs(
    val onboardingDone: Boolean = false,
    val skillLevel: String = "ABSOLUTE_BEGINNER",
    val focusGoals: List<String> = emptyList(),
    val guitarFinish: String = "sitka",
    val dailyGoalMinutes: Int = 0, // 0 = follow the v1 setting
    val roadmapStartedAt: Long = 0L,
    val geminiApiKey: String = "",
    val geminiModel: String = "gemini-2.5-flash",
)

class V2PrefsStore(context: Context) {
    private val store = context.applicationContext.v2DataStore

    private object Keys {
        val ONBOARDING_DONE = booleanPreferencesKey("onboarding_done")
        val SKILL = stringPreferencesKey("skill_level")
        val FOCUS = stringPreferencesKey("focus_goals")
        val FINISH = stringPreferencesKey("guitar_finish")
        val DAILY_GOAL = intPreferencesKey("daily_goal_override")
        val ROADMAP_START = longPreferencesKey("roadmap_started_at")
        val GEMINI_KEY = stringPreferencesKey("gemini_api_key")
        val GEMINI_MODEL = stringPreferencesKey("gemini_model")
    }

    val prefs: Flow<V2Prefs> = store.data.map { p ->
        V2Prefs(
            onboardingDone = p[Keys.ONBOARDING_DONE] ?: false,
            skillLevel = p[Keys.SKILL] ?: "ABSOLUTE_BEGINNER",
            focusGoals = (p[Keys.FOCUS] ?: "").split(",").filter { it.isNotBlank() },
            guitarFinish = p[Keys.FINISH] ?: "sitka",
            dailyGoalMinutes = p[Keys.DAILY_GOAL] ?: 0,
            roadmapStartedAt = p[Keys.ROADMAP_START] ?: 0L,
            geminiApiKey = p[Keys.GEMINI_KEY] ?: "",
            geminiModel = p[Keys.GEMINI_MODEL] ?: "gemini-2.5-flash",
        )
    }

    suspend fun setFinish(finish: String) = store.edit { it[Keys.FINISH] = finish }

    suspend fun setGemini(key: String, model: String) = store.edit {
        it[Keys.GEMINI_KEY] = key.trim()
        it[Keys.GEMINI_MODEL] = model.ifBlank { "gemini-2.5-flash" }
    }

    suspend fun completeOnboarding(skillLevel: String, focusGoals: List<String>, dailyGoalMinutes: Int) =
        store.edit { p ->
            p[Keys.ONBOARDING_DONE] = true
            p[Keys.SKILL] = skillLevel
            p[Keys.FOCUS] = focusGoals.joinToString(",")
            p[Keys.DAILY_GOAL] = dailyGoalMinutes
            if ((p[Keys.ROADMAP_START] ?: 0L) == 0L) {
                p[Keys.ROADMAP_START] = System.currentTimeMillis()
            }
        }

    suspend fun resetOnboarding() = store.edit { p ->
        p[Keys.ONBOARDING_DONE] = false
        p[Keys.ROADMAP_START] = 0L
    }
}

object GuitarFinishes {
    val ALL = listOf(
        "sitka" to "Sitka Spruce",
        "sunburst" to "Sunburst Amber",
        "mahogany" to "Mahogany Dark",
        "obsidian" to "Obsidian Matte",
        "nylon" to "Nylon Cedar",
    )

    fun label(id: String): String = ALL.firstOrNull { it.first == id }?.second ?: "Sitka Spruce"
}
