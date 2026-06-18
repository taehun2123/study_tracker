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
    fun activeElapsedIncludesCurrentRunningSegment() {
        assertEquals(
            75_000L,
            StudyCalculator.activeElapsedMs(
                accumulatedMs = 15_000L,
                activeStartedAt = 100_000L,
                now = 160_000L,
                paused = false
            )
        )
    }

    @Test
    fun activeElapsedDoesNotAdvanceWhilePaused() {
        assertEquals(
            15_000L,
            StudyCalculator.activeElapsedMs(
                accumulatedMs = 15_000L,
                activeStartedAt = 100_000L,
                now = 160_000L,
                paused = true
            )
        )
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

    @Test
    fun focusTrackerIgnoresShortBlinkAsSleepy() {
        val tracker = FocusStateTracker()
        tracker.update(FocusEventType.SLEEPY, 0L)
        tracker.update(FocusEventType.FOCUSED, 300L)

        val counters = tracker.snapshot(300L)

        assertEquals(0, counters.sleepyCount)
        assertEquals(0L, counters.distractionMs)
    }

    @Test
    fun focusTrackerCountsSustainedSleepyEvent() {
        val tracker = FocusStateTracker()
        tracker.update(FocusEventType.SLEEPY, 0L)
        tracker.update(FocusEventType.FOCUSED, 2_500L)

        val counters = tracker.snapshot(2_500L)

        assertEquals(1, counters.sleepyCount)
        assertEquals(2_500L, counters.distractionMs)
    }

    @Test
    fun activeDistractionSnapshotAlreadyIncludesWarningCountdown() {
        val tracker = FocusStateTracker()
        tracker.update(FocusEventType.FACE_MISSING, 0L)
        tracker.update(FocusEventType.FACE_MISSING, 10_000L)

        val counters = tracker.snapshot(25_000L)

        assertEquals(25_000L, counters.distractionMs)
        assertEquals(0L, StudyCalculator.pureFocusTime(25_000L, counters.distractionMs, 0L))
    }

    @Test
    fun aiAcceptedSecondsAreClampedBeforeConversion() {
        assertEquals(0L, StudyCalculator.acceptedSecondsToMs(-1L, 12_500L))
        assertEquals(12_000L, StudyCalculator.acceptedSecondsToMs(Long.MAX_VALUE, 12_500L))
    }

    @Test
    fun groupRankingOnlyReplacesRecordWithSameOrHigherBestScore() {
        assertEquals(false, StudyCalculator.shouldReplaceRanking("team", 50.0, "team", 49.9))
        assertEquals(true, StudyCalculator.shouldReplaceRanking("team", 50.0, "team", 50.0))
        assertEquals(true, StudyCalculator.shouldReplaceRanking("old-team", 90.0, "new-team", 30.0))
    }

    @Test
    fun hanjaInAiResponseIsDetectedBeforeDisplay() {
        assertTrue(StudyCalculator.containsHanja("집중 判定 결과"))
        assertTrue(StudyCalculator.containsHanja("호환 한자 \uF900"))
        assertTrue(StudyCalculator.containsHanja("보충 한자 \uD840\uDC00"))
        assertEquals(false, StudyCalculator.containsHanja("집중 판정 결과"))
    }
}
