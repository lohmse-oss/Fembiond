package de.fembiond.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** Früherer Zeitraum, in dem nur die unruhigen Tage nachgetragen wurden – als „vollständig erfasst“ markiert. */
class CompleteRangeTest {
    private val start = LocalDate.of(2026, 1, 1)
    private val starts = (0..6).map { start.plusDays(it * 28L) }
    private val periods = starts.map { PeriodRecord(start = it, end = it.plusDays(4)) }
    private val today = starts.last().plusDays(3)
    private val med = MedicationPhase(1, "Progesteron", "oral", "200 mg", ScheduleType.CYCLIC, 14, 25, starts[3].plusDays(13), null)
    private val summary = CycleEngine.analyze(periods, listOf(med), today)

    private fun ep(d: LocalDate, backfilled: Boolean) = Episode(time = d.atTime(12, 0), durationMinutes = null, level = 3, symptoms = emptyList(), triggers = emptyList(), helped = emptyList(), backfilled = backfilled)

    private fun input(ranges: List<CompleteRange>): AnalysisInput {
        val occ = mutableListOf<TermOccurrence>()
        val eps = mutableListOf<Episode>()
        var d = start
        while (!d.isAfter(today)) {
            val day = CycleEngine.dayInfo(summary, d)!!.cycleDay
            val before = d.isBefore(med.start)
            // vor der Behandlung: nur die 4 unruhigen Tage je Zyklus nachgetragen, sonst nichts
            if (before) { if (day in 20..23) eps += ep(d, true) }
            else {
                occ += TermOccurrence(d.atTime(20, 0), ScaleTerms.SLEEP_QUALITY, Category.BODY, 3)
                if (day == 22) eps += ep(d, false)
            }
            d = d.plusDays(1)
        }
        return AnalysisInput(summary, occ, eps, listOf(med), emptyList(), start, today, unrestComplete = ranges)
    }

    @Test
    fun withoutMarkingNoFrequencyIsGivenForTheBackfilledMonths() {
        val base = Analytics.analyze(input(emptyList())).compare.first()
        assertTrue(base.baseline)
        assertFalse(base.dailyTracking)
        assertNull(base.unrestPer30)
    }

    @Test
    fun markedRangeTurnsUnrecordedDaysIntoCalmDays() {
        val range = CompleteRange(start = start, end = med.start.minusDays(1))
        val r = Analytics.analyze(input(listOf(range)))
        val (base, treated) = r.compare
        assertTrue(base.dailyTracking)
        assertEquals(range.days, base.unrestTrackedDays)
        // 3 volle Zyklen mit je 4 unruhigen Tagen in 97 Tagen
        assertEquals(12 * 30.0 / range.days, base.unrestPer30!!, 0.01)
        assertEquals(range.days - 12, base.calmDays)
        assertTrue(base.unrestPer30!! > treated.unrestPer30!!)
        assertEquals(range.days, r.completeDays)
        // der Hinweis auf den unfairen Vergleich entfällt
        assertTrue(r.insights.none { it.contains("nicht fair vergleichen") })
    }

    @Test
    fun markingDoesNotInventSleepOrEntryDays() {
        val range = CompleteRange(start = start, end = med.start.minusDays(1))
        val r = Analytics.analyze(input(listOf(range)))
        val base = r.compare.first()
        // Tage mit Einträgen bleiben die wirklich erfassten; Schlaf wird nicht hochgerechnet
        assertEquals(12, base.trackedDays)
        assertNull(base.meanSleep)
        assertEquals(Analytics.analyze(input(emptyList())).trackedDays, r.trackedDays)
    }

    @Test
    fun rangeOutsideTheEvaluatedPeriodIsClipped() {
        val range = CompleteRange(start = start.minusDays(50), end = start.plusDays(9))
        assertEquals(10, Analytics.analyze(input(listOf(range))).completeDays)
    }

    @Test
    fun spansAreReadWithoutLengthLimit() {
        val t = LocalDate.of(2026, 12, 25)
        assertEquals(LocalDate.of(2026, 9, 1) to LocalDate.of(2026, 11, 18), DateInput.parseSpan("1.9.–18.11.", t))
        assertEquals(LocalDate.of(2025, 11, 1) to LocalDate.of(2026, 2, 15), DateInput.parseSpan("1.11. bis 15.2.", t))
        assertEquals(LocalDate.of(2025, 11, 1) to LocalDate.of(2026, 2, 15), DateInput.parseSpan("1.11.25 - 15.2.26", t))
        assertNull(DateInput.parseSpan("1.9.", t))
    }
}
