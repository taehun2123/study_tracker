package kr.ac.pusan.sw_term.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class StudyCalculatorTest {
    @Test
    fun focusScoreAppliesPenaltiesAndClamp() {
        val score = StudyCalculator.focusScore(
            FocusPenalty(
                faceMissingCount = 2,
                sleepyCount = 1,
                headAwayCount = 1,
                warningCount = 3,
                continuousFocusBonus = 0
            )
        )
        assertEquals(44, score)
    }

    @Test
    fun pureFocusTimeAcceptsAiExcuseButNeverNegative() {
        assertEquals(53_000L, StudyCalculator.pureFocusTime(60_000L, 10_000L, 2_000L, 5_000L))
        assertEquals(0L, StudyCalculator.pureFocusTime(10_000L, 20_000L, 0L))
    }

    @Test
    fun patrolDelayIsWithinConfiguredRange() {
        val scheduler = PatrolScheduler(100L, 200L, Random(7))
        repeat(20) {
            assertTrue(scheduler.nextDelayMs() in 100L..200L)
        }
    }

    @Test
    fun focusTrackerWarnsAfterThreshold() {
        val tracker = FocusStateTracker()
        assertEquals(false, tracker.update(FocusEventType.FACE_MISSING, 0L))
        assertEquals(true, tracker.update(FocusEventType.FACE_MISSING, 11_000L))
        tracker.update(FocusEventType.FOCUSED, 12_000L)
        val counters = tracker.snapshot(12_000L)
        assertEquals(1, counters.faceMissingCount)
        assertEquals(1, counters.warningCount)
    }
}
