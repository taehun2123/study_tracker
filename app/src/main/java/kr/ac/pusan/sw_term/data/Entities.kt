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

data class FeedbackResult(
    val message: String,
    val judgement: String,
    val acceptedMs: Long
)
