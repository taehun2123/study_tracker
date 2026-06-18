package kr.ac.pusan.sw_term.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "users")
data class UserEntity(
    @PrimaryKey val userId: String,
    val nickname: String,
    val profileImage: String? = null,
    val groupId: String? = null,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "study_sessions")
data class StudySessionEntity(
    @PrimaryKey val sessionId: String,
    val userId: String,
    val startTime: Long,
    val endTime: Long,
    val totalTimeMs: Long,
    val pureFocusTimeMs: Long,
    val focusScore: Int,
    val warningCount: Int,
    val faceMissingCount: Int,
    val sleepyCount: Int,
    val headAwayCount: Int,
    val aiAcceptedMs: Long = 0L
)

@Entity(tableName = "distraction_events")
data class DistractionEventEntity(
    @PrimaryKey val eventId: String,
    val sessionId: String,
    val eventType: String,
    val startTime: Long,
    val endTime: Long,
    val durationMs: Long,
    val excuse: String? = null,
    val aiJudgement: String? = null
)

@Entity(tableName = "study_groups")
data class GroupEntity(
    @PrimaryKey val groupId: String,
    val groupName: String,
    val inviteCode: String,
    val createdBy: String,
    val createdAt: Long = System.currentTimeMillis()
)

data class RankingItem(
    val rank: Int,
    val nickname: String,
    val pureFocusTimeMs: Long,
    val focusScore: Int
)

enum class RankingPeriod {
    TODAY,
    MONTH,
    OVERALL
}

data class ActiveStudyItem(
    val userId: String,
    val nickname: String,
    val activeStudyTimeMs: Long,
    val updatedAtMs: Long
)

data class FeedbackResult(
    val message: String,
    val summary: String,
    val acceptedMs: Long
)

data class DailyStudySummary(
    val dayStartMs: Long,
    val pureFocusTimeMs: Long,
    val averageFocusScore: Int
)

data class StudyPlace(
    val id: String,
    val name: String,
    val category: String,
    val address: String,
    val phone: String,
    val placeUrl: String,
    val distanceMeters: Int?
)
