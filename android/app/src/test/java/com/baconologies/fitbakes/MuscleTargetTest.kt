package com.baconologies.fitbakes
import org.junit.Assert.assertEquals
import org.junit.Test
class MuscleTargetTest {
    @Test fun primaryOverridesSecondary(){
        assertEquals(1,muscleTargetState("lats",setOf("lats"),setOf("lats")))
        assertEquals(2,muscleTargetState("biceps",setOf("lats"),setOf("biceps")))
        assertEquals(0,muscleTargetState("chest",emptySet(),emptySet()))
    }
}
