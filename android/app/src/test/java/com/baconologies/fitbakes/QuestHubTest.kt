package com.baconologies.fitbakes
import org.junit.Assert.*
import org.junit.Test
class QuestHubTest {
    @Test fun fractionalProgress(){assertEquals(.125f,questProgress(.25,2.0),.001f);assertEquals(1f,questProgress(4.0,3.0),0f);assertEquals(0f,questProgress(1.0,0.0),0f)}
    @Test fun normalizedMetric(){assertEquals("distancekm",metricName("Distance_Km"))}
}
