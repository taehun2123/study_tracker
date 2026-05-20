package kr.ac.pusan.sw_term.data

import android.content.Context
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.SetOptions
import kr.ac.pusan.sw_term.BuildConfig
import kr.ac.pusan.sw_term.domain.StudyCalculator
import kotlinx.coroutines.tasks.await

class FirebaseRankingDataSource(private val context: Context) {
    private val firestore: FirebaseFirestore? by lazy { createFirestore() }

    suspend fun syncUser(user: UserEntity) {
        val db = firestore ?: return
        db.collection(USERS_COLLECTION)
            .document(user.userId)
            .set(
                mapOf(
                    "userId" to user.userId,
                    "nickname" to user.nickname,
                    "profileImage" to user.profileImage,
                    "groupId" to (user.groupId ?: DEFAULT_GROUP_ID),
                    "createdAt" to user.createdAt,
                    "syncedAt" to FieldValue.serverTimestamp()
                )
            )
            .await()
    }

    suspend fun uploadSession(user: UserEntity, session: StudySessionEntity) {
        val db = firestore ?: return
        val payload = sessionPayload(user, session)
        val batch = db.batch()
        val globalSessionRef = db.collection(SESSIONS_COLLECTION).document(session.sessionId)
        val userSessionRef = db.collection(USERS_COLLECTION)
            .document(user.userId)
            .collection(USER_SESSIONS_COLLECTION)
            .document(session.sessionId)
        batch.set(globalSessionRef, payload)
        batch.set(userSessionRef, payload)
        batch.commit().await()
    }

    suspend fun uploadRanking(user: UserEntity, session: StudySessionEntity) {
        val db = firestore ?: return
        val score = StudyCalculator.rankingScore(session.pureFocusTimeMs, session.focusScore)
        val payload = mapOf(
            "userId" to user.userId,
            "nickname" to user.nickname,
            "groupId" to (user.groupId ?: DEFAULT_GROUP_ID),
            "pureFocusTimeMs" to session.pureFocusTimeMs,
            "focusScore" to session.focusScore,
            "rankingScore" to score,
            "sessionId" to session.sessionId,
            "updatedAt" to System.currentTimeMillis()
        )
        db.collection(COLLECTION)
            .document(user.userId)
            .set(payload)
            .await()
    }

    suspend fun uploadEvent(userId: String, event: DistractionEventEntity) {
        val db = firestore ?: return
        val payload = mapOf(
            "eventId" to event.eventId,
            "sessionId" to event.sessionId,
            "userId" to userId,
            "eventType" to event.eventType,
            "startTime" to event.startTime,
            "endTime" to event.endTime,
            "durationMs" to event.durationMs,
            "excuse" to event.excuse,
            "aiJudgement" to event.aiJudgement,
            "syncedAt" to FieldValue.serverTimestamp()
        )
        val batch = db.batch()
        val globalEventRef = db.collection(EVENTS_COLLECTION).document(event.eventId)
        val sessionEventRef = db.collection(SESSIONS_COLLECTION)
            .document(event.sessionId)
            .collection(SESSION_EVENTS_COLLECTION)
            .document(event.eventId)
        batch.set(globalEventRef, payload)
        batch.set(sessionEventRef, payload)
        batch.commit().await()
    }

    suspend fun updateFeedback(session: StudySessionEntity, feedback: FeedbackResult) {
        val db = firestore ?: return
        val payload = mapOf(
            "pureFocusTimeMs" to session.pureFocusTimeMs,
            "aiAcceptedMs" to session.aiAcceptedMs,
            "aiFeedbackMessage" to feedback.message,
            "aiJudgement" to feedback.judgement,
            "feedbackSyncedAt" to FieldValue.serverTimestamp()
        )
        db.collection(SESSIONS_COLLECTION)
            .document(session.sessionId)
            .set(payload, SetOptions.merge())
            .await()
    }

    suspend fun rankings(): List<RankingItem> {
        val db = firestore ?: return emptyList()
        val snapshot = db.collection(COLLECTION)
            .whereEqualTo("groupId", DEFAULT_GROUP_ID)
            .orderBy("rankingScore", Query.Direction.DESCENDING)
            .limit(30)
            .get()
            .await()
        return snapshot.documents.mapIndexed { index, doc ->
            RankingItem(
                rank = index + 1,
                nickname = doc.getString("nickname") ?: "익명",
                pureFocusTimeMs = doc.getLong("pureFocusTimeMs") ?: 0L,
                focusScore = (doc.getLong("focusScore") ?: 0L).toInt()
            )
        }
    }

    private fun createFirestore(): FirebaseFirestore? {
        val projectId = BuildConfig.FIREBASE_PROJECT_ID.trim()
        val appId = BuildConfig.FIREBASE_APP_ID.trim()
        val apiKey = BuildConfig.FIREBASE_API_KEY.trim()
        return runCatching {
            if (FirebaseApp.getApps(context).isEmpty() && projectId.isNotBlank() && appId.isNotBlank() && apiKey.isNotBlank()) {
                val options = FirebaseOptions.Builder()
                    .setProjectId(projectId)
                    .setApplicationId(appId)
                    .setApiKey(apiKey)
                    .build()
                FirebaseApp.initializeApp(context, options)
            }
            FirebaseFirestore.getInstance()
        }.getOrNull()
    }

    private fun sessionPayload(user: UserEntity, session: StudySessionEntity): Map<String, Any?> {
        val groupId = user.groupId ?: DEFAULT_GROUP_ID
        return mapOf(
            "sessionId" to session.sessionId,
            "userId" to session.userId,
            "nickname" to user.nickname,
            "groupId" to groupId,
            "startTime" to session.startTime,
            "endTime" to session.endTime,
            "totalTimeMs" to session.totalTimeMs,
            "pureFocusTimeMs" to session.pureFocusTimeMs,
            "focusScore" to session.focusScore,
            "warningCount" to session.warningCount,
            "faceMissingCount" to session.faceMissingCount,
            "sleepyCount" to session.sleepyCount,
            "headAwayCount" to session.headAwayCount,
            "aiAcceptedMs" to session.aiAcceptedMs,
            "rankingScore" to StudyCalculator.rankingScore(session.pureFocusTimeMs, session.focusScore),
            "syncedAt" to FieldValue.serverTimestamp()
        )
    }

    companion object {
        private const val COLLECTION = "study_rankings"
        private const val USERS_COLLECTION = "users"
        private const val SESSIONS_COLLECTION = "study_sessions"
        private const val EVENTS_COLLECTION = "distraction_events"
        private const val USER_SESSIONS_COLLECTION = "sessions"
        private const val SESSION_EVENTS_COLLECTION = "events"
        private const val DEFAULT_GROUP_ID = "pnu-cse-2"
    }
}
