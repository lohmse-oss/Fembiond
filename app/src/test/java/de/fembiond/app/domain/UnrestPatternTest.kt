package de.fembiond.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class UnrestPatternTest {

    private val start = LocalDate.of(2026, 1, 1)
    private val lengths = listOf(25, 24, 26, 23, 25, 24)
    private val starts = lengths.runningFold(start) { d, l -> d.plusDays(l.toLong()) }
    private val periods = starts.map { PeriodRecord(start = it, end = it.plusDays(4)) }
    private val today = starts.last().plusDays(5)
    private val summary = CycleEngine.analyze(periods, emptyList(), today)

    private fun episode(date: LocalDate, level: Int = 3) =
        Episode(time = date.atTime(7, 0), durationMinutes = null, level = level, symptoms = emptyList(), triggers = emptyList(), helped = emptyList(), backfilled = true)

    /** Nur unruhige Tage nachgetragen – wie bei einer Rückschau aus Notizen: keine ruhigen Tage erfasst. */
    private fun episodes(): List<Episode> = buildList {
        starts.dropLast(1).forEachIndexed { i, s ->
            // Zyklustag 21–22 in fünf von sechs Zyklen
            if (i != 2) { add(episode(s.plusDays(20))); add(episode(s.plusDays(21), 4)) }
            // einzelne verstreute Tage
            if (i == 0) add(episode(s.plusDays(4), 1))
            if (i == 3) add(episode(s.plusDays(9), 2))
        }
    }

    @Test
    fun recurringWindowIsFoundWithoutCalmDays() {
        val eps = episodes()
        val p = UnrestPatterns.analyze(summary, eps, emptySet(), start, today)
        assertEquals(5, p.cyclesWithData)
        val w = p.windows.first()
        assertTrue("Fenster ${w.fromDay}–${w.toDay}", w.fromDay in 20..21 && w.toDay in 22..23)
        assertEquals(5, w.cycles)
        assertEquals(5, w.of)
        assertNotNull(w.daysBeforePeriod)
        assertTrue(w.premenstrual)
        assertEquals(1, p.windows.size)
        assertEquals(5, p.perDay[20].cycles)
        assertEquals(1, p.perDay[4].cycles)
    }

    @Test
    fun premenstrualShareIsCountedPerCycle() {
        val p = UnrestPatterns.analyze(summary, episodes(), emptySet(), start, today)
        val pre = p.premenstrual!!
        assertEquals(5, pre.of)
        assertEquals(5, pre.cycles)
    }

    @Test
    fun cyclesWithoutAnyRecordDoNotCount() {
        val one = listOf(episode(starts[0].plusDays(20)))
        val p = UnrestPatterns.analyze(summary, one, emptySet(), start, today)
        assertEquals(1, p.cyclesWithData)
        assertTrue(p.windows.isEmpty())
    }

    @Test
    fun scatteredUnrestGivesNoWindow() {
        val eps = starts.dropLast(1).mapIndexed { i, s -> episode(s.plusDays(2L + i * 4)) }
        val p = UnrestPatterns.analyze(summary, eps, emptySet(), start, today)
        assertEquals(6, p.cyclesWithData)
        assertTrue(p.windows.isEmpty())
    }

    @Test
    fun insightNamesTheWindowAndBiasedRatesAreWithheld() {
        val eps = episodes()
        val med = MedicationPhase(1, "Famenita", "oral", "100 mg", ScheduleType.CYCLIC, 14, 25, starts[4].plusDays(13), null)
        val s = CycleEngine.analyze(periods, listOf(med), today)
        val r = Analytics.analyze(AnalysisInput(s, emptyList(), eps, listOf(med), emptyList(), start, today))
        assertTrue(r.insights.any { it.startsWith("Wiederkehrendes Muster") && it.contains("5 von 5") })
        // Es wurden nur unruhige Tage erfasst: „pro 30 Tage“ wäre rechnerisch immer 30 und wird nicht ausgegeben
        val base = r.compare.first()
        assertTrue(base.baseline)
        assertEquals(null, base.unrestPer30)
        assertEquals(0, base.calmDays)
        assertNotNull(base.unrestDaysPerCycle)
        assertFalse(base.dailyTracking)
        assertEquals("Progesteron (Famenita), Zyklustag 14–25", r.compare[1].label)
        // Unterschiedlich erfasste Abschnitte werden nicht als „vorher → nachher“ gegenübergestellt
        assertTrue(r.insights.none { it.contains("Tage mit Unruhe je Zyklus") })
    }
}
