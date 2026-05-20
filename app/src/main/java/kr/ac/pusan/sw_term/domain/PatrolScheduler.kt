package kr.ac.pusan.sw_term.domain

import kotlin.random.Random

class PatrolScheduler(
    private val minIntervalMs: Long = 3 * 60_000L,
    private val maxIntervalMs: Long = 7 * 60_000L,
    private val random: Random = Random.Default
) {
    fun nextDelayMs(): Long {
        require(minIntervalMs <= maxIntervalMs)
        return random.nextLong(minIntervalMs, maxIntervalMs + 1)
    }
}
