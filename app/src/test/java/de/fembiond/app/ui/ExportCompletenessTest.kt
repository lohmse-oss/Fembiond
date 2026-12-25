package de.fembiond.app.ui

import de.fembiond.app.domain.AgentExport
import de.fembiond.app.domain.AnalysisInput
import de.fembiond.app.domain.Analytics
import de.fembiond.app.domain.CompactJson
import de.fembiond.app.domain.Episode
import de.fembiond.app.domain.MedicationPhase
import de.fembiond.app.domain.PeriodRecord
import de.fembiond.app.domain.ScheduleType
import de.fembiond.app.export.DiagnosticExport
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.temporal.IsoFields

/** Prüft, dass die Exporte nichts weglassen – insbesondere nicht die letzten Tage. */
class ExportCompletenessTest {

    private val base = SampleData.build()
    private val today = base.today

    /** Wie im echten Gebrauch: am letzten Tag nur eine Unruhe-Episode, eine Periode ohne Ende, ein umbenanntes Medikament. */
    private val data = base.copy(
        episodes = base.episodes + Episode(0, today.atTime(6, 30), null, 3, emptyList(), emptyList(), emptyList(), note = "früh wach"),
        periods = base.periods.dropLast(1) + base.periods.last().copy(end = null),
        medications = listOf(
            base.medications[0].copy(end = today.minusDays(3)),
            MedicationPhase(2, "FAMENITA® l", "oral", "100 mg", ScheduleType.CYCLIC, 14, 25, today.minusDays(2), null),
        ),
    )

    private fun agent(d: de.fembiond.app.data.AppData = data): String {
        val from = d.periods.minOf { it.start }
        val input = AnalysisInput(d.summary, d.occurrences, d.episodes, d.medications, d.gad, from, d.today, events = d.events)
        return AgentExport.build(input, Analytics.analyze(input), d.age, d.intakes, emptyList(), d.today, d.mrs)
    }

    private fun jsonOf(markdown: String): JsonObject =
        Json.parseToJsonElement(markdown.substringAfter("```json").substringBeforeLast("```")).jsonObject

    @Test
    fun diagnosticExportContainsEveryRecordedDay() {
        val root = Json.parseToJsonElement(DiagnosticExport.build(data, includeNotes = false)).jsonObject
        assertEquals(DiagnosticExport.SCHEMA, root["schema"]!!.jsonPrimitive.content)
        val tracked = root["computed"]!!.jsonObject["tracked_days"]!!.jsonArray.map { it.jsonObject["date"]!!.jsonPrimitive.content }.toSet()
        val expected = (data.occurrences.map { it.date } + data.episodes.map { it.date }).map { it.toString() }.toSet()
        assertEquals(expected, tracked)
        (0..6).map { today.minusDays(it.toLong()).toString() }.forEach { assertTrue("letzte Woche: $it fehlt", it in tracked) }
        assertEquals(data.entries.size, root["input_entries"]!!.jsonArray.size)
        assertEquals(data.episodes.size, root["input_unrest_episodes"]!!.jsonArray.size)
        assertEquals(data.intakes.size, root["input_intake_days"]!!.jsonArray.size)
    }

    @Test
    fun diagnosticExportMarksMissingValuesInsteadOfDroppingThem() {
        val root = Json.parseToJsonElement(DiagnosticExport.build(data, includeNotes = false)).jsonObject
        val lastPeriod = root["input_periods"]!!.jsonArray.last().jsonObject
        assertEquals(JsonNull, lastPeriod["end"])
        assertFalse(lastPeriod["end_recorded"]!!.jsonPrimitive.boolean)
        val lastDay = root["computed"]!!.jsonObject["tracked_days"]!!.jsonArray.last().jsonObject
        assertEquals(today.toString(), lastDay["date"]!!.jsonPrimitive.content)
        assertTrue(lastDay["unrest_episodes"]!!.jsonPrimitive.int >= 1)
        val med = root["input_medications"]!!.jsonArray.last().jsonObject
        assertEquals("Progesteron", med["substance"]!!.jsonPrimitive.content)
        assertEquals(JsonNull, med["end"])
        assertTrue(root["input_intake_days"]!!.jsonArray.all { it.jsonObject.containsKey("medication_id") })
    }

    @Test
    fun diagnosticExportEndsWithMarkerAndCoversCurrentWeek() {
        val text = DiagnosticExport.build(data, includeNotes = false)
        val root = Json.parseToJsonElement(text).jsonObject
        assertEquals("end_of_export", root.keys.last())
        assertEquals("coverage", root.keys.elementAt(4))
        val coverage = root["coverage"]!!.jsonObject
        assertEquals(0, coverage["records_outside_range_not_included"]!!.jsonPrimitive.int)
        assertEquals(today.toString(), coverage["last_unrest_episode"]!!.jsonPrimitive.content)
        assertEquals(7, coverage["last_7_days"]!!.jsonArray.size)
        val weeks = root["computed"]!!.jsonObject["weekly_trends"]!!.jsonArray
        assertEquals("KW ${today.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR)}", weeks.last().jsonObject["week"]!!.jsonPrimitive.content)
        assertTrue(weeks.any { it.jsonObject.containsKey("mean_sleep") })
        // Gleiche Behandlung unter zwei Namen → eine Gruppe
        assertEquals(1, root["medication_groups_used_in_analysis"]!!.jsonArray.count { !it.jsonObject["is_dose_detail"]!!.jsonPrimitive.boolean })
    }

    @Test
    fun notesOnlyOnRequest() {
        assertFalse(DiagnosticExport.build(data, includeNotes = false).contains("früh wach"))
        assertTrue(DiagnosticExport.build(data, includeNotes = true).contains("früh wach"))
    }

    @Test
    fun agentExportContainsLastWeekAndEndMarker() {
        val text = agent()
        val root = jsonOf(text)
        assertEquals(AgentExport.SCHEMA, root["schema"]!!.jsonPrimitive.content)
        val days = root["daily_entries"]!!.jsonArray.map { it.jsonObject["date"]!!.jsonPrimitive.content }.toSet()
        assertEquals(data.occurrences.map { it.date.toString() }.toSet(), days)
        (0..6).map { today.minusDays(it.toLong()).toString() }.forEach { assertTrue("letzte Woche: $it fehlt", it in days) }
        assertEquals(data.episodes.size, root["unrest_episodes"]!!.jsonArray.size)
        assertEquals(today.atTime(6, 30).toString(), root["unrest_episodes"]!!.jsonArray.last().jsonObject["datetime"]!!.jsonPrimitive.content)
        assertEquals("end_of_export", root.keys.last())
        assertTrue(text.trimEnd().lines().last().startsWith("— Ende des Exports"))
        assertTrue(text.contains("## Vollständigkeit"))
        assertFalse(text.contains(data.profile!!.name))
        val intakeDays = root["medication_phases"]!!.jsonArray.sumOf { it.jsonObject["intake_days_checked"]!!.jsonArray.size }
        assertEquals(data.intakes.size, intakeDays)
    }

    @Test
    fun agentExportSaysWhatTheRangeLeavesOut() {
        val from = today.minusDays(13)
        val input = AnalysisInput(data.summary, data.occurrences, data.episodes, data.medications, data.gad, from, today, events = data.events)
        val text = AgentExport.build(input, Analytics.analyze(input), data.age, data.intakes, emptyList(), today, data.mrs)
        val coverage = jsonOf(text)["coverage"]!!.jsonObject
        assertEquals(14, coverage["days_with_daily_entry"]!!.jsonPrimitive.int)
        assertTrue(coverage["records_outside_range_not_included"]!!.jsonPrimitive.int > 0)
        assertTrue(text.contains("Nicht enthalten, weil außerhalb des Zeitraums"))
    }

    @Test
    fun compactJsonIsValidAndMuchShorterThanPrettyPrint() {
        val text = DiagnosticExport.build(data, includeNotes = true)
        val root = Json.parseToJsonElement(text)
        val pretty = Json { prettyPrint = true }.encodeToString(JsonObject.serializer(), root.jsonObject)
        assertEquals(root, Json.parseToJsonElement(CompactJson.render(root)))
        assertTrue("kompakt ${text.length} gegenüber ${pretty.length}", text.length < pretty.length * 0.6)
        assertTrue(text.lines().all { it.length <= 400 })
        // Periode ohne Ende darf den Export nicht aus dem Tritt bringen
        assertTrue(data.periods.any { p: PeriodRecord -> p.end == null })
    }
}
