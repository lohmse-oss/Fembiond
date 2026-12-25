package de.fembiond.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class MedicationNamesTest {

    private fun d(s: String) = LocalDate.parse(s)
    private fun phase(id: Long, name: String, start: String, end: String?, dose: String = "100 mg", form: String = "oral", schedule: ScheduleType = ScheduleType.CYCLIC) =
        MedicationPhase(id, name, form, dose, schedule, if (schedule == ScheduleType.CYCLIC) 14 else null, if (schedule == ScheduleType.CYCLIC) 25 else null, d(start), end?.let(::d))

    @Test
    fun brandAndSubstanceAreRecognised() {
        assertEquals("Progesteron", MedicationNames.parse("Progesteron").substance)
        val brand = MedicationNames.parse("FAMENITA® l")
        assertEquals("Progesteron", brand.substance)
        assertEquals("Famenita", brand.brand)
        assertEquals("Progesteron (Famenita)", brand.label)
        val both = MedicationNames.parse("Progesteron - Famenita")
        assertEquals("Progesteron", both.substance)
        assertEquals("Famenita", both.brand)
    }

    @Test
    fun spellingVariantsShareOneKey() {
        val keys = listOf("Progesteron", "progesteron ", "Progesteron – Famenita", "Famenita", "FAMENITA®", "Famenita 200mg", "Utrogest", "Utrogestkapseln", "Progesterron")
            .map { MedicationNames.parse(it).key }.toSet()
        assertEquals(setOf("progesteron"), keys)
        assertEquals(MedicationNames.parse("Vitamin D").key, MedicationNames.parse("vitamin-d").key)
        assertEquals(MedicationNames.parse("Vitamin D").key, MedicationNames.parse("Vitamin  D3").key)
    }

    @Test
    fun unknownNamesStayApartButIgnoreSpelling() {
        val a = MedicationNames.parse("Mein Tee")
        assertNull(a.substance)
        assertEquals(a.key, MedicationNames.parse("mein-tee").key)
        assertFalse(a.key == MedicationNames.parse("Anderer Tee").key)
        assertFalse(MedicationNames.parse("Estradiol").key == MedicationNames.parse("Progesteron").key)
    }

    @Test
    fun doseIsTakenFromNameAndCleaned() {
        assertEquals("200 mg", MedicationNames.parse("Utrogest 200mg").doseInName)
        assertEquals("200 mg", MedicationNames.cleanDose("200mg"))
        assertEquals("20000 IE", MedicationNames.cleanDose("20000 i.e."))
        assertEquals("FAMENITA l", MedicationNames.clean("FAMENITA® l"))
        assertEquals("Progesteron – Famenita", MedicationNames.clean("Progesteron  -  Famenita"))
    }

    @Test
    fun phasesOfTheSameTreatmentFormOneGroup() {
        val meds = listOf(
            phase(1, "FAMENITA® l", "2026-11-19", "2026-11-30"),
            phase(2, "Progesteron", "2026-12-15", "2026-12-24", dose = "200mg"),
            phase(3, "Famenita", "2026-12-25", null, dose = "200mg"),
        )
        val groups = MedicationNames.groups(meds)
        val main = groups.filter { !it.isDoseDetail }
        assertEquals(1, main.size)
        assertEquals("Progesteron (Famenita)", main[0].shortLabel)
        assertEquals(3, main[0].phases.size)
        // Die Einnahmepause zwischen zwei Zyklen gehört zur Behandlungszeit
        assertEquals(1, main[0].spans.size)
        assertTrue(main[0].activeOn(d("2026-12-05")))
        assertFalse(main[0].activeOn(d("2026-11-18")))
        // Zwei Dosierungen → zwei Unterteilungen
        val details = groups.filter { it.isDoseDetail }
        assertEquals(2, details.size)
        assertTrue(details.any { it.label.contains("100 mg") } && details.any { it.label.contains("200 mg") })
    }

    @Test
    fun differentFormsOrSubstancesAreSeparateGroups() {
        val meds = listOf(
            phase(1, "Progesteron", "2026-01-01", "2026-03-01"),
            phase(2, "Utrogest", "2026-03-02", null, form = "vaginal"),
            phase(3, "Vitamin D", "2026-01-01", null, dose = "20000 IE", schedule = ScheduleType.CONTINUOUS),
        )
        val main = MedicationNames.groups(meds).filter { !it.isDoseDetail }
        assertEquals(3, main.size)
        assertEquals(3, main.map { it.shortLabel }.toSet().size)
    }

    @Test
    fun continuousPhasesAreNotBridgedAcrossGaps() {
        val meds = listOf(
            phase(1, "Sertralin", "2026-01-01", "2026-02-01", schedule = ScheduleType.CONTINUOUS),
            phase(2, "Sertralin", "2026-03-01", null, schedule = ScheduleType.CONTINUOUS),
        )
        val g = MedicationNames.groups(meds).single { !it.isDoseDetail }
        assertEquals(2, g.spans.size)
        assertFalse(g.activeOn(d("2026-02-15")))
    }

    @Test
    fun renamedPhaseIsOfferedForMerging() {
        val meds = listOf(
            phase(1, "FAMENITA® l", "2026-11-19", "2026-11-30"),
            phase(2, "Progesteron", "2026-12-15", "2026-12-24", dose = "200mg, ab Zyklustag 22 auf 100mg reduziert").copy(note = "Arzt"),
            phase(3, "Famenita", "2026-12-25", null, dose = "200mg, ab Zyklustag 22 auf 100mg reduziert"),
        )
        val clusters = MedicationNames.duplicateClusters(meds)
        assertEquals(1, clusters.size)
        assertEquals(listOf(2L, 3L), clusters[0].map { it.id })
        val merged = MedicationNames.merged(clusters[0])
        assertEquals(3L, merged.id)
        assertEquals("Famenita", merged.name)
        assertEquals(d("2026-12-15"), merged.start)
        assertNull(merged.end)
        assertEquals("Arzt", merged.note)
    }

    @Test
    fun realDoseChangeIsNotADuplicate() {
        val meds = listOf(
            phase(1, "Progesteron", "2026-01-01", "2026-02-01", dose = "100 mg"),
            phase(2, "Progesteron", "2026-02-02", null, dose = "200 mg"),
        )
        assertTrue(MedicationNames.duplicateClusters(meds).isEmpty())
        assertFalse(MedicationNames.sameTreatment(meds[0], meds[1]))
        assertTrue(MedicationNames.sameTreatment(meds[0], meds[0].copy(name = "Utrogest", note = "x")))
    }

    @Test
    fun phaseEndingBeforeItsStartIsFlaggedAndIgnored() {
        val broken = phase(1, "Progesteron", "2026-12-25", "2026-12-24")
        assertEquals(listOf(broken), MedicationNames.invalid(listOf(broken)))
        assertTrue(MedicationNames.groups(listOf(broken)).isEmpty())
    }

    @Test
    fun nextCyclicPhaseKeepsNameAndDose() {
        val meds = listOf(phase(1, "FAMENITA® l", "2026-11-19", "2026-11-30", dose = "100 mg"))
        val next = MedicationNames.nextCyclicPhase(meds, d("2026-12-15"))
        assertEquals("FAMENITA l", next.name)
        assertEquals("100 mg", next.dose)
        assertEquals(0L, next.id)
        assertEquals(d("2026-12-15"), next.start)
        assertNull(next.end)
        assertEquals("Progesteron", MedicationNames.nextCyclicPhase(emptyList(), d("2026-12-15")).name)
    }
}
