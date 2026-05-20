package kr.ac.pusan.sw_term.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query

@Dao
interface AppDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertUser(user: UserEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSession(session: StudySessionEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertEvent(event: DistractionEventEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertGroup(group: GroupEntity)

    @Query("SELECT * FROM users WHERE userId = :userId LIMIT 1")
    suspend fun getUser(userId: String): UserEntity?

    @Query("SELECT * FROM study_sessions WHERE sessionId = :sessionId LIMIT 1")
    suspend fun getSession(sessionId: String): StudySessionEntity?

    @Query("SELECT * FROM study_sessions ORDER BY startTime DESC LIMIT :limit")
    suspend fun getRecentSessions(limit: Int = 20): List<StudySessionEntity>

    @Query("SELECT * FROM distraction_events WHERE sessionId = :sessionId ORDER BY startTime")
    suspend fun getEventsForSession(sessionId: String): List<DistractionEventEntity>

    @Query("SELECT COALESCE(SUM(pureFocusTimeMs), 0) FROM study_sessions WHERE startTime >= :dayStart")
    suspend fun getTodayFocusMs(dayStart: Long): Long

    @Query("SELECT COALESCE(AVG(focusScore), 0) FROM study_sessions WHERE startTime >= :dayStart")
    suspend fun getTodayAverageScore(dayStart: Long): Double
}
