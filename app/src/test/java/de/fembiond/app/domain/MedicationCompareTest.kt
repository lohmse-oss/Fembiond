package de.fembiond.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class MedicationCompareTest {

    private val start = LocalDate.of(2026, 1, 1)
    private val starts = (0..6).map { start.plusDays(it * 28L) }
    private val periods = starts.map { PeriodRecord(start = it, end = it.plusDays(4)) }
    private val today = starts.last().plusDays(3)

    /** Dieselbe Behandlung dreimal unterschiedlich eingetragen: je Einnahmezyklus eine Phase. */
    private val meds = listOf(
        MedicationPhase(1, "FAMENITA® l", "oral", "100mg", ScheduleType.CYCLIC, 14, 25, starts[3].plusDays(13), starts[3].plusDays(24)),
        MedicationPhase(2, "Progesteron", "oral", "100 mg", ScheduleType.CYCLIC, 14, 25, starts[4].plusDays(13), starts[4].plusDays(24)),
        MedicationPhase(3, "Progesteron - Famenita", "oral", "100 mg", ScheduleType.CYCLIC, 14, 25, starts[5].plusDays(13), null),
    )

    private fun input(): AnalysisInput {
        val summary = CycleEngine.analyze(periods, meds, today)
        val occ = mutableListOf<TermOccurrence>()
        val eps = mutableListOf<Episode>()
        var d = start
        while (!d.isAfter(today)) {
            occ += TermOccurrence(d.atTime(20, 0), ScaleTerms.SLEEP_QUALITY, Category.BODY, 3)
            val day = CycleEngine.dayInfo(summary, d)!!.cycleDay
            val medicated = !d.isBefore(meds[0].start)
            // ohne Medikation 4 unruhige Tage je Zyklus, mit 1
            if (day in (if (medicated) 22..22 else 20..23)) eps += Episode(time = d.atTime(8, 0), durationMinutes = null, level = 3, symptoms = emptyList(), triggers = emptyList(), helped = emptyList())
            d = d.plusDays(1)
        }
        return AnalysisInput(summary, occ, eps, meds, emptyList(), start, today)
    }

    @Test
    fun oneRowPerTreatmentInsteadOfOnePerPhase() {
        val r = Analytics.analyze(input())
        assertEquals(listOf("Ohne Medikation", "Progesteron (Famenita), Zyklustag 14–25"), r.compare.map { it.label })
        assertTrue(r.compare[0].baseline)
        assertFalse(r.compare[1].detail)
    }

    @Test
    fun pauseBetweenIntakeCyclesCountsAsTreatment() {
        val r = Analytics.analyze(input())
        val (base, treated) = r.compare
        // Vor der ersten Einnahme: 3 volle Zyklen plus 13 Tage
        assertEquals(3 * 28 + 13, base.trackedDays)
        assertEquals(daysBetween(meds[0].start, today) + 1, treated.trackedDays)
        assertTrue(base.unrestPer30!! > treated.unrestPer30!!)
        assertEquals(4.0, base.unrestDaysPerCycle!!, 0.01)
        assertEquals(3, base.cyclesWithData)
        assertTrue(treated.unrestDaysPerCycle!! < 2.0)
    }

    @Test
    fun insightComparesTheTreatmentOnce() {
        val r = Analytics.analyze(input())
        assertEquals(1, r.insights.count { it.startsWith("Vergleich ohne Medikation") })
        assertTrue(r.insights.none { it.contains("FAMENITA") })
    }

    @Test
    fun nonComplaintsAreNotComparedAroundThePeriod() {
        val base = input()
        val extra = base.occurrences + (1..6).flatMap { c ->
            (1..7).flatMap { k ->
                val d = starts[c].minusDays(k.toLong())
                listOf(TermOccurrence(d.atTime(9, 0), "ausgeglichen", Category.MIND, 3), TermOccurrence(d.atTime(9, 0), "Schmierblutung", Category.BODY, null), TermOccurrence(d.atTime(9, 0), "gereizt", Category.MIND, 3))
            }
        }
        val r = Analytics.analyze(base.copy(occurrences = extra))
        assertTrue(r.drsp.any { it.term == "gereizt" })
        assertTrue(r.drsp.none { it.term == "ausgeglichen" || it.term == "Schmierblutung" })
    }

    @Test
    fun manyShortCyclesAreMentioned() {
        val lengths = listOf(24, 23, 25, 24, 22, 24, 26, 23)
        val s = lengths.runningFold(start) { d, l -> d.plusDays(l.toLong()) }
        val summary = CycleEngine.analyze(s.map { PeriodRecord(start = it, end = it.plusDays(4)) }, emptyList(), s.last().plusDays(2))
        val r = Analytics.analyze(AnalysisInput(summary, emptyList(), emptyList(), emptyList(), emptyList(), start, s.last().plusDays(2)))
        assertTrue(r.insights.any { it.contains("kürzer als 25 Tage") })
    }
}
