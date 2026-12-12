package com.baconologies.fitbakes

import org.junit.Assert.assertEquals
import org.junit.Test

class ProgressTest {
    @Test fun progressIsClampedAndHandlesEmptyTargets() {
        assertEquals(0f, progressFraction(12, 0), 0f)
        assertEquals(0f, progressFraction(-5, 100), 0f)
        assertEquals(0.5f, progressFraction(50, 100), 0f)
        assertEquals(1f, progressFraction(250, 100), 0f)
    }
}
