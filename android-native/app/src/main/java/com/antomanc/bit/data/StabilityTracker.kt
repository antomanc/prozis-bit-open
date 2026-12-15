package com.antomanc.bit.data

import kotlin.math.abs
import kotlin.math.min

/**
 * App-side stability estimate. The firmware also exposes a stable flag in its
 * diagnostic record, but it is only refreshed with the DIAG read; this tracker
 * follows the live notify stream and keeps the UI honest between polls.
 *
 * A reading counts as stable once:
 *  - at least [windowMs] has elapsed since the tracker (re)started, so a fresh
 *    connection cannot call the first frame stable;
 *  - every sample inside the sliding window is within [toleranceGrams];
 *  - the current value is at least [minimumGrams] away from zero, because zero
 *    noise should never be offered as a weighing.
 */
class StabilityTracker(
    private val windowMs: Long = 2_000L,
    private val toleranceGrams: Int = 1,
    private val minimumGrams: Int = 2,
) {
    private data class Sample(val at: Long, val grams: Int)

    private val samples = ArrayDeque<Sample>()
    private var startedAt: Long? = null

    fun update(grams: Int, at: Long): Boolean {
        if (startedAt == null) startedAt = at
        samples.addLast(Sample(at, grams))
        while (samples.isNotEmpty() && at - samples.first().at > windowMs) {
            samples.removeFirst()
        }
        if (abs(grams) < minimumGrams) return false
        if (samples.size < MIN_SAMPLES) return false
        val start = startedAt ?: return false
        if (at - start < windowMs) return false
        var min = Int.MAX_VALUE
        var max = Int.MIN_VALUE
        for (sample in samples) {
            min = min(min, sample.grams)
            max = maxOf(max, sample.grams)
        }
        return max - min <= toleranceGrams
    }

    fun reset() {
        samples.clear()
        startedAt = null
    }

    private companion object {
        const val MIN_SAMPLES = 3
    }
}
