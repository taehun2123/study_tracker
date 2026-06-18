package kr.ac.pusan.sw_term.domain

import kotlin.math.max
import kotlin.math.min

data class FocusPenalty(
    val faceMissingCount: Int,
    val sleepyCount: Int,
    val headAwayCount: Int,
    val warningCount: Int,
    val continuousFocusBonus: Int
)

object StudyCalculator {
    fun focusScore(penalty: FocusPenalty): Int {
        val raw = 100 -
            penalty.faceMissingCount * 10 -
            penalty.sleepyCount * 7 -
            penalty.headAwayCount * 5 -
            penalty.warningCount * 8 +
            penalty.continuousFocusBonus
        return min(100, max(0, raw))
    }

    fun pureFocusTime(
        totalTimeMs: Long,
        distractionMs: Long,
        notReturnedMs: Long,
        aiAcceptedMs: Long = 0L
    ): Long = max(0L, totalTimeMs - distractionMs - notReturnedMs + aiAcceptedMs)

    fun activeElapsedMs(
        accumulatedMs: Long,
        activeStartedAt: Long,
        now: Long,
        paused: Boolean
    ): Long {
        val runningMs = if (paused) 0L else now - activeStartedAt
        return max(0L, accumulatedMs + runningMs)
    }

    fun rankingScore(pureFocusTimeMs: Long, focusScore: Int): Double {
        val minutes = pureFocusTimeMs / 60_000.0
        return minutes * 0.7 + focusScore * 0.3
    }

    fun shouldReplaceRanking(
        currentGroupId: String?,
        currentScore: Double?,
        candidateGroupId: String,
        candidateScore: Double
    ): Boolean =
        currentGroupId != candidateGroupId || currentScore == null || candidateScore >= currentScore

    fun acceptedSecondsToMs(acceptedSeconds: Long, maximumAcceptedMs: Long): Long {
        val maximumSeconds = max(0L, maximumAcceptedMs) / 1000L
        return acceptedSeconds.coerceIn(0L, maximumSeconds) * 1000L
    }

    fun containsHanja(text: String): Boolean =
        text.codePoints().anyMatch { codePoint ->
            codePoint in 0x3400..0x4DBF ||
                codePoint in 0x4E00..0x9FFF ||
                codePoint in 0xF900..0xFAFF ||
                codePoint in 0x20000..0x2FA1F
        }

    fun formatDuration(ms: Long): String {
        val totalSeconds = max(0L, ms / 1000)
        val hours = totalSeconds / 3600
        val minutes = (totalSeconds % 3600) / 60
        val seconds = totalSeconds % 60
        return "%02d:%02d:%02d".format(hours, minutes, seconds)
    }
}
