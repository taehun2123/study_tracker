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

    fun rankingScore(pureFocusTimeMs: Long, focusScore: Int): Double {
        val minutes = pureFocusTimeMs / 60_000.0
        return minutes * 0.7 + focusScore * 0.3
    }

    fun formatDuration(ms: Long): String {
        val totalSeconds = max(0L, ms / 1000)
        val hours = totalSeconds / 3600
        val minutes = (totalSeconds % 3600) / 60
        val seconds = totalSeconds % 60
        return "%02d:%02d:%02d".format(hours, minutes, seconds)
    }
}
