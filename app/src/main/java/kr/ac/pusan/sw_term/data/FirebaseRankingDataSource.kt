package kr.ac.pusan.sw_term.data

import android.content.Context
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.Source
import kr.ac.pusan.sw_term.BuildConfig
import kr.ac.pusan.sw_term.domain.StudyCalculator
import kotlinx.coroutines.tasks.await
import java.util.Calendar

class FirebaseRankingDataSource(private val context: Context) {
    private val firestore: FirebaseFirestore? by lazy { createFirestore() }

    suspend fun ensureFirestoreReadyForGoogleUser(user: UserEntity) {
        val db = requireFirestore()
        val now = System.currentTimeMillis()
        val batch = db.batch()
        FIRESTORE_COLLECTIONS.forEach { spec ->
            batch.set(
                db.collection(spec.name).document(SCHEMA_DOCUMENT_ID),
                schemaPayload(
                    collection = spec.name,
                    purpose = spec.purpose,
                    now = now
                ),
                SetOptions.merge()
            )
        }
        val userRef = db.collection(USERS_COLLECTION).document(user.userId)
        batch.set(
            userRef,
            userPayload(user) + mapOf(
                "authProvider" to "google",
                "syncEnabled" to true,
                "lastLoginAtMs" to now
            ),
            SetOptions.merge()
        )
        batch.set(
            userRef.collection(USER_SESSIONS_COLLECTION).document(SCHEMA_DOCUMENT_ID),
            schemaPayload(
                collection = "$USERS_COLLECTION/{userId}/$USER_SESSIONS_COLLECTION",
                purpose = "사용자별 공부 세션 하위 컬렉션",
                now = now
            ),
            SetOptions.merge()
        )
        batch.set(
            db.collection(SESSIONS_COLLECTION)
                .document(SCHEMA_DOCUMENT_ID)
                .collection(SESSION_EVENTS_COLLECTION)
                .document(SCHEMA_DOCUMENT_ID),
            schemaPayload(
                collection = "$SESSIONS_COLLECTION/{sessionId}/$SESSION_EVENTS_COLLECTION",
                purpose = "세션별 이탈 이벤트 하위 컬렉션",
                now = now
            ),
            SetOptions.merge()
        )
        batch.commit().await()
    }

    suspend fun syncUser(user: UserEntity) {
        val db = firestore ?: return
        db.collection(USERS_COLLECTION)
            .document(user.userId)
            .set(userPayload(user), SetOptions.merge())
            .await()
    }

    suspend fun syncGroup(group: GroupEntity) {
        val db = requireFirestore()
        val payload = groupPayload(group)
        val normalizedCode = group.inviteCode.trim().uppercase()
        db.collection(GROUPS_COLLECTION)
            .document(group.groupId)
            .set(payload, SetOptions.merge())
            .await()
        runCatching {
            db.collection(GROUP_INVITES_COLLECTION)
                .document(normalizedCode)
                .set(payload, SetOptions.merge())
                .await()
        }
    }

    suspend fun groupForUser(userId: String): GroupEntity? {
        val db = requireFirestore()
        val user = db.collection(USERS_COLLECTION).document(userId).get().await()
        val groupId = user.getString("groupId") ?: return null
        val group = db.collection(GROUPS_COLLECTION).document(groupId).get().await()
        if (!group.exists()) return null
        return groupEntityFromDocument(group, groupId, userId)
    }

    suspend fun groupByInviteCode(inviteCode: String): GroupEntity? {
        val db = requireFirestore()
        val normalizedCode = inviteCode.trim().uppercase()
        if (normalizedCode.isBlank()) return null
        val invite = runCatching {
            db.collection(GROUP_INVITES_COLLECTION)
                .document(normalizedCode)
                .get(Source.SERVER)
                .await()
        }.getOrNull()
        if (invite?.exists() == true) {
            return groupEntityFromDocument(invite, invite.getString("groupId") ?: invite.id)
        }
        val group = db.collection(GROUPS_COLLECTION)
            .whereEqualTo("inviteCode", normalizedCode)
            .limit(1)
            .get(Source.SERVER)
            .await()
            .documents
            .firstOrNull()
            ?: return null
        return groupEntityFromDocument(group, group.id)
    }

    suspend fun syncSession(user: UserEntity, session: StudySessionEntity) {
        val db = firestore ?: return
        val batch = db.batch()
        val userRef = db.collection(USERS_COLLECTION).document(user.userId)
        val globalSessionRef = db.collection(SESSIONS_COLLECTION).document(session.sessionId)
        val userSessionRef = userRef.collection(USER_SESSIONS_COLLECTION).document(session.sessionId)
        batch.set(userRef, userPayload(user), SetOptions.merge())
        batch.set(globalSessionRef, sessionPayload(user, session))
        batch.set(userSessionRef, sessionPayload(user, session))
        batch.commit().await()
        syncBestRanking(user, session)
    }

    suspend fun sessionsForUser(userId: String, limit: Long): List<StudySessionEntity> {
        val db = firestore ?: return emptyList()
        return db.collection(USERS_COLLECTION)
            .document(userId)
            .collection(USER_SESSIONS_COLLECTION)
            .orderBy("startTime", Query.Direction.DESCENDING)
            .limit(limit)
            .get()
            .await()
            .documents
            .mapNotNull { sessionFromDocument(userId, it.id) { field -> it.get(field) } }
    }

    suspend fun sessionsForUserInRange(userId: String, start: Long, end: Long): List<StudySessionEntity> {
        val db = firestore ?: return emptyList()
        return db.collection(USERS_COLLECTION)
            .document(userId)
            .collection(USER_SESSIONS_COLLECTION)
            .whereGreaterThanOrEqualTo("startTime", start)
            .whereLessThan("startTime", end)
            .get()
            .await()
            .documents
            .mapNotNull { sessionFromDocument(userId, it.id) { field -> it.get(field) } }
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

    suspend fun updateFeedback(user: UserEntity, session: StudySessionEntity, feedback: FeedbackResult) {
        val db = firestore ?: return
        val payload = mapOf(
            "pureFocusTimeMs" to session.pureFocusTimeMs,
            "aiAcceptedMs" to session.aiAcceptedMs,
            "aiFeedbackMessage" to feedback.message,
            "aiJudgement" to feedback.summary,
            "feedbackSyncedAt" to FieldValue.serverTimestamp()
        )
        val batch = db.batch()
        batch.set(
            db.collection(SESSIONS_COLLECTION).document(session.sessionId),
            payload,
            SetOptions.merge()
        )
        batch.set(
            db.collection(USERS_COLLECTION)
                .document(user.userId)
                .collection(USER_SESSIONS_COLLECTION)
                .document(session.sessionId),
            payload,
            SetOptions.merge()
        )
        batch.commit().await()
        syncBestRanking(user, session)
    }

    suspend fun syncBestRanking(user: UserEntity, session: StudySessionEntity) {
        val db = firestore ?: return
        val groupId = user.groupId ?: return
        val candidateScore = StudyCalculator.rankingScore(session.pureFocusTimeMs, session.focusScore)
        val rankingRef = db.collection(COLLECTION).document(user.userId)
        db.runTransaction { transaction ->
            val current = transaction.get(rankingRef)
            val shouldReplace = StudyCalculator.shouldReplaceRanking(
                currentGroupId = current.getString("groupId"),
                currentScore = current.getDouble("rankingScore"),
                candidateGroupId = groupId,
                candidateScore = candidateScore
            )
            if (shouldReplace) {
                transaction.set(rankingRef, rankingPayload(user, session, groupId))
            }
        }.await()
    }

    suspend fun clearGroupMembership(user: UserEntity) {
        val db = firestore ?: return
        val now = System.currentTimeMillis()
        val batch = db.batch()
        batch.set(
            db.collection(USERS_COLLECTION).document(user.userId),
            userPayload(user),
            SetOptions.merge()
        )
        batch.set(
            db.collection(COLLECTION).document(user.userId),
            mapOf(
                "userId" to user.userId,
                "nickname" to user.nickname,
                "groupId" to null,
                "updatedAt" to now
            ),
            SetOptions.merge()
        )
        batch.set(
            db.collection(ACTIVE_STUDY_COLLECTION).document(user.userId),
            mapOf(
                "userId" to user.userId,
                "nickname" to user.nickname,
                "groupId" to null,
                "isActive" to false,
                "updatedAtMs" to now,
                "syncedAt" to FieldValue.serverTimestamp()
            ),
            SetOptions.merge()
        )
        batch.commit().await()
    }

    suspend fun rankings(groupId: String, period: RankingPeriod = RankingPeriod.OVERALL): List<RankingItem> {
        val sessionRankings = sessionRankings(groupId, period)
        return if (sessionRankings.isNotEmpty()) {
            sessionRankings
        } else {
            overallRankings(groupId)
        }
    }

    suspend fun updateActiveStudy(user: UserEntity, sessionId: String, activeStudyTimeMs: Long, paused: Boolean) {
        val db = firestore ?: return
        val groupId = user.groupId ?: return
        val now = System.currentTimeMillis()
        db.collection(ACTIVE_STUDY_COLLECTION)
            .document(user.userId)
            .set(
                mapOf(
                    "userId" to user.userId,
                    "nickname" to user.nickname,
                    "groupId" to groupId,
                    "sessionId" to sessionId,
                    "activeStudyTimeMs" to activeStudyTimeMs,
                    "isActive" to !paused,
                    "updatedAtMs" to now,
                    "syncedAt" to FieldValue.serverTimestamp()
                ),
                SetOptions.merge()
            )
            .await()
    }

    suspend fun clearActiveStudy(user: UserEntity) {
        val db = firestore ?: return
        db.collection(ACTIVE_STUDY_COLLECTION)
            .document(user.userId)
            .set(
                mapOf(
                    "isActive" to false,
                    "updatedAtMs" to System.currentTimeMillis(),
                    "syncedAt" to FieldValue.serverTimestamp()
                ),
                SetOptions.merge()
            )
            .await()
    }

    suspend fun activeStudyMembers(groupId: String): List<ActiveStudyItem> {
        val db = firestore ?: return emptyList()
        val cutoff = System.currentTimeMillis() - ACTIVE_STALE_MS
        val snapshot = db.collection(ACTIVE_STUDY_COLLECTION)
            .whereEqualTo("groupId", groupId)
            .get()
            .await()
        return snapshot.documents
            .filter { (it.getBoolean("isActive") == true) && ((it.getLong("updatedAtMs") ?: 0L) >= cutoff) }
            .sortedByDescending { it.getLong("activeStudyTimeMs") ?: 0L }
            .map {
                ActiveStudyItem(
                    userId = it.getString("userId") ?: it.id,
                    nickname = it.getString("nickname") ?: "익명",
                    activeStudyTimeMs = it.getLong("activeStudyTimeMs") ?: 0L,
                    updatedAtMs = it.getLong("updatedAtMs") ?: 0L
                )
            }
    }

    private suspend fun overallRankings(groupId: String): List<RankingItem> {
        val db = firestore ?: return emptyList()
        val snapshot = db.collection(COLLECTION)
            .whereEqualTo("groupId", groupId)
            .get()
            .await()
        return snapshot.documents
            .sortedByDescending { it.getDouble("rankingScore") ?: 0.0 }
            .take(30)
            .mapIndexed { index, doc ->
            RankingItem(
                rank = index + 1,
                nickname = doc.getString("nickname") ?: "익명",
                pureFocusTimeMs = doc.getLong("pureFocusTimeMs") ?: 0L,
                focusScore = (doc.getLong("focusScore") ?: 0L).toInt()
            )
            }
    }

    private suspend fun sessionRankings(groupId: String, period: RankingPeriod): List<RankingItem> {
        val db = firestore ?: return emptyList()
        val (start, end) = periodRange(period)
        val snapshot = db.collection(SESSIONS_COLLECTION)
            .whereEqualTo("groupId", groupId)
            .get()
            .await()
        return snapshot.documents
            .filter {
                val startTime = it.getLong("startTime") ?: 0L
                startTime >= start && startTime < end
            }
            .groupBy { it.getString("userId") ?: it.id }
            .map { (_, docs) ->
                val nickname = docs.firstOrNull()?.getString("nickname") ?: "익명"
                val pureMs = docs.sumOf { it.getLong("pureFocusTimeMs") ?: 0L }
                val averageScore = docs.map { (it.getLong("focusScore") ?: 0L).toInt() }
                    .ifEmpty { listOf(0) }
                    .average()
                    .toInt()
                nickname to (pureMs to averageScore)
            }
            .sortedByDescending { StudyCalculator.rankingScore(it.second.first, it.second.second) }
            .take(30)
            .mapIndexed { index, item ->
                RankingItem(
                    rank = index + 1,
                    nickname = item.first,
                    pureFocusTimeMs = item.second.first,
                    focusScore = item.second.second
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
            FirebaseFirestore.getInstance("default")
        }.getOrNull()
    }

    private fun requireFirestore(): FirebaseFirestore =
        firestore ?: throw IllegalStateException("Firebase 설정을 확인할 수 없습니다.")

    private fun groupPayload(group: GroupEntity): Map<String, Any?> =
        mapOf(
            "groupId" to group.groupId,
            "groupName" to group.groupName,
            "inviteCode" to group.inviteCode.trim().uppercase(),
            "createdBy" to group.createdBy,
            "createdAt" to group.createdAt,
            "syncedAt" to FieldValue.serverTimestamp()
        )

    private fun groupEntityFromDocument(
        document: DocumentSnapshot,
        fallbackGroupId: String,
        fallbackCreatedBy: String = ""
    ): GroupEntity =
        GroupEntity(
            groupId = document.getString("groupId") ?: fallbackGroupId,
            groupName = document.getString("groupName") ?: "조직",
            inviteCode = document.getString("inviteCode")?.trim()?.uppercase().orEmpty(),
            createdBy = document.getString("createdBy") ?: fallbackCreatedBy,
            createdAt = document.getLong("createdAt") ?: System.currentTimeMillis()
        )

    private fun sessionPayload(user: UserEntity, session: StudySessionEntity): Map<String, Any?> {
        return mapOf(
            "sessionId" to session.sessionId,
            "userId" to session.userId,
            "nickname" to user.nickname,
            "groupId" to user.groupId,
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

    private fun sessionFromDocument(
        fallbackUserId: String,
        fallbackSessionId: String,
        value: (String) -> Any?
    ): StudySessionEntity? {
        val sessionId = value("sessionId") as? String ?: fallbackSessionId
        val userId = value("userId") as? String ?: fallbackUserId
        val startTime = value("startTime").asLongOrNull() ?: return null
        val endTime = value("endTime").asLongOrNull() ?: return null
        return StudySessionEntity(
            sessionId = sessionId,
            userId = userId,
            startTime = startTime,
            endTime = endTime,
            totalTimeMs = value("totalTimeMs").asLongOrNull() ?: 0L,
            pureFocusTimeMs = value("pureFocusTimeMs").asLongOrNull() ?: 0L,
            focusScore = value("focusScore").asIntOrNull(),
            warningCount = value("warningCount").asIntOrNull(),
            faceMissingCount = value("faceMissingCount").asIntOrNull(),
            sleepyCount = value("sleepyCount").asIntOrNull(),
            headAwayCount = value("headAwayCount").asIntOrNull(),
            aiAcceptedMs = value("aiAcceptedMs").asLongOrNull() ?: 0L
        )
    }

    private fun Any?.asLongOrNull(): Long? = when (this) {
        is Long -> this
        is Int -> toLong()
        is Double -> toLong()
        is Number -> toLong()
        else -> null
    }

    private fun Any?.asIntOrNull(): Int = when (this) {
        is Long -> toInt()
        is Int -> this
        is Double -> toInt()
        is Number -> toInt()
        else -> 0
    }

    private fun userPayload(user: UserEntity): Map<String, Any?> =
        mapOf(
            "userId" to user.userId,
            "nickname" to user.nickname,
            "profileImage" to user.profileImage,
            "groupId" to user.groupId,
            "authProvider" to "google",
            "syncEnabled" to true,
            "createdAt" to user.createdAt,
            "syncedAt" to FieldValue.serverTimestamp()
        )

    private fun schemaPayload(collection: String, purpose: String, now: Long): Map<String, Any?> =
        mapOf(
            "documentType" to "schema",
            "collection" to collection,
            "purpose" to purpose,
            "schemaVersion" to FIRESTORE_SCHEMA_VERSION,
            "managedBy" to "FocusPrison Android client",
            "updatedAtMs" to now,
            "syncedAt" to FieldValue.serverTimestamp()
        )

    private fun rankingPayload(user: UserEntity, session: StudySessionEntity, groupId: String): Map<String, Any> =
        mapOf(
            "userId" to user.userId,
            "nickname" to user.nickname,
            "groupId" to groupId,
            "pureFocusTimeMs" to session.pureFocusTimeMs,
            "focusScore" to session.focusScore,
            "rankingScore" to StudyCalculator.rankingScore(session.pureFocusTimeMs, session.focusScore),
            "sessionId" to session.sessionId,
            "updatedAt" to System.currentTimeMillis()
        )

    private fun periodRange(period: RankingPeriod): Pair<Long, Long> {
        val calendar = Calendar.getInstance().apply {
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        when (period) {
            RankingPeriod.TODAY -> {
                calendar.set(Calendar.HOUR_OF_DAY, 0)
                calendar.set(Calendar.MINUTE, 0)
                val start = calendar.timeInMillis
                calendar.add(Calendar.DAY_OF_MONTH, 1)
                return start to calendar.timeInMillis
            }
            RankingPeriod.MONTH -> {
                calendar.set(Calendar.DAY_OF_MONTH, 1)
                calendar.set(Calendar.HOUR_OF_DAY, 0)
                calendar.set(Calendar.MINUTE, 0)
                val start = calendar.timeInMillis
                calendar.add(Calendar.MONTH, 1)
                return start to calendar.timeInMillis
            }
            RankingPeriod.OVERALL -> return 0L to Long.MAX_VALUE
        }
    }

    private data class CollectionSpec(
        val name: String,
        val purpose: String
    )

    companion object {
        private const val COLLECTION = "study_rankings"
        private const val ACTIVE_STUDY_COLLECTION = "active_study_sessions"
        private const val USERS_COLLECTION = "users"
        private const val GROUPS_COLLECTION = "study_groups"
        private const val GROUP_INVITES_COLLECTION = "study_group_invites"
        private const val SESSIONS_COLLECTION = "study_sessions"
        private const val EVENTS_COLLECTION = "distraction_events"
        private const val USER_SESSIONS_COLLECTION = "sessions"
        private const val SESSION_EVENTS_COLLECTION = "events"
        private const val SCHEMA_DOCUMENT_ID = "__schema__"
        private const val FIRESTORE_SCHEMA_VERSION = 1
        private const val ACTIVE_STALE_MS = 2 * 60_000L
        private val FIRESTORE_COLLECTIONS = listOf(
            CollectionSpec(USERS_COLLECTION, "Google 로그인 사용자 프로필과 사용자별 하위 기록"),
            CollectionSpec(GROUPS_COLLECTION, "조직 기본 정보"),
            CollectionSpec(GROUP_INVITES_COLLECTION, "조직 초대 코드 인덱스"),
            CollectionSpec(SESSIONS_COLLECTION, "전체 공부 세션"),
            CollectionSpec(EVENTS_COLLECTION, "전체 이탈 이벤트"),
            CollectionSpec(COLLECTION, "조직 랭킹 캐시"),
            CollectionSpec(ACTIVE_STUDY_COLLECTION, "조직별 실시간 순공 상태")
        )
    }
}
