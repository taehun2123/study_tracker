package kr.ac.pusan.sw_term.domain

enum class FocusEventType(val label: String) {
    FOCUSED("집중 중"),
    FACE_MISSING("얼굴 미감지"),
    SLEEPY("졸림 감지"),
    HEAD_AWAY("고개 이탈"),
    MULTIPLE_FACES("다중 얼굴"),
    CAMERA_BLOCKED("카메라 가림"),
    PATROL("순찰 이벤트")
}

data class FocusCounters(
    val faceMissingCount: Int = 0,
    val sleepyCount: Int = 0,
    val headAwayCount: Int = 0,
    val warningCount: Int = 0,
    val distractionMs: Long = 0L
)

class FocusStateTracker {
    private var activeEvent: FocusEventType = FocusEventType.FOCUSED
    private var eventStartedAt: Long = -1L
    private var lastWarningAt: Long = 0L
    var counters: FocusCounters = FocusCounters()
        private set

    fun update(event: FocusEventType, now: Long): Boolean {
        if (event == FocusEventType.FOCUSED) {
            finishActive(now)
            activeEvent = FocusEventType.FOCUSED
            eventStartedAt = -1L
            return false
        }
        if (activeEvent != event) {
            finishActive(now)
            activeEvent = event
            eventStartedAt = now
        }
        val elapsed = now - eventStartedAt
        val shouldWarn = when (event) {
            FocusEventType.FACE_MISSING -> elapsed >= 10_000L
            FocusEventType.SLEEPY -> elapsed >= 5_000L
            FocusEventType.HEAD_AWAY -> elapsed >= 7_000L
            FocusEventType.MULTIPLE_FACES, FocusEventType.CAMERA_BLOCKED -> elapsed >= 5_000L
            FocusEventType.PATROL -> true
            FocusEventType.FOCUSED -> false
        }
        if (shouldWarn && now - lastWarningAt > 10_000L) {
            lastWarningAt = now
            counters = counters.copy(warningCount = counters.warningCount + 1)
            return true
        }
        return false
    }

    private fun finishActive(now: Long) {
        if (activeEvent == FocusEventType.FOCUSED || eventStartedAt < 0L) return
        val duration = (now - eventStartedAt).coerceAtLeast(0L)
        if (activeEvent == FocusEventType.SLEEPY && duration < MIN_SLEEPY_DISTRACTION_MS) return
        counters = when (activeEvent) {
            FocusEventType.FACE_MISSING -> counters.copy(
                faceMissingCount = counters.faceMissingCount + 1,
                distractionMs = counters.distractionMs + duration
            )
            FocusEventType.SLEEPY -> counters.copy(
                sleepyCount = counters.sleepyCount + 1,
                distractionMs = counters.distractionMs + duration
            )
            FocusEventType.HEAD_AWAY -> counters.copy(
                headAwayCount = counters.headAwayCount + 1,
                distractionMs = counters.distractionMs + duration
            )
            else -> counters.copy(distractionMs = counters.distractionMs + duration)
        }
    }

    fun snapshot(now: Long): FocusCounters {
        finishActive(now)
        activeEvent = FocusEventType.FOCUSED
        eventStartedAt = -1L
        return counters
    }

    companion object {
        private const val MIN_SLEEPY_DISTRACTION_MS = 2_000L
    }
}
