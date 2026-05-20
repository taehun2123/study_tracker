package kr.ac.pusan.sw_term.data

import android.content.Context
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import kr.ac.pusan.sw_term.BuildConfig
import kr.ac.pusan.sw_term.domain.StudyCalculator
import kotlinx.coroutines.tasks.await

class FirebaseRankingDataSource(private val context: Context) {
    private val firestore: FirebaseFirestore? by lazy { createFirestore() }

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
        if (projectId.isBlank() || appId.isBlank() || apiKey.isBlank()) return null
        return runCatching {
            if (FirebaseApp.getApps(context).isEmpty()) {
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

    companion object {
        private const val COLLECTION = "study_rankings"
        private const val DEFAULT_GROUP_ID = "pnu-cse-2"
    }
}
