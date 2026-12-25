package de.fembiond.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class UnrestDaytimeTest {
    private val day = LocalDate.of(2026, 3, 2)
    private fun ep(offset: Long, hour: Int, minute: Int = 0, level: Int = 3) =
        Episode(time = day.plusDays(offset).atTime(hour, minute), durationMinutes = null, level = level, symptoms = emptyList(), triggers = emptyList(), helped = emptyList())

    @Test
    fun hoursMapToDayParts() {
        assertEquals(DayPart.NIGHT, DayPart.of(23))
        assertEquals(DayPart.NIGHT, DayPart.of(0))
        assertEquals(DayPart.NIGHT, DayPart.of(3))
        assertEquals(DayPart.EARLY, DayPart.of(4))
        assertEquals(DayPart.EARLY, DayPart.of(8))
        assertEquals(DayPart.MORNING, DayPart.of(9))
        assertEquals(DayPart.AFTERNOON, DayPart.of(12))
        assertEquals(DayPart.EVENING, DayPart.of(21))
        // die Mitte jeder Tageszeit fällt wieder in dieselbe Tageszeit
        DayPart.entries.forEach { assertEquals(it, DayPart.of(it.representativeMinute / 60)) }
    }

    @Test
    fun earlyMorningClusterIsNamedAsPeak() {
        val eps = (0L..5L).map { ep(it, 5, 30) } + listOf(ep(6, 15), ep(7, 20), ep(8, 10, 30, level = 5))
        val d = UnrestDaytimes.analyze(eps)
        assertEquals(9, d.known)
        assertEquals(DayPart.EARLY, d.peak!!.part)
        assertEquals(6, d.peak!!.count)
        assertEquals(1, d.parts.first { it.part == DayPart.MORNING }.panic)
        assertEquals(1.0, d.parts.sumOf { it.share }, 0.001)
    }

    @Test
    fun backfilledEpisodesWithoutTimeOfDayAreLeftOut() {
        // 12:00 Uhr = beim Nachtragen keine Tageszeit angegeben
        val eps = (0L..9L).map { ep(it, 12, 0) } + listOf(ep(10, 6), ep(11, 6), ep(12, 14))
        val d = UnrestDaytimes.analyze(eps)
        assertEquals(3, d.known)
        assertEquals(10, d.unknown)
        assertEquals(0, d.parts.first { it.part == DayPart.AFTERNOON }.count - 1)
        assertNull("zu wenige Episoden mit Uhrzeit für eine Aussage", d.peak)
        assertFalse(UnrestDaytimes.timeKnown(eps.first()))
        assertTrue(UnrestDaytimes.timeKnown(ep(0, 12, 1)))
    }

    @Test
    fun evenSpreadHasNoPeak() {
        val eps = (0L..11L).map { ep(it, listOf(6, 10, 14, 19)[(it % 4).toInt()]) }
        assertNull(UnrestDaytimes.analyze(eps).peak)
    }

    @Test
    fun peakBecomesAnInsight() {
        val start = LocalDate.of(2026, 1, 1)
        val periods = (0..3).map { PeriodRecord(start = start.plusDays(it * 28L), end = start.plusDays(it * 28L + 4)) }
        val today = start.plusDays(100)
        val eps = (0L..8L).map { Episode(time = start.plusDays(10 + it * 9).atTime(5, 15), durationMinutes = null, level = 3, symptoms = emptyList(), triggers = emptyList(), helped = emptyList()) }
        val r = Analytics.analyze(AnalysisInput(CycleEngine.analyze(periods, emptyList(), today), emptyList(), eps, emptyList(), emptyList(), start, today))
        assertTrue(r.insights.any { it.contains("am frühen Morgen") && it.contains("9 von 9") })
    }
}
