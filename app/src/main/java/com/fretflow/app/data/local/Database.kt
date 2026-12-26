package com.fretflow.app.data.local

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Delete
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "practice_sessions")
data class PracticeSessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val startedAtMillis: Long,
    val durationSeconds: Int,
    val kind: String, // lesson | progression | chordChanges | freestyle | tuner | tab
    val referenceId: String,
    val referenceTitle: String,
    val bpm: Int = 0,
    val cleanChanges: Int = 0,
    val xpEarned: Int = 0,
)

@Entity(tableName = "chord_progress")
data class ChordProgressEntity(
    @PrimaryKey val chordId: String,
    val chordName: String,
    val mastered: Boolean = false,
    val practiceSeconds: Int = 0,
    val bestCleanInMinute: Int = 0,
    val lastPracticedAtMillis: Long = 0,
)

@Entity(tableName = "progression_bests")
data class ProgressionBestEntity(
    @PrimaryKey val progressionId: String,
    val title: String,
    val bestBpm: Int = 0,
    val completions: Int = 0,
    val lastPlayedAtMillis: Long = 0,
)

@Entity(tableName = "lesson_progress")
data class LessonProgressEntity(
    @PrimaryKey val lessonId: String,
    val completedSteps: Int = 0,
    val quizCorrect: Int = 0,
    val quizTotal: Int = 0,
    val finished: Boolean = false,
    val xpEarned: Int = 0,
)

@Entity(tableName = "custom_progressions")
data class CustomProgressionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val genre: String,
    val defaultBpm: Int,
    val barsJson: String,
    val createdAtMillis: Long,
)

@Entity(tableName = "tab_snippets")
data class TabSnippetEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val tabText: String,
    val stepsJson: String,
    val createdAtMillis: Long,
)

@Dao
interface PracticeDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertSession(s: PracticeSessionEntity): Long
    @Query("SELECT * FROM practice_sessions ORDER BY startedAtMillis DESC LIMIT :limit") fun recentSessions(limit: Int): Flow<List<PracticeSessionEntity>>
    @Query("SELECT COALESCE(SUM(durationSeconds),0) FROM practice_sessions") fun totalSeconds(): Flow<Int>
    @Query("SELECT COALESCE(SUM(durationSeconds),0) FROM practice_sessions WHERE startedAtMillis >= :since") fun secondsSince(since: Long): Flow<Int>
    @Query("SELECT * FROM practice_sessions WHERE startedAtMillis >= :since ORDER BY startedAtMillis ASC") fun sessionsSince(since: Long): Flow<List<PracticeSessionEntity>>
    @Query("SELECT COALESCE(SUM(xpEarned),0) FROM practice_sessions") fun totalXp(): Flow<Int>
}

@Dao
interface ProgressDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun upsertChord(c: ChordProgressEntity)
    @Query("SELECT * FROM chord_progress") fun allChords(): Flow<List<ChordProgressEntity>>
    @Query("SELECT * FROM chord_progress WHERE chordId = :id") suspend fun chordById(id: String): ChordProgressEntity?
    @Query("SELECT COUNT(*) FROM chord_progress WHERE mastered = 1") fun masteredCount(): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun upsertBest(b: ProgressionBestEntity)
    @Query("SELECT * FROM progression_bests") fun allBests(): Flow<List<ProgressionBestEntity>>
    @Query("SELECT * FROM progression_bests WHERE progressionId = :id") suspend fun bestById(id: String): ProgressionBestEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun upsertLesson(l: LessonProgressEntity)
    @Query("SELECT * FROM lesson_progress") fun allLessons(): Flow<List<LessonProgressEntity>>
    @Query("SELECT * FROM lesson_progress WHERE lessonId = :id") suspend fun lessonById(id: String): LessonProgressEntity?
    @Query("SELECT COALESCE(SUM(xpEarned),0) FROM lesson_progress") fun lessonXp(): Flow<Int>
}

@Dao
interface LibraryDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertProgression(p: CustomProgressionEntity): Long
    @Query("SELECT * FROM custom_progressions ORDER BY createdAtMillis DESC") fun customProgressions(): Flow<List<CustomProgressionEntity>>
    @Delete suspend fun deleteProgression(p: CustomProgressionEntity)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertTab(t: TabSnippetEntity): Long
    @Query("SELECT * FROM tab_snippets ORDER BY createdAtMillis DESC") fun tabs(): Flow<List<TabSnippetEntity>>
    @Delete suspend fun deleteTab(t: TabSnippetEntity)
}

@Database(
    entities = [
        PracticeSessionEntity::class, ChordProgressEntity::class, ProgressionBestEntity::class,
        LessonProgressEntity::class, CustomProgressionEntity::class, TabSnippetEntity::class,
    ],
    version = 1, exportSchema = false,
)
abstract class FretFlowDatabase : RoomDatabase() {
    abstract fun practiceDao(): PracticeDao
    abstract fun progressDao(): ProgressDao
    abstract fun libraryDao(): LibraryDao
}
