package com.antomanc.bit

import com.antomanc.bit.data.StabilityTracker
import com.antomanc.bit.ui.dialRange
import com.antomanc.bit.ui.formatWeight
import com.antomanc.bit.ui.weightNumber
import com.antomanc.bit.data.WeightUnit
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StabilityTrackerTest {
    @Test
    fun `becomes stable after two seconds within one gram`() {
        val tracker = StabilityTracker()
        assertFalse(tracker.update(100, 0))
        assertFalse(tracker.update(100, 500))
        assertFalse(tracker.update(100, 1_000))
        assertFalse(tracker.update(100, 1_500))
        assertTrue(tracker.update(101, 2_000))
    }

    @Test
    fun `stays unstable while the reading drifts`() {
        val tracker = StabilityTracker()
        tracker.update(100, 0)
        tracker.update(104, 500)
        tracker.update(110, 1_000)
        tracker.update(118, 1_500)
        assertFalse(tracker.update(121, 2_000))
    }

    @Test
    fun `zero and one gram are never considered stable`() {
        val tracker = StabilityTracker()
        assertFalse(tracker.update(0, 0))
        tracker.update(0, 500)
        tracker.update(0, 1_000)
        tracker.update(0, 1_500)
        assertFalse(tracker.update(0, 2_000))

        val tiny = StabilityTracker()
        tiny.update(1, 0)
        tiny.update(1, 1_000)
        tiny.update(1, 2_000)
        assertFalse(tiny.update(1, 2_500))
    }

    @Test
    fun `reset clears the window`() {
        val tracker = StabilityTracker()
        tracker.update(100, 0)
        tracker.update(100, 1_000)
        tracker.update(100, 2_000)
        assertTrue(tracker.update(100, 2_500))
        tracker.reset()
        assertFalse(tracker.update(100, 3_000))
    }

    @Test
    fun `a jump after settling is not immediately stable`() {
        val tracker = StabilityTracker()
        tracker.update(100, 0)
        tracker.update(100, 1_000)
        tracker.update(100, 2_000)
        assertTrue(tracker.update(100, 2_500))
        // Sudden load change must invalidate stability until the window refills.
        assertFalse(tracker.update(400, 3_000))
        assertFalse(tracker.update(400, 3_500))
        assertFalse(tracker.update(400, 4_000))
    }
}

class FormatTest {
    @Test
    fun `gram values use a true minus sign for negatives`() {
        assertEquals("247", weightNumber(247, WeightUnit.Grams))
        assertEquals("0", weightNumber(0, WeightUnit.Grams))
        assertEquals("\u221212", weightNumber(-12, WeightUnit.Grams))
    }

    @Test
    fun `ounces convert at 28 point 3495 grams`() {
        val previous = Locale.getDefault()
        try {
            Locale.setDefault(Locale.US)
            assertEquals("8.71", weightNumber(247, WeightUnit.Ounces))
            assertEquals("0.00", weightNumber(0, WeightUnit.Ounces))
            assertEquals("247 g", formatWeight(247, WeightUnit.Grams))
            assertEquals("8.71 oz", formatWeight(247, WeightUnit.Ounces))
        } finally {
            Locale.setDefault(previous)
        }
    }

    @Test
    fun `dial range auto-ranges with headroom`() {
        assertEquals(10, dialRange(0))
        assertEquals(10, dialRange(5))
        assertEquals(20, dialRange(12))
        assertEquals(50, dialRange(24))
        assertEquals(500, dialRange(247))
        assertEquals(1_000, dialRange(700))
        assertEquals(5_000, dialRange(3_000))
        assertEquals(30_000, dialRange(32_000))
    }
}
