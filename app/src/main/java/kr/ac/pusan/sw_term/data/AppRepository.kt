package kr.ac.pusan.sw_term.data

import android.content.Context
import android.net.Uri
import androidx.core.content.edit
import kr.ac.pusan.sw_term.BuildConfig
import kr.ac.pusan.sw_term.R
import kr.ac.pusan.sw_term.api.ApiClient
import kr.ac.pusan.sw_term.api.GeminiContent
import kr.ac.pusan.sw_term.api.GeminiGenerateRequest
import kr.ac.pusan.sw_term.api.GeminiPart
import kr.ac.pusan.sw_term.domain.StudyCalculator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID
import kotlin.random.Random

class AppRepository private constructor(private val context: Context) {
    private val dao = AppDatabase.get(context).dao()
    private val prefs = context.getSharedPreferences("focus_prison", Context.MODE_PRIVATE)
    private val firebaseRanking = FirebaseRankingDataSource(context)

    suspend fun loginGuest(): UserEntity = withContext(Dispatchers.IO) {
        val user = UserEntity(
            userId = prefs.getString(KEY_USER_ID, null) ?: "guest-${UUID.randomUUID()}",
            nickname = "게스트 감시대상",
            groupId = "pnu-cse-2"
        )
        prefs.edit {
            putString(KEY_USER_ID, user.userId)
            putString(KEY_NICKNAME, user.nickname)
        }
        dao.upsertUser(user)
        dao.upsertGroup(GroupEntity("pnu-cse-2", "부산대 컴공 2분반", "PNU-CSE", user.userId))
        syncUserToFirestore(user)
        user
    }

    suspend fun loginGoogle(userId: String, nickname: String, profileImage: String?): UserEntity = withContext(Dispatchers.IO) {
        val user = UserEntity(
            userId = userId,
            nickname = nickname,
            profileImage = profileImage,
            groupId = "pnu-cse-2"
        )
        prefs.edit {
            putString(KEY_USER_ID, user.userId)
            putString(KEY_NICKNAME, user.nickname)
        }
        dao.upsertUser(user)
        dao.upsertGroup(GroupEntity("pnu-cse-2", "부산대 컴공 2분반", "PNU-CSE", user.userId))
        syncUserToFirestore(user)
        user
    }

    suspend fun currentUser(): UserEntity = withContext(Dispatchers.IO) {
        val id = prefs.getString(KEY_USER_ID, null)
        id?.let { dao.getUser(it) } ?: loginGuest()
    }

    suspend fun saveSession(session: StudySessionEntity) = withContext(Dispatchers.IO) {
        dao.insertSession(session)
        val user = currentUser()
        runCatching {
            withTimeoutOrNull(FIRESTORE_UPLOAD_TIMEOUT_MS) {
                firebaseRanking.syncUser(user)
                firebaseRanking.uploadSession(user, session)
                firebaseRanking.uploadRanking(user, session)
            }
        }
    }

    suspend fun saveEvent(event: DistractionEventEntity) = withContext(Dispatchers.IO) {
        dao.insertEvent(event)
        runCatching {
            withTimeoutOrNull(FIRESTORE_EVENT_TIMEOUT_MS) {
                val user = currentUser()
                firebaseRanking.uploadEvent(user.userId, event)
            }
        }
    }

    suspend fun session(sessionId: String): StudySessionEntity? = withContext(Dispatchers.IO) {
        dao.getSession(sessionId)
    }

    suspend fun events(sessionId: String): List<DistractionEventEntity> = withContext(Dispatchers.IO) {
        dao.getEventsForSession(sessionId)
    }

    suspend fun recentSessions(): List<StudySessionEntity> = withContext(Dispatchers.IO) {
        dao.getRecentSessions()
    }

    suspend fun todaySummary(): Pair<Long, Int> = withContext(Dispatchers.IO) {
        val start = LocalDate.now().atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
        dao.getTodayFocusMs(start) to dao.getTodayAverageScore(start).toInt()
    }

    suspend fun rankings(): List<RankingItem> = withContext(Dispatchers.IO) {
        val remote = runCatching { firebaseRanking.rankings() }.getOrNull()
        if (!remote.isNullOrEmpty()) return@withContext remote
        val sessions = dao.getRecentSessions(30)
        val user = currentUser()
        val best = sessions.maxByOrNull { StudyCalculator.rankingScore(it.pureFocusTimeMs, it.focusScore) }
        listOf(
            RankingItem(1, "김OO", 4 * 60 * 60_000L + 20 * 60_000L, 92),
            RankingItem(2, "박OO", 3 * 60 * 60_000L + 55 * 60_000L, 88),
            RankingItem(3, "이OO", 3 * 60 * 60_000L + 10 * 60_000L, 86),
            RankingItem(7, user.nickname, best?.pureFocusTimeMs ?: 0L, best?.focusScore ?: 0)
        )
    }

    suspend fun feedback(session: StudySessionEntity, excuse: String): FeedbackResult = withContext(Dispatchers.IO) {
        val local = localFeedback(session, excuse)
        val key = BuildConfig.GEMINI_API_KEY.trim()
        if (key.isBlank()) return@withContext local

        val payload = """
            너는 한국어로 짧고 엄격하지만 실용적인 공부 피드백을 작성하는 AI 감시관이다.
            totalStudyTime=${StudyCalculator.formatDuration(session.totalTimeMs)}
            pureFocusTime=${StudyCalculator.formatDuration(session.pureFocusTimeMs)}
            focusScore=${session.focusScore}
            faceMissingCount=${session.faceMissingCount}
            sleepyCount=${session.sleepyCount}
            warningCount=${session.warningCount}
            excuse=$excuse
        """.trimIndent()
        runCatching {
            val response = ApiClient.gemini.createFeedback(
                model = GEMINI_MODEL,
                apiKey = key,
                request = GeminiGenerateRequest(
                    contents = listOf(GeminiContent(parts = listOf(GeminiPart(payload))))
                )
            )
            val text = response.candidates
                .firstOrNull()
                ?.content
                ?.parts
                ?.joinToString("\n") { it.text }
                .orEmpty()
            if (text.isBlank()) local else FeedbackResult(text, "AI 판정 완료", acceptedMsFor(excuse, session))
        }.getOrElse { local }
    }

    suspend fun applyFeedback(session: StudySessionEntity, feedback: FeedbackResult) = withContext(Dispatchers.IO) {
        val updated = session.copy(
            pureFocusTimeMs = session.pureFocusTimeMs + feedback.acceptedMs,
            aiAcceptedMs = feedback.acceptedMs
        )
        dao.insertSession(updated)
        runCatching {
            withTimeoutOrNull(FIRESTORE_UPLOAD_TIMEOUT_MS) {
                firebaseRanking.updateFeedback(updated, feedback)
            }
        }
    }

    fun saveWardenVideo(uri: Uri) {
        prefs.edit { putString(KEY_WARDEN_VIDEO_URI, uri.toString()) }
    }

    fun wardenVideoUri(): Uri? = prefs.getString(KEY_WARDEN_VIDEO_URI, null)?.let(Uri::parse)

    fun randomWardenVideoUri(): Uri =
        wardenVideoUri() ?: defaultWardenVideoUris().random(Random(System.nanoTime()))

    fun saveRoomVideo(uri: Uri) {
        prefs.edit { putString(KEY_ROOM_VIDEO_URI, uri.toString()) }
    }

    fun customRoomVideoUri(): Uri? = prefs.getString(KEY_ROOM_VIDEO_URI, null)?.let(Uri::parse)

    fun roomVideoUri(): Uri =
        customRoomVideoUri() ?: defaultRoomVideoUri()

    private fun defaultRoomVideoUri(): Uri =
        Uri.parse("android.resource://${context.packageName}/${R.raw.warning_teacher_v2_idle_3s}")

    private fun defaultWardenVideoUris(): List<Uri> = listOf(
        Uri.parse("android.resource://${context.packageName}/${R.raw.warning_teacher_v2_vertical_face_center}"),
        Uri.parse("android.resource://${context.packageName}/${R.raw.warning_teacher_0625_vertical_follow}")
    )

    private fun localFeedback(session: StudySessionEntity, excuse: String): FeedbackResult {
        val accepted = acceptedMsFor(excuse, session)
        val judgement = when {
            excuse.contains("화장실") || excuse.contains("물") -> "부분 인정"
            excuse.contains("카톡") || excuse.contains("유튜브") -> "집중 이탈"
            excuse.isBlank() -> "변명 없음"
            else -> "일부 참고"
        }
        val message = """
            오늘의 순공 시간은 ${StudyCalculator.formatDuration(session.pureFocusTimeMs)}입니다.
            집중 점수는 ${session.focusScore}점이며 감시관 출동은 ${session.warningCount}회였습니다.
            변명 판정: $judgement. 다음 공부는 35분 집중 후 5분 휴식을 추천합니다.
        """.trimIndent()
        return FeedbackResult(message, judgement, accepted)
    }

    private fun acceptedMsFor(excuse: String, session: StudySessionEntity): Long {
        val maxAccepted = (session.totalTimeMs - session.pureFocusTimeMs).coerceAtLeast(0L) / 2
        return when {
            excuse.contains("화장실") -> minOf(maxAccepted, 5 * 60_000L)
            excuse.contains("물") -> minOf(maxAccepted, 3 * 60_000L)
            else -> 0L
        }
    }

    private suspend fun syncUserToFirestore(user: UserEntity) {
        runCatching {
            withTimeoutOrNull(FIRESTORE_EVENT_TIMEOUT_MS) {
                firebaseRanking.syncUser(user)
            }
        }
    }

    companion object {
        private const val KEY_USER_ID = "user_id"
        private const val KEY_NICKNAME = "nickname"
        private const val KEY_WARDEN_VIDEO_URI = "warden_video_uri"
        private const val KEY_ROOM_VIDEO_URI = "room_video_uri"
        private const val GEMINI_MODEL = "gemini-1.5-flash"
        private const val FIRESTORE_UPLOAD_TIMEOUT_MS = 1_500L
        private const val FIRESTORE_EVENT_TIMEOUT_MS = 1_000L
        @Volatile private var instance: AppRepository? = null

        fun get(context: Context): AppRepository {
            return instance ?: synchronized(this) {
                instance ?: AppRepository(context.applicationContext).also { instance = it }
            }
        }
    }
}
