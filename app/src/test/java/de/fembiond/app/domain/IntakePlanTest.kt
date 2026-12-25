package de.fembiond.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class IntakePlanTest {

    private val cycleStart = LocalDate.of(2026, 3, 1)
    private val periods = listOf(PeriodRecord(start = cycleStart.minusDays(28), end = cycleStart.minusDays(24)), PeriodRecord(start = cycleStart, end = cycleStart.plusDays(4)))
    /** Zyklustag 20 – mitten im Einnahmefenster 14–25. */
    private val today = cycleStart.plusDays(19)

    /** Dieselbe Behandlung, seit heute unter anderem Namen weitergeführt. */
    private val old = MedicationPhase(1, "Progesteron", "oral", "200 mg", ScheduleType.CYCLIC, 14, 25, cycleStart.plusDays(13), today.minusDays(1))
    private val new = MedicationPhase(2, "Famenita", "oral", "200 mg", ScheduleType.CYCLIC, 14, 25, today, null)
    private val meds = listOf(old, new)
    private val summary = CycleEngine.analyze(periods, meds, today)

    @Test
    fun oneOverviewPerTreatmentAcrossRenamedPhases() {
        val o = IntakePlan.overviews(meds, summary, emptySet(), today).single()
        assertEquals(new, o.current)
        assertEquals(7, o.days.size)
        assertEquals(today, o.today.date)
        // Zyklustag 14 liegt 6 Tage zurück: alle 7 Tage sind Einnahmetage
        assertTrue(o.days.all { it.due })
        // gestern gehört zur alten Phase, heute zur neuen
        assertEquals(old.id, o.days[5].phase!!.id)
        assertEquals(new.id, o.today.phase!!.id)
    }

    @Test
    fun forgottenDayIsOpenUntilTicked() {
        val yesterday = today.minusDays(1)
        val taken = (2..6).map { old.id to today.minusDays(it.toLong()) }.toSet()
        val open = IntakePlan.overviews(meds, summary, taken, today).single().open
        assertEquals(listOf(yesterday), open.map { it.date })
        // nachgetragen: der Haken landet bei der Phase, die an dem Tag galt
        assertEquals(old.id, open.single().phase!!.id)
        assertTrue(IntakePlan.overviews(meds, summary, taken + (old.id to yesterday), today).single().open.isEmpty())
    }

    @Test
    fun todayIsNeverCountedAsOpen() {
        val o = IntakePlan.overviews(meds, summary, (1..6).map { old.id to today.minusDays(it.toLong()) }.toSet(), today).single()
        assertFalse(o.today.taken)
        assertTrue(o.open.isEmpty())
    }

    @Test
    fun daysOutsideSchemeAreNotDue() {
        val day13 = cycleStart.plusDays(12)
        val o = IntakePlan.overviews(listOf(old.copy(start = cycleStart, end = null)), CycleEngine.analyze(periods, listOf(old.copy(start = cycleStart, end = null)), day13.plusDays(1)), emptySet(), day13.plusDays(1)).single()
        assertNull(o.days[5].phase)          // Zyklustag 13
        assertTrue(o.today.due)              // Zyklustag 14
        assertTrue(o.open.isEmpty())
    }

    @Test
    fun cardStaysForAWeekAfterTheLastIntakeDay() {
        val ended = old.copy(end = cycleStart.plusDays(24))
        val s = CycleEngine.analyze(periods, listOf(ended), cycleStart.plusDays(26))
        // Zyklustag 27: Schema vorbei, die letzten Einnahmetage lassen sich noch nachtragen
        val o = IntakePlan.overviews(listOf(ended), s, emptySet(), cycleStart.plusDays(26)).single()
        assertFalse(o.today.due)
        assertEquals(listOf(cycleStart.plusDays(20), cycleStart.plusDays(21), cycleStart.plusDays(22), cycleStart.plusDays(23), cycleStart.plusDays(24)), o.open.map { it.date })
        // zwei Wochen später taucht die Behandlung nicht mehr auf
        assertTrue(IntakePlan.overviews(listOf(ended), s, emptySet(), cycleStart.plusDays(40)).isEmpty())
    }

    @Test
    fun dueOnListsOneRowPerTreatmentAndKeepsStrayTicksRemovable() {
        val yesterday = today.minusDays(1)
        val row = IntakePlan.dueOn(meds, summary, setOf(old.id to yesterday), yesterday).single()
        assertTrue(row.taken)
        assertEquals(listOf(old.id), row.takenPhaseIds)
        // ein Haken an einem Tag ohne vorgesehene Einnahme bleibt sichtbar und lässt sich lösen
        val day5 = cycleStart.plusDays(4)
        val stray = IntakePlan.dueOn(listOf(old.copy(start = cycleStart)), summary, setOf(old.id to day5), day5).single()
        assertFalse(stray.due); assertTrue(stray.taken)
        assertTrue(IntakePlan.dueOn(meds, summary, emptySet(), day5).isEmpty())
    }
}
