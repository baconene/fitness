package com.baconologies.fitbakes
import org.junit.Assert.assertEquals
import org.junit.Test
class SystemWindowMotionTest {
    @Test fun windowNeverScalesFromZero(){
        assertEquals(.96f,SystemWindowMotion.scale(0f),.0001f)
        assertEquals(.98f,SystemWindowMotion.scale(.5f),.0001f)
        assertEquals(1f,SystemWindowMotion.scale(1f),.0001f)
        assertEquals(1f,SystemWindowMotion.scale(2f),.0001f)
    }
}
