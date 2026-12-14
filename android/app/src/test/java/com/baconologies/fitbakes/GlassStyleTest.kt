package com.baconologies.fitbakes
import org.junit.Assert.*
import org.junit.Test
class GlassStyleTest {
    @Test fun edgeIsThinAndTranslucent(){assertTrue(GlassStyle.EdgeAlpha<.5f);assertTrue(GlassStyle.EdgeWidthDp<1f);assertTrue(GlassStyle.PanelRadiusDp>=12f)}
    @Test fun progressBounds(){assertEquals(0f,GlassStyle.progress(-1f),0f);assertEquals(0f,GlassStyle.progress(Float.NaN),0f);assertEquals(1f,GlassStyle.progress(2f),0f)}
}
