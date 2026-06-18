package kr.ac.pusan.sw_term.data

import android.content.Context
import android.net.Uri
import androidx.core.content.edit
import com.google.firebase.firestore.FirebaseFirestoreException
import kr.ac.pusan.sw_term.BuildConfig
import kr.ac.pusan.sw_term.R
import kr.ac.pusan.sw_term.api.ApiClient
import kr.ac.pusan.sw_term.api.KakaoPlaceDocument
import kr.ac.pusan.sw_term.api.MistralChatRequest
import kr.ac.pusan.sw_term.api.MistralMessage
import kr.ac.pusan.sw_term.domain.StudyCalculator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import retrofit2.HttpException
import java.util.Calendar
import java.util.UUID
import kotlin.random.Random

class AppRepository private constructor(private val context: Context) {
    private val dao = AppDatabase.get(context).dao()
    private val prefs = context.getSharedPreferences("focus_prison", Context.MODE_PRIVATE)
    private val firebaseRanking = FirebaseRankingDataSource(context)
    private val syncScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val groupSyncLock = Any()
    private val pendingGroupSyncs = mutableSetOf<String>()

    suspend fun loginGoogle(userId: String, nickname: String, profileImage: String?): UserEntity = withContext(Dispatchers.IO) {
        val googleUserId = userId.trim().ifBlank { "google-${UUID.randomUUID()}" }
        val savedUser = dao.getUser(googleUserId)
        val user = UserEntity(
            userId = googleUserId,
            nickname = nickname.trim().ifBlank { "Google 사용자" },
            profileImage = profileImage,
            groupId = localGroupId(savedUser),
            createdAt = savedUser?.createdAt ?: System.currentTimeMillis()
        )
        prefs.edit {
            putString(KEY_USER_ID, user.userId)
            putString(KEY_NICKNAME, user.nickname)
        }
        dao.upsertUser(user)
        ensureGoogleFirestoreReady(user)
        syncLoginState(user)
        user
    }

    suspend fun currentUser(): UserEntity = withContext(Dispatchers.IO) {
        val id = prefs.getString(KEY_USER_ID, null)?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException(LOGIN_REQUIRED_MESSAGE)
        dao.getUser(id) ?: throw IllegalStateException(LOGIN_REQUIRED_MESSAGE)
    }

    suspend fun saveSession(session: StudySessionEntity) = withContext(Dispatchers.IO) {
        dao.insertSession(session)
        val user = currentUser()
        syncScope.launch {
            val synced = runCatching {
                firebaseRanking.syncSession(user, session)
            }.isSuccess
            if (!synced) {
                delay(FIRESTORE_RETRY_DELAY_MS)
                runCatching { firebaseRanking.syncSession(user, session) }
                retryRecentSessionSync(user)
            }
        }
    }

    suspend fun saveEvent(event: DistractionEventEntity) = withContext(Dispatchers.IO) {
        dao.insertEvent(event)
        val user = currentUser()
        runCatching {
            withTimeoutOrNull(FIRESTORE_EVENT_TIMEOUT_MS) {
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
        val user = currentUser()
        dao.getRecentSessionsForUser(user.userId)
    }

    suspend fun sessionsForDate(dateMillis: Long): List<StudySessionEntity> = withContext(Dispatchers.IO) {
        val user = currentUser()
        val (start, end) = dayRange(dateMillis)
        dao.getSessionsForDay(user.userId, start, end)
    }

    suspend fun summaryForDate(dateMillis: Long): Pair<Long, Int> = withContext(Dispatchers.IO) {
        val user = currentUser()
        val (start, end) = dayRange(dateMillis)
        dao.getFocusMsForDay(user.userId, start, end) to dao.getAverageScoreForDay(user.userId, start, end).toInt()
    }

    suspend fun summariesForMonth(monthMillis: Long): List<DailyStudySummary> = withContext(Dispatchers.IO) {
        val user = currentUser()
        val startOfMonth = Calendar.getInstance().apply {
            timeInMillis = monthMillis
            set(Calendar.DAY_OF_MONTH, 1)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val start = startOfMonth.timeInMillis
        val end = (startOfMonth.clone() as Calendar).apply { add(Calendar.MONTH, 1) }.timeInMillis
        dao.getSessionsForDay(user.userId, start, end)
            .groupBy { dayRange(it.startTime).first }
            .map { (dayStart, sessions) ->
                DailyStudySummary(
                    dayStartMs = dayStart,
                    pureFocusTimeMs = sessions.sumOf { it.pureFocusTimeMs },
                    averageFocusScore = sessions.map { it.focusScore }.average().toInt()
                )
            }
    }

    suspend fun todaySummary(): Pair<Long, Int> = withContext(Dispatchers.IO) {
        summaryForDate(System.currentTimeMillis())
    }

    suspend fun currentGroup(): GroupEntity? = withContext(Dispatchers.IO) {
        val user = currentUser()
        val groupId = user.groupId ?: return@withContext null
        dao.getGroup(groupId)?.also { group ->
            scheduleGroupSyncIfNeeded(
                group = group,
                user = user,
                best = dao.getBestSessionForUser(user.userId)
            )
        }
    }

    suspend fun createGroup(groupName: String): GroupEntity = withContext(Dispatchers.IO) {
        val user = currentUser()
        val group = GroupEntity(
            groupId = "group-${UUID.randomUUID()}",
            groupName = groupName.trim().ifBlank { "${user.nickname}의 조직" },
            inviteCode = UUID.randomUUID().toString().substring(0, 8).uppercase(),
            createdBy = user.userId
        )
        val updatedUser = user.copy(groupId = group.groupId)
        dao.upsertGroup(group)
        dao.upsertUser(updatedUser)
        val best = dao.getBestSessionForUser(user.userId)
        scheduleGroupSyncIfNeeded(group, updatedUser, best)
        retryRecentSessionSync(updatedUser)
        group
    }

    suspend fun joinGroup(inviteCode: String): GroupEntity = withContext(Dispatchers.IO) {
        val user = currentUser()
        val normalizedCode = inviteCode.trim().uppercase()
        require(normalizedCode.isNotBlank()) { "초대 코드를 입력하세요." }
        val localGroup = dao.getGroupByInviteCode(normalizedCode)
        val remoteGroup = if (localGroup == null) {
            remoteGroupByInviteCode(normalizedCode)
        } else {
            null
        }
        val group = localGroup ?: remoteGroup ?: throw IllegalArgumentException("해당 초대 코드의 조직을 찾을 수 없습니다.")
        val updatedUser = user.copy(groupId = group.groupId)
        dao.upsertGroup(group)
        dao.upsertUser(updatedUser)
        val best = dao.getBestSessionForUser(user.userId)
        markGroupSynced(group)
        syncScope.launch {
            retryMembershipSync(updatedUser, best)
            retryRecentSessionSync(updatedUser)
        }
        group
    }

    suspend fun leaveGroup() = withContext(Dispatchers.IO) {
        val user = currentUser()
        if (user.groupId == null) return@withContext
        val updatedUser = user.copy(groupId = null)
        dao.upsertUser(updatedUser)
        syncScope.launch {
            runCatching {
                firebaseRanking.clearGroupMembership(updatedUser)
            }
        }
    }

    suspend fun rankings(period: RankingPeriod = RankingPeriod.OVERALL): List<RankingItem> = withContext(Dispatchers.IO) {
        val user = currentUser()
        val group = currentGroup() ?: return@withContext emptyList()
        val best = dao.getBestSessionForUser(user.userId)
        val remote = runCatching {
            withTimeoutOrNull(FIRESTORE_RANKING_TIMEOUT_MS) {
                firebaseRanking.rankings(group.groupId, period)
            }
        }.getOrNull()
        if (!remote.isNullOrEmpty()) return@withContext remote
        localRankingFallback(user, period, best)
    }

    suspend fun activeStudyMembers(): List<ActiveStudyItem> = withContext(Dispatchers.IO) {
        val group = currentGroup() ?: return@withContext emptyList()
        runCatching {
            withTimeoutOrNull(FIRESTORE_RANKING_TIMEOUT_MS) {
                firebaseRanking.activeStudyMembers(group.groupId)
            }
        }.getOrNull().orEmpty()
    }

    fun updateActiveStudy(sessionId: String, activeStudyTimeMs: Long, paused: Boolean) {
        syncScope.launch {
            runCatching {
                val user = currentUser()
                firebaseRanking.updateActiveStudy(user, sessionId, activeStudyTimeMs, paused)
            }
        }
    }

    fun clearActiveStudy() {
        syncScope.launch {
            runCatching {
                val user = currentUser()
                firebaseRanking.clearActiveStudy(user)
            }
        }
    }

    suspend fun feedback(session: StudySessionEntity, excuse: String): FeedbackResult = withContext(Dispatchers.IO) {
        val local = localFeedback(session, excuse)
        val key = BuildConfig.MISTRAL_API_KEY.trim()
        if (key.isBlank()) return@withContext local
        val maxAcceptedMs = maximumAcceptedMs(session)
        val maxAcceptedSeconds = maxAcceptedMs / 1000L

        val payload = """
            공부 이탈 사유를 판정하라.
            totalStudyTime=${StudyCalculator.formatDuration(session.totalTimeMs)}
            pureFocusTime=${StudyCalculator.formatDuration(session.pureFocusTimeMs)}
            focusScore=${session.focusScore}
            faceMissingCount=${session.faceMissingCount}
            sleepyCount=${session.sleepyCount}
            warningCount=${session.warningCount}
            excuse=$excuse
            maxAcceptedSeconds=$maxAcceptedSeconds

            반드시 현대 한국어 한글만 사용하고, 한자나 중국어 글자를 절대로 포함하지 마라.
            숫자와 일반 문장 부호는 사용할 수 있다.
            summary는 결과 카드에 표시할 12자 이내의 짧은 판정 요약이다.
            detailed_feedback은 상세 판정 근거와 다음 공부를 위한 구체적인 피드백을 2~4문장으로 작성한다.
            반드시 다음 JSON 객체 형식만 반환하라.
            {"summary":"짧은 판정 요약","accepted_seconds":0,"detailed_feedback":"상세 판정 근거와 피드백"}
            accepted_seconds는 0 이상 maxAcceptedSeconds 이하의 정수여야 하며 합리적인 사유만 인정하라.
        """.trimIndent()
        runCatching {
            val response = withTimeoutOrNull(MISTRAL_TIMEOUT_MS) {
                ApiClient.mistral.createFeedback(
                    authorization = "Bearer $key",
                    request = MistralChatRequest(
                        model = MISTRAL_MODEL,
                        messages = listOf(
                            MistralMessage(
                                role = "system",
                                content = "너는 엄격하지만 공정한 공부 기록 심사관이다. 모든 문장은 현대 한국어 한글로만 쓰고 한자 및 중국어 글자는 쓰지 않는다. 응답은 지시된 JSON 형식만 사용한다."
                            ),
                            MistralMessage(role = "user", content = payload)
                        )
                    )
                )
            } ?: return@runCatching local
            val content = response.choices
                .firstOrNull()
                ?.message
                ?.content
                .orEmpty()
            val judgement = ApiClient.parseMistralFeedback(content) ?: return@runCatching local
            if (
                judgement.summary.isBlank() ||
                judgement.detailedFeedback.isBlank() ||
                StudyCalculator.containsHanja(judgement.summary) ||
                StudyCalculator.containsHanja(judgement.detailedFeedback)
            ) {
                local
            } else {
                FeedbackResult(
                    message = judgement.detailedFeedback,
                    summary = judgement.summary.take(20),
                    acceptedMs = StudyCalculator.acceptedSecondsToMs(judgement.acceptedSeconds, maxAcceptedMs)
                )
            }
        }.getOrElse { local }
    }

    suspend fun applyFeedback(session: StudySessionEntity, feedback: FeedbackResult) = withContext(Dispatchers.IO) {
        val updated = session.copy(
            pureFocusTimeMs = session.pureFocusTimeMs + feedback.acceptedMs,
            aiAcceptedMs = feedback.acceptedMs
        )
        dao.insertSession(updated)
        val user = currentUser()
        syncScope.launch {
            runCatching {
                firebaseRanking.updateFeedback(user, updated, feedback)
            }
        }
    }

    fun hasKakaoLocalApiKey(): Boolean = BuildConfig.KAKAO_REST_API_KEY.trim().isNotBlank()

    suspend fun nearbyStudyPlaces(query: String = DEFAULT_STUDY_PLACE_QUERY): List<StudyPlace> = withContext(Dispatchers.IO) {
        val key = BuildConfig.KAKAO_REST_API_KEY.trim()
        require(key.isNotBlank()) { "Kakao Local API 키가 설정되지 않았습니다." }
        val keyword = query.trim().ifBlank { DEFAULT_STUDY_PLACE_QUERY }
        val response = runCatching {
            withTimeoutOrNull(KAKAO_LOCAL_TIMEOUT_MS) {
                ApiClient.kakaoLocal.searchKeyword(
                    authorization = "KakaoAK $key",
                    query = keyword,
                    x = PNU_LONGITUDE,
                    y = PNU_LATITUDE,
                    radius = KAKAO_LOCAL_RADIUS_METERS,
                    size = KAKAO_LOCAL_PAGE_SIZE
                )
            } ?: throw IllegalStateException("Kakao Local API 응답 시간이 초과되었습니다.")
        }.getOrElse { throw kakaoLocalError(it) }
        response.documents.mapNotNull { it.toStudyPlace() }
    }

    fun saveWardenVideo(uri: Uri) {
        prefs.edit { putString(KEY_WARDEN_VIDEO_URI, uri.toString()) }
    }

    fun wardenVideoUri(): Uri? = prefs.getString(KEY_WARDEN_VIDEO_URI, null)?.let(Uri::parse)

    fun clearWardenVideo() {
        prefs.edit { remove(KEY_WARDEN_VIDEO_URI) }
    }

    fun randomWardenVideoUri(): Uri =
        wardenVideoUri() ?: defaultWardenVideoUris().random(Random(System.nanoTime()))

    fun saveRoomVideo(uri: Uri) {
        prefs.edit { putString(KEY_ROOM_VIDEO_URI, uri.toString()) }
    }

    fun customRoomVideoUri(): Uri? = prefs.getString(KEY_ROOM_VIDEO_URI, null)?.let(Uri::parse)

    fun clearRoomVideo() {
        prefs.edit { remove(KEY_ROOM_VIDEO_URI) }
    }

    fun roomVideoUri(): Uri =
        customRoomVideoUri() ?: defaultRoomVideoUri()

    private fun defaultRoomVideoUri(): Uri =
        Uri.parse("android.resource://${context.packageName}/${R.raw.warning_teacher_v2_idle_3s}")

    private fun defaultWardenVideoUris(): List<Uri> = listOf(
        Uri.parse("android.resource://${context.packageName}/${R.raw.warning_teacher_v2_vertical_face_center}"),
        Uri.parse("android.resource://${context.packageName}/${R.raw.warning_teacher_0625_vertical_follow}")
    )

    private fun KakaoPlaceDocument.toStudyPlace(): StudyPlace? {
        val placeName = placeName.trim()
        if (placeName.isBlank()) return null
        val category = categoryName
            .substringAfterLast(">")
            .trim()
            .ifBlank { categoryGroupName.trim() }
            .ifBlank { "장소" }
        val address = roadAddressName.trim().ifBlank { addressName.trim() }
        return StudyPlace(
            id = id.ifBlank { placeUrl.ifBlank { placeName } },
            name = placeName,
            category = category,
            address = address,
            phone = phone.trim(),
            placeUrl = placeUrl.trim(),
            distanceMeters = distance.toIntOrNull()
        )
    }

    private fun kakaoLocalError(error: Throwable): Throwable {
        val http = error as? HttpException ?: return error
        val detail = runCatching { http.response()?.errorBody()?.string() }
            .getOrNull()
            ?.takeIf { it.isNotBlank() }
            ?.let { " 응답: ${it.take(180)}" }
            .orEmpty()
        return when (http.code()) {
            401 -> IllegalStateException("Kakao Local API 인증 실패입니다. REST API 키가 맞는지 확인하세요.$detail", error)
            403 -> IllegalStateException("Kakao Local API 권한 오류입니다. REST API 키가 아닌 다른 앱 키를 넣었거나, Kakao Developers 앱에서 Local API 사용 권한이 막혀 있을 수 있습니다.$detail", error)
            429 -> IllegalStateException("Kakao Local API 호출 한도를 초과했습니다. 잠시 후 다시 시도하세요.$detail", error)
            else -> IllegalStateException("Kakao Local API 호출 실패(${http.code()})입니다.$detail", error)
        }
    }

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
        val maxAccepted = maximumAcceptedMs(session)
        return when {
            excuse.contains("화장실") -> minOf(maxAccepted, 5 * 60_000L)
            excuse.contains("물") -> minOf(maxAccepted, 3 * 60_000L)
            else -> 0L
        }
    }

    private fun maximumAcceptedMs(session: StudySessionEntity): Long =
        (session.totalTimeMs - session.pureFocusTimeMs).coerceAtLeast(0L) / 2

    private suspend fun syncUserToFirestore(user: UserEntity) {
        runCatching {
            withTimeoutOrNull(FIRESTORE_EVENT_TIMEOUT_MS) {
                firebaseRanking.syncUser(user)
            }
        }
    }

    private fun syncLoginState(user: UserEntity) {
        syncScope.launch {
            ensureGoogleFirestoreReady(user)
            val remoteGroupId = restoreGroupId(user.userId, user)
            val syncedUser = if (remoteGroupId != null && remoteGroupId != user.groupId) {
                user.copy(groupId = remoteGroupId).also { dao.upsertUser(it) }
            } else {
                user
            }
            syncLocalGroupIfAvailable(syncedUser)
            syncUserToFirestore(syncedUser)
            if (hasLocalSessions(syncedUser.userId)) {
                retryRecentSessionSync(syncedUser)
            } else {
                hydrateRemoteRecordCacheIfEmpty(syncedUser)
            }
        }
    }

    private suspend fun ensureGoogleFirestoreReady(user: UserEntity): Boolean {
        return runCatching {
            withTimeoutOrNull(FIRESTORE_BOOTSTRAP_TIMEOUT_MS) {
                firebaseRanking.ensureFirestoreReadyForGoogleUser(user)
                true
            } == true
        }.getOrDefault(false)
    }

    private fun scheduleGroupSyncIfNeeded(
        group: GroupEntity,
        user: UserEntity,
        best: StudySessionEntity?
    ) {
        if (isGroupSynced(group)) return
        val syncKey = "${group.groupId}:${group.inviteCode}"
        val shouldStart = synchronized(groupSyncLock) {
            pendingGroupSyncs.add(syncKey)
        }
        if (!shouldStart) return
        syncScope.launch {
            try {
                if (retryGroupAndMembershipSync(group, user, best)) {
                    markGroupSynced(group)
                }
            } finally {
                synchronized(groupSyncLock) {
                    pendingGroupSyncs.remove(syncKey)
                }
            }
        }
    }

    private fun isGroupSynced(group: GroupEntity): Boolean =
        prefs.getString(KEY_SYNCED_GROUP_ID, null) == group.groupId &&
            prefs.getString(KEY_SYNCED_GROUP_INVITE_CODE, null) == group.inviteCode

    private fun markGroupSynced(group: GroupEntity) {
        prefs.edit {
            putString(KEY_SYNCED_GROUP_ID, group.groupId)
            putString(KEY_SYNCED_GROUP_INVITE_CODE, group.inviteCode)
        }
    }

    private suspend fun remoteGroupByInviteCode(inviteCode: String): GroupEntity? {
        return runCatching {
            withTimeoutOrNull(FIRESTORE_GROUP_SYNC_TIMEOUT_MS) {
                firebaseRanking.groupByInviteCode(inviteCode)
            } ?: throw IllegalStateException(
                "Firestore 기본 데이터베이스가 없거나 응답하지 않아 초대 코드를 확인하지 못했습니다. Firebase 콘솔에서 Cloud Firestore의 (default) 데이터베이스를 확인하세요."
            )
        }.getOrElse { error ->
            throw IllegalStateException(firestoreGroupLookupMessage(error), error)
        }
    }

    private fun firestoreGroupLookupMessage(error: Throwable): String {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        return when (firestoreError?.code) {
            FirebaseFirestoreException.Code.NOT_FOUND ->
                "Firestore 기본 데이터베이스(default)가 없습니다. Firebase 콘솔에서 Cloud Firestore 데이터베이스를 먼저 생성해야 초대 코드 참여가 가능합니다."
            FirebaseFirestoreException.Code.PERMISSION_DENIED ->
                "Firestore 보안 규칙이 초대 코드 조회를 거부했습니다. 디버그 중에는 study_groups와 study_group_invites 읽기 권한을 허용해야 합니다."
            FirebaseFirestoreException.Code.UNAVAILABLE ->
                "Firestore 서버에 연결할 수 없습니다. 네트워크 또는 Firebase 서비스 상태를 확인하세요."
            else -> error.message?.takeIf { it.isNotBlank() }
                ?: "Firestore 연결에 실패해서 초대 코드를 확인할 수 없습니다."
        }
    }

    private suspend fun retryGroupAndMembershipSync(
        group: GroupEntity,
        user: UserEntity,
        best: StudySessionEntity?
    ): Boolean {
        val synced = runCatching {
            withTimeoutOrNull(FIRESTORE_GROUP_SYNC_TIMEOUT_MS) {
                firebaseRanking.syncGroup(group)
                firebaseRanking.syncUser(user)
                best?.let { firebaseRanking.syncBestRanking(user, it) }
                true
            } == true
        }.getOrDefault(false)
        if (synced) return true
        delay(FIRESTORE_RETRY_DELAY_MS)
        return runCatching {
            withTimeoutOrNull(FIRESTORE_GROUP_SYNC_TIMEOUT_MS) {
                firebaseRanking.syncGroup(group)
                firebaseRanking.syncUser(user)
                best?.let { firebaseRanking.syncBestRanking(user, it) }
                true
            } == true
        }.getOrDefault(false)
    }

    private suspend fun retryMembershipSync(user: UserEntity, best: StudySessionEntity?): Boolean {
        val synced = runCatching {
            withTimeoutOrNull(FIRESTORE_GROUP_SYNC_TIMEOUT_MS) {
                firebaseRanking.syncUser(user)
                best?.let { firebaseRanking.syncBestRanking(user, it) }
                true
            } == true
        }.getOrDefault(false)
        if (synced) return true
        delay(FIRESTORE_RETRY_DELAY_MS)
        return runCatching {
            withTimeoutOrNull(FIRESTORE_GROUP_SYNC_TIMEOUT_MS) {
                firebaseRanking.syncUser(user)
                best?.let { firebaseRanking.syncBestRanking(user, it) }
                true
            } == true
        }.getOrDefault(false)
    }

    private suspend fun syncLocalGroupIfAvailable(user: UserEntity) {
        val groupId = user.groupId ?: return
        val group = dao.getGroup(groupId) ?: return
        if (group.inviteCode.isBlank()) return
        scheduleGroupSyncIfNeeded(
            group = group,
            user = user,
            best = dao.getBestSessionForUser(user.userId)
        )
    }

    private suspend fun hasLocalSessions(userId: String): Boolean =
        dao.getRecentSessionsForUser(userId, 1).isNotEmpty()

    private fun retryRecentSessionSync(user: UserEntity) {
        syncScope.launch {
            runCatching {
                dao.getRecentSessionsForUser(user.userId, SYNC_RETRY_SESSION_LIMIT).forEach { session ->
                    firebaseRanking.syncSession(user, session)
                    dao.getEventsForSession(session.sessionId).forEach { event ->
                        firebaseRanking.uploadEvent(user.userId, event)
                    }
                }
            }
        }
    }

    private suspend fun hydrateRemoteRecordCacheIfEmpty(user: UserEntity) {
        if (hasLocalSessions(user.userId)) return
        val cacheUserId = prefs.getString(KEY_REMOTE_CACHE_USER_ID, null)
        val cacheCheckedAt = prefs.getLong(KEY_REMOTE_CACHE_CHECKED_AT, 0L)
        if (cacheUserId == user.userId && cacheCheckedAt > 0L) return
        runCatching {
            val remoteSessions = withTimeoutOrNull(FIRESTORE_READ_TIMEOUT_MS) {
                firebaseRanking.sessionsForUser(user.userId, REMOTE_RECENT_SESSION_LIMIT)
            } ?: return@runCatching
            remoteSessions.forEach { dao.insertSession(it) }
            prefs.edit {
                putString(KEY_REMOTE_CACHE_USER_ID, user.userId)
                putLong(KEY_REMOTE_CACHE_CHECKED_AT, System.currentTimeMillis())
            }
        }
    }

    private fun localGroupId(savedUser: UserEntity?): String? =
        savedUser?.groupId?.takeUnless { it == LEGACY_DEFAULT_GROUP_ID }

    private suspend fun restoreGroupId(userId: String, savedUser: UserEntity?): String? {
        if (savedUser?.groupId != null && savedUser.groupId != LEGACY_DEFAULT_GROUP_ID) return savedUser.groupId
        val group = runCatching {
            withTimeoutOrNull(FIRESTORE_UPLOAD_TIMEOUT_MS) {
                firebaseRanking.groupForUser(userId)
            }
        }.getOrNull() ?: return null
        if (group.groupId == LEGACY_DEFAULT_GROUP_ID) return null
        dao.upsertGroup(group)
        markGroupSynced(group)
        return group.groupId
    }

    private fun dayRange(dateMillis: Long): Pair<Long, Long> {
        val startOfDay = Calendar.getInstance().apply {
            timeInMillis = dateMillis
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val start = startOfDay.timeInMillis
        val end = (startOfDay.clone() as Calendar).apply {
            add(Calendar.DAY_OF_MONTH, 1)
        }.timeInMillis
        return start to end
    }

    private suspend fun localRankingFallback(
        user: UserEntity,
        period: RankingPeriod,
        best: StudySessionEntity?
    ): List<RankingItem> {
        val sessions = when (period) {
            RankingPeriod.OVERALL -> dao.getRecentSessionsForUser(user.userId, LOCAL_OVERALL_RANKING_LIMIT)
                .ifEmpty { best?.let { listOf(it) }.orEmpty() }
            RankingPeriod.TODAY, RankingPeriod.MONTH -> {
                val (start, end) = periodRange(period)
                dao.getSessionsForDay(user.userId, start, end)
            }
        }
        if (sessions.isEmpty()) return emptyList()
        val pureMs = sessions.sumOf { it.pureFocusTimeMs }
        val score = sessions.map { it.focusScore }.average().toInt()
        return listOf(RankingItem(1, user.nickname, pureMs, score))
    }

    private fun periodRange(period: RankingPeriod): Pair<Long, Long> {
        val calendar = Calendar.getInstance().apply {
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return when (period) {
            RankingPeriod.TODAY -> {
                calendar.set(Calendar.HOUR_OF_DAY, 0)
                calendar.set(Calendar.MINUTE, 0)
                val start = calendar.timeInMillis
                calendar.add(Calendar.DAY_OF_MONTH, 1)
                start to calendar.timeInMillis
            }
            RankingPeriod.MONTH -> {
                calendar.set(Calendar.DAY_OF_MONTH, 1)
                calendar.set(Calendar.HOUR_OF_DAY, 0)
                calendar.set(Calendar.MINUTE, 0)
                val start = calendar.timeInMillis
                calendar.add(Calendar.MONTH, 1)
                start to calendar.timeInMillis
            }
            RankingPeriod.OVERALL -> 0L to Long.MAX_VALUE
        }
    }

    companion object {
        private const val KEY_USER_ID = "user_id"
        private const val KEY_NICKNAME = "nickname"
        private const val KEY_WARDEN_VIDEO_URI = "warden_video_uri"
        private const val KEY_ROOM_VIDEO_URI = "room_video_uri"
        private const val KEY_REMOTE_CACHE_USER_ID = "remote_cache_user_id"
        private const val KEY_REMOTE_CACHE_CHECKED_AT = "remote_cache_checked_at"
        private const val KEY_SYNCED_GROUP_ID = "synced_group_id"
        private const val KEY_SYNCED_GROUP_INVITE_CODE = "synced_group_invite_code"
        private const val LOGIN_REQUIRED_MESSAGE = "Google 로그인이 필요합니다."
        private const val LEGACY_DEFAULT_GROUP_ID = "pnu-cse-2"
        private const val MISTRAL_MODEL = "mistral-small-latest"
        private const val DEFAULT_STUDY_PLACE_QUERY = "스터디카페"
        private const val PNU_LONGITUDE = "129.0821"
        private const val PNU_LATITUDE = "35.2319"
        private const val KAKAO_LOCAL_RADIUS_METERS = 2_500
        private const val KAKAO_LOCAL_PAGE_SIZE = 10
        private const val KAKAO_LOCAL_TIMEOUT_MS = 5_000L
        private const val MISTRAL_TIMEOUT_MS = 12_000L
        private const val FIRESTORE_UPLOAD_TIMEOUT_MS = 1_500L
        private const val FIRESTORE_EVENT_TIMEOUT_MS = 1_000L
        private const val FIRESTORE_RANKING_TIMEOUT_MS = 3_000L
        private const val FIRESTORE_READ_TIMEOUT_MS = 3_000L
        private const val FIRESTORE_BOOTSTRAP_TIMEOUT_MS = 8_000L
        private const val FIRESTORE_GROUP_SYNC_TIMEOUT_MS = 20_000L
        private const val FIRESTORE_RETRY_DELAY_MS = 2_000L
        private const val SYNC_RETRY_SESSION_LIMIT = 20
        private const val REMOTE_RECENT_SESSION_LIMIT = 100L
        private const val LOCAL_OVERALL_RANKING_LIMIT = 500
        @Volatile private var instance: AppRepository? = null

        fun get(context: Context): AppRepository {
            return instance ?: synchronized(this) {
                instance ?: AppRepository(context.applicationContext).also { instance = it }
            }
        }
    }
}
