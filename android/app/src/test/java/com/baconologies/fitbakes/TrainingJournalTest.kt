package com.baconologies.fitbakes
import org.junit.Assert.*
import org.junit.Test
import java.time.YearMonth
import java.time.LocalDate
class TrainingJournalTest {
    @Test fun everyDayAppearsExactlyOnce(){
        val month=YearMonth.of(2026,12)
        val cells=calendarDates(month)
        assertEquals(0,cells.size%7)
        assertEquals(31,cells.count{YearMonth.from(it)==month})
        assertEquals(LocalDate.of(2026,11,30),cells.first())
        assertEquals(cells.size,cells.distinct().size)
    }
}
