package com.baconologies.fitbakes
import org.junit.Assert.*
import org.junit.Test
class SystemMotionTest {
    @Test fun pressFeedbackHonorsReducedMotion(){
        assertEquals(.97f,SystemMotion.pressScale(true,true),0f)
        assertEquals(1f,SystemMotion.pressScale(true,false),0f)
        assertEquals(1f,SystemMotion.pressScale(false,true),0f)
    }
    @Test fun rarityUsesExplicitFallback(){
        assertEquals("gold",rarityToneName("Legendary"))
        assertEquals("neutral",rarityToneName("unknown"))
    }
}
