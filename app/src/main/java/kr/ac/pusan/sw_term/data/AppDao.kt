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

    @Query("SELECT * FROM study_groups WHERE groupId = :groupId LIMIT 1")
    suspend fun getGroup(groupId: String): GroupEntity?

    @Query("SELECT * FROM study_groups WHERE inviteCode = :inviteCode LIMIT 1")
    suspend fun getGroupByInviteCode(inviteCode: String): GroupEntity?

    @Query("SELECT * FROM study_sessions WHERE sessionId = :sessionId LIMIT 1")
    suspend fun getSession(sessionId: String): StudySessionEntity?

    @Query("SELECT * FROM study_sessions WHERE userId = :userId ORDER BY startTime DESC LIMIT :limit")
    suspend fun getRecentSessionsForUser(userId: String, limit: Int = 20): List<StudySessionEntity>

    // Keep this ordering formula aligned with StudyCalculator.rankingScore().
    @Query(
        "SELECT * FROM study_sessions WHERE userId = :userId " +
            "ORDER BY ((pureFocusTimeMs / 60000.0) * 0.7 + (focusScore * 0.3)) DESC, endTime DESC LIMIT 1"
    )
    suspend fun getBestSessionForUser(userId: String): StudySessionEntity?

    @Query("SELECT * FROM study_sessions WHERE userId = :userId AND startTime >= :dayStart AND startTime < :dayEnd ORDER BY startTime DESC")
    suspend fun getSessionsForDay(userId: String, dayStart: Long, dayEnd: Long): List<StudySessionEntity>

    @Query("SELECT * FROM distraction_events WHERE sessionId = :sessionId ORDER BY startTime")
    suspend fun getEventsForSession(sessionId: String): List<DistractionEventEntity>

    @Query("SELECT COALESCE(SUM(pureFocusTimeMs), 0) FROM study_sessions WHERE userId = :userId AND startTime >= :dayStart AND startTime < :dayEnd")
    suspend fun getFocusMsForDay(userId: String, dayStart: Long, dayEnd: Long): Long

    @Query("SELECT COALESCE(AVG(focusScore), 0) FROM study_sessions WHERE userId = :userId AND startTime >= :dayStart AND startTime < :dayEnd")
    suspend fun getAverageScoreForDay(userId: String, dayStart: Long, dayEnd: Long): Double
}
