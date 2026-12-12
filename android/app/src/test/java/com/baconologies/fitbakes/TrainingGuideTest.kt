package com.baconologies.fitbakes

import org.junit.Assert.*
import org.junit.Test

class TrainingGuideTest {
    @Test fun stopwatchUsesOnlyActiveTime() {
        assertEquals(12, elapsedSeconds(5000, 1000, 8000))
        assertEquals(5, elapsedSeconds(5000, 0, 90000))
        assertEquals(0, elapsedSeconds(0, 8000, 1000))
        assertEquals(86400, elapsedSeconds(999999999, 0, 0))
    }
    @Test fun displayAndAssetSlugAreSafe() {
        assertEquals("01:05", formatTrainingTime(65))
        assertEquals("1:01:01", formatTrainingTime(3661))
        assertEquals("lateral-raise", exerciseAssetSlug("Lateral Raise"))
        assertNull(exerciseAssetSlug("../private"))
    }
}
