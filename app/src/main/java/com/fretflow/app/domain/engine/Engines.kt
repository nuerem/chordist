package com.fretflow.app.domain.engine

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/** Tempo ramp: +5 BPM every N bars, capped. Drives the Loop Trainer. */
class TempoRampController(
    private val scope: CoroutineScope,
    private val initialBpm: Int,
    private val rampEnabled: Boolean,
    private val beatsPerBar: Int = 4,
) {
    private val _bpm = MutableStateFlow(initialBpm)
    val bpm: StateFlow<Int> = _bpm
    private var barsElapsed = 0
    private var job: Job? = null

    fun start() {
        job?.cancel()
        barsElapsed = 0
        _bpm.value = initialBpm
        if (!rampEnabled) return
        job = scope.launch {
            while (isActive) {
                delay(beatsPerBar * 60000L / _bpm.value.coerceAtLeast(1))
                barsElapsed++
                if (barsElapsed % 4 == 0 && _bpm.value < 220) {
                    _bpm.value = (_bpm.value + 5).coerceAtMost(220)
                }
            }
        }
    }

    fun setBpm(value: Int) { _bpm.value = value.coerceIn(30, 220) }
    fun stop() { job?.cancel(); job = null }
    fun currentBpm(): Int = _bpm.value
}

/** Practice session timing + XP accrual shared by drills and the loop trainer. */
class PracticeSessionEngine(private val scope: CoroutineScope) {
    private val _elapsedSeconds = MutableStateFlow(0)
    val elapsedSeconds: StateFlow<Int> = _elapsedSeconds
    private val _active = MutableStateFlow(false)
    val active: StateFlow<Boolean> = _active
    private var job: Job? = null
    private var startedAt = 0L

    fun start() {
        if (_active.value) return
        _active.value = true
        startedAt = System.currentTimeMillis()
        job = scope.launch {
            while (isActive) {
                _elapsedSeconds.value = ((System.currentTimeMillis() - startedAt) / 1000).toInt()
                delay(500)
            }
        }
    }

    fun stop(): Int {
        _active.value = false
        job?.cancel(); job = null
        return _elapsedSeconds.value
    }

    fun reset() { stop(); _elapsedSeconds.value = 0 }

    companion object {
        /** 1 XP per 10 seconds of focused practice, minimum 5 per session. */
        fun xpForSeconds(seconds: Int): Int = maxOf(5, seconds / 10)
    }
}

data class Achievement(
    val id: String,
    val title: String,
    val description: String,
    val iconResName: String,
    val unlocked: Boolean,
    val progressLabel: String,
)

object AchievementEvaluator {
    fun evaluate(
        totalMinutes: Int,
        masteredChords: Int,
        lessonsFinished: Int,
        bestProgressionBpm: Int,
        currentStreakDays: Int,
        totalXp: Int,
    ): List<Achievement> = listOf(
        Achievement("first-strum", "First Strum", "Complete your first practice session", "ic_practice", totalMinutes >= 1, "${minOf(totalMinutes, 1)}/1 min"),
        Achievement("steady-hand", "Steady Hand", "Practice 30 total minutes", "ic_timer", totalMinutes >= 30, "${minOf(totalMinutes, 30)}/30 min"),
        Achievement("marathon", "Studio Marathon", "Practice 300 total minutes", "ic_flame", totalMinutes >= 300, "${minOf(totalMinutes, 300)}/300 min"),
        Achievement("chord-collector", "Chord Collector", "Master 10 chords", "ic_chords", masteredChords >= 10, "${minOf(masteredChords, 10)}/10 chords"),
        Achievement("shredder-seed", "Barre Breakthrough", "Master 5 barre chords", "ic_award", masteredChords >= 25, "${minOf(masteredChords, 25)}/25 chords milestone"),
        Achievement("scholar", "Six-String Scholar", "Finish 5 lessons", "ic_learn", lessonsFinished >= 5, "${minOf(lessonsFinished, 5)}/5 lessons"),
        Achievement("graduate", "Full Song Graduate", "Finish all 20 lessons", "ic_star", lessonsFinished >= 20, "${minOf(lessonsFinished, 20)}/20 lessons"),
        Achievement("tempo-titan", "Tempo Titan", "Reach 140 BPM on any progression", "ic_metronome", bestProgressionBpm >= 140, "${minOf(bestProgressionBpm, 140)}/140 BPM"),
        Achievement("streak", "On Fire", "Keep a 3-day practice streak", "ic_flame", currentStreakDays >= 3, "${minOf(currentStreakDays, 3)}/3 days"),
        Achievement("xp1000", "Thousand Notes", "Earn 1,000 XP", "ic_spark", totalXp >= 1000, "${minOf(totalXp, 1000)}/1000 XP"),
    )
}
