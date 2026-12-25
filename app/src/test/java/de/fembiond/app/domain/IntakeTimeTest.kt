package de.fembiond.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class IntakeTimeTest {
    private val day = LocalDate.of(2026, 3, 20)
    private val phase = MedicationPhase(1, "Progesteron", "oral", "200 mg, ab Zyklustag 22 auf 100 mg reduziert", ScheduleType.CYCLIC, 14, 25, day.minusDays(60), null)

    @Test
    fun tickingTodayRecordsTheCurrentTime() {
        assertEquals(22 * 60 + 40, IntakeTime.defaultMinute(day, day.atTime(22, 40)))
    }

    @Test
    fun tickingYesterdayShortlyAfterMidnightCountsAsLateIntake() {
        assertEquals(1440 + 35, IntakeTime.defaultMinute(day.minusDays(1), day.atTime(0, 35)))
        // am nächsten Morgen nachgetragen: Uhrzeit unbekannt
        assertNull(IntakeTime.defaultMinute(day.minusDays(1), day.atTime(8, 0)))
        assertNull(IntakeTime.defaultMinute(day.minusDays(3), day.atTime(0, 35)))
    }

    @Test
    fun parsesCommonWaysToWriteATime() {
        assertEquals(22 * 60 + 15, IntakeTime.parse("22:15"))
        assertEquals(22 * 60 + 15, IntakeTime.parse("22.15"))
        assertEquals(22 * 60 + 15, IntakeTime.parse("2215"))
        assertEquals(22 * 60, IntakeTime.parse("22 Uhr"))
        assertEquals(22 * 60, IntakeTime.parse("22"))
        assertEquals(30, IntakeTime.parse("0:30"))
        assertNull(IntakeTime.parse("25:00"))
        assertNull(IntakeTime.parse("abends"))
        assertEquals("00:30", IntakeTime.format(1470))
        assertEquals(1470, IntakeTime.withMidnight(30))
        assertEquals(22 * 60, IntakeTime.withMidnight(22 * 60))
    }

    @Test
    fun doseOptionsComeFromThePhaseText() {
        assertEquals(listOf("200 mg", "100 mg"), IntakeTime.doseOptions(phase.dose))
        assertEquals("200 mg", IntakeTime.effectiveDose(phase, null))
        assertEquals("100 mg", IntakeTime.effectiveDose(phase, IntakeInfo(dose = "100 mg")))
    }

    private fun ep(d: LocalDate, level: Int = 3) = Episode(time = d.atTime(6, 0), durationMinutes = null, level = level, symptoms = emptyList(), triggers = emptyList(), helped = emptyList())

    @Test
    fun lateIntakeFollowedByUnrestShowsUpAsDifference() {
        val start = day.minusDays(40)
        // 6 Einnahmen gegen 21:30 ohne Unruhe am Folgetag, 5 nach Mitternacht, davon 4 mit Unruhe am Folgetag
        val early = (0L..5L).map { IntakeRecord(start.plusDays(it * 2), phase, IntakeInfo(21 * 60 + 30)) }
        val late = (0L..4L).map { IntakeRecord(start.plusDays(20 + it * 2), phase, IntakeInfo(1440 + 20)) }
        val eps = late.take(4).map { ep(it.date.plusDays(1)) }
        val e = IntakeEffectsAnalysis.analyze(early + late, eps, start, day)
        assertEquals(11, e.total)
        assertEquals(11, e.withTime)
        val rows = e.byTime.associateBy { it.label }
        assertEquals(0, rows.getValue("21–23 Uhr").nextDayUnrest)
        assertEquals(6, rows.getValue("21–23 Uhr").intakes)
        assertEquals(4, rows.getValue("nach Mitternacht").nextDayUnrest)
        assertEquals(5, rows.getValue("nach Mitternacht").intakes)
        val text = IntakeEffectsAnalysis.insight(e)
        assertNotNull(text)
        assertTrue(text!!.contains("nach Mitternacht") && text.contains("4 von 5"))
    }

    @Test
    fun doseGroupsUseTheDayDoseBeforeThePhaseDose() {
        val start = day.minusDays(30)
        val full = (0L..4L).map { IntakeRecord(start.plusDays(it), phase) }
        val reduced = (5L..9L).map { IntakeRecord(start.plusDays(it), phase, IntakeInfo(dose = "100 mg")) }
        val e = IntakeEffectsAnalysis.analyze(full + reduced, listOf(ep(start.plusDays(7))), start, day)
        assertEquals(setOf("200 mg", "100 mg"), e.byDose.map { it.label }.toSet())
        assertEquals(1, e.byDose.first { it.label == "100 mg" }.nextDayUnrest)
        assertTrue("ohne Uhrzeiten gibt es keine Einteilung nach Uhrzeit", e.byTime.isEmpty())
    }

    @Test
    fun fewIntakesGiveNoInsightAndSupplementsAreIgnored() {
        val start = day.minusDays(10)
        val few = listOf(IntakeRecord(start, phase, IntakeInfo(21 * 60)), IntakeRecord(start.plusDays(2), phase, IntakeInfo(1450)))
        assertNull(IntakeEffectsAnalysis.insight(IntakeEffectsAnalysis.analyze(few, listOf(ep(start.plusDays(3))), start, day)))
        val vitamin = phase.copy(id = 2, name = "Vitamin D", supplement = true, schedule = ScheduleType.WEEKLY)
        assertTrue(IntakeEffectsAnalysis.analyze(listOf(IntakeRecord(start, vitamin)), emptyList(), start, day).isEmpty)
    }

    @Test
    fun intakeWhoseNextDayIsStillOpenIsNotCounted() {
        val e = IntakeEffectsAnalysis.analyze(listOf(IntakeRecord(day, phase, IntakeInfo(1300)), IntakeRecord(day.minusDays(3), phase, IntakeInfo(1300))), emptyList(), day.minusDays(10), day)
        assertEquals(1, e.total)
    }
}
