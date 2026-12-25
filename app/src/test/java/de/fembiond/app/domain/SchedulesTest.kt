package de.fembiond.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate

/** Wöchentliche Einnahme, Einnahme bei Bedarf und Ergänzungsmittel. */
class SchedulesTest {
    private val start = LocalDate.of(2026, 1, 1)
    private val starts = (0..4).map { start.plusDays(it * 28L) }
    private val periods = starts.map { PeriodRecord(start = it, end = it.plusDays(4)) }
    /** Ein Sonntag. */
    private val today = LocalDate.of(2026, 4, 26)

    private val vitaminD = MedicationPhase(1, "Vitamin D", "oral", "20000 IE", ScheduleType.WEEKLY, null, null, start, null, weekdays = setOf(DayOfWeek.SUNDAY), supplement = true)
    private val magnesium = MedicationPhase(2, "Magnesium", "oral", "300 mg", ScheduleType.AS_NEEDED, null, null, start, null, supplement = true)

    @Test
    fun weeklyIntakeIsDueOnlyOnItsWeekday() {
        val s = CycleEngine.analyze(periods, listOf(vitaminD), today)
        assertTrue(CycleEngine.intakeDue(vitaminD, s, today))
        assertFalse(CycleEngine.intakeDue(vitaminD, s, today.minusDays(1)))
        val o = IntakePlan.overviews(listOf(vitaminD), s, emptySet(), today).single()
        assertEquals(listOf(today), o.days.filter { it.due }.map { it.date })
        assertEquals("jeden So", vitaminD.scheduleLabel())
        // letzter Sonntag nicht abgehakt → am Montag offen
        assertEquals(listOf(today), IntakePlan.openOn(listOf(vitaminD), s, emptySet(), today).map { it.date })
        assertTrue(IntakePlan.openOn(listOf(vitaminD), s, setOf(1L to today), today).isEmpty())
    }

    @Test
    fun asNeededIsNeverDueButCanBeTicked() {
        val s = CycleEngine.analyze(periods, listOf(magnesium), today)
        val o = IntakePlan.overviews(listOf(magnesium), s, setOf(2L to today.minusDays(2)), today).single()
        assertTrue(o.days.none { it.due })
        assertTrue(o.days.all { it.loggable })
        assertTrue("nichts gilt als vergessen", o.open.isEmpty())
        assertEquals(magnesium.id, o.today.phase!!.id)
        assertTrue(o.days[4].taken)
        assertTrue(IntakePlan.openOn(listOf(magnesium), s, emptySet(), today).isEmpty())
        assertEquals("bei Bedarf", magnesium.scheduleLabel())
    }

    @Test
    fun supplementsDoNotMakeACycleMedicated() {
        val s = CycleEngine.analyze(periods, listOf(vitaminD, magnesium), today)
        assertTrue(s.cycles.none { it.medicated })
        val progesterone = MedicationPhase(3, "Progesteron", "oral", "200 mg", ScheduleType.CYCLIC, 14, 25, starts[3], null)
        assertTrue(CycleEngine.analyze(periods, listOf(vitaminD, progesterone), today).cycles.any { it.medicated })
    }

    @Test
    fun supplementsStayOutOfTheBeforeAfterComparison() {
        val progesterone = MedicationPhase(3, "Progesteron", "oral", "200 mg", ScheduleType.CYCLIC, 14, 25, starts[3].plusDays(13), null)
        val meds = listOf(vitaminD, magnesium, progesterone)
        val s = CycleEngine.analyze(periods, meds, today)
        val occ = generateSequence(start) { it.plusDays(1) }.takeWhile { !it.isAfter(today) }.map { TermOccurrence(it.atTime(20, 0), ScaleTerms.SLEEP_QUALITY, Category.BODY, 3) }.toList()
        val r = Analytics.analyze(AnalysisInput(s, occ, emptyList(), meds, emptyList(), start, today))
        // Vitamin D läuft seit dem ersten Tag – trotzdem gibt es eine Grundlinie „Ohne Medikation“
        assertEquals("Ohne Medikation", r.compare.first().label)
        assertEquals(3 * 28 + 13, r.compare.first().trackedDays)
        assertTrue(r.compare.none { it.label.contains("Vitamin") || it.label.contains("Magnesium") })
    }

    @Test
    fun weekdaysSeparateTreatmentsWhenMerging() {
        val wednesday = vitaminD.copy(id = 9, weekdays = setOf(DayOfWeek.WEDNESDAY))
        assertFalse(MedicationNames.sameTreatment(vitaminD, wednesday))
        assertTrue(MedicationNames.sameTreatment(vitaminD, vitaminD.copy(id = 9)))
    }
}
