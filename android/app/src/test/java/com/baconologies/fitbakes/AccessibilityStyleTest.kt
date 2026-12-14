package com.baconologies.fitbakes
import org.junit.Assert.*
import org.junit.Test
class AccessibilityStyleTest {
    @Test fun frameAndTouchSpacing(){
        assertEquals(16f,GlassStyle.PanelPaddingDp-GlassStyle.FrameInsetDp,0f)
        assertTrue(GlassStyle.TouchTargetDp>=48f)
        assertTrue(GlassStyle.ControlGapDp>=8f)
    }
    @Test fun representativeTextAndControlContrast(){
        assertTrue(GlassStyle.contrast(0xF0F5FF,0x1B3854)>=4.5)
        assertTrue(GlassStyle.contrast(0xA8B6D0,0x1B3854)>=4.5)
        assertTrue(GlassStyle.contrast(0x83E9FF,0x18364B)>=4.5)
        assertTrue(GlassStyle.contrast(0x080C19,0x72CDE4)>=4.5)
        assertTrue(GlassStyle.contrast(0x5DAAC0,0x18364B)>=3.0)
    }
    @Test fun smallScreensAndLargeTextCanScroll(){
        assertFalse(GlassStyle.useScrollableTraining(412f,760f,1f))
        assertTrue(GlassStyle.useScrollableTraining(320f,760f,1f))
        assertTrue(GlassStyle.useScrollableTraining(412f,590f,1f))
        assertTrue(GlassStyle.useScrollableTraining(412f,760f,1.5f))
    }
}
