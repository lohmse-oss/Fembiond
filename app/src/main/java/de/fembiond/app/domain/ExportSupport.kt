package de.fembiond.app.domain

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import java.time.LocalDate
import kotlin.math.roundToInt

/**
 * Schreibt JSON gut lesbar, aber platzsparend: kurze Objekte und Listen stehen in einer Zeile.
 * Ein Export mit einem Begriff pro Zeile wird sonst so lang, dass Chat-Fenster ihn abschneiden.
 */
object CompactJson {
    fun render(element: JsonElement, width: Int = 220): String = StringBuilder().also { write(element, it, 0, width) }.toString()

    private fun write(e: JsonElement, sb: StringBuilder, depth: Int, width: Int) {
        val flat = e.toString()
        val empty = (e is JsonObject && e.isEmpty()) || (e is JsonArray && e.isEmpty())
        if (e is JsonPrimitive || empty || depth * 2 + flat.length <= width) { sb.append(flat); return }
        val pad = "  ".repeat(depth + 1)
        when (e) {
            is JsonObject -> {
                sb.append("{\n")
                val last = e.size - 1
                e.entries.forEachIndexed { i, (k, v) ->
                    sb.append(pad).append(JsonPrimitive(k).toString()).append(": ")
                    write(v, sb, depth + 1, width)
                    if (i < last) sb.append(',')
                    sb.append('\n')
                }
                sb.append("  ".repeat(depth)).append('}')
            }
            is JsonArray -> {
                sb.append("[\n")
                val last = e.size - 1
                e.forEachIndexed { i, v ->
                    sb.append(pad)
                    write(v, sb, depth + 1, width)
                    if (i < last) sb.append(',')
                    sb.append('\n')
                }
                sb.append("  ".repeat(depth)).append(']')
            }
            else -> sb.append(flat)
        }
    }
}

/**
 * Was ein Export enthält – und was wegen des gewählten Zeitraums nicht. Steht am Anfang jedes Exports,
 * damit sich prüfen lässt, ob alles angekommen ist („letzter Eintrag am …“, Anzahl der Tage).
 */
data class ExportCoverage(
    val from: LocalDate,
    val to: LocalDate,
    /** Tage mit Tageseinträgen im Zeitraum / insgesamt. */
    val entryDays: Int,
    val entryDaysTotal: Int,
    val episodes: Int,
    val episodesTotal: Int,
    val periods: Int,
    val periodsTotal: Int,
    val intakeDays: Int,
    val intakeDaysTotal: Int,
    /** Tage mit irgendeinem Eintrag (Tageseintrag oder Unruhe) im Zeitraum. */
    val recordedDays: Int,
    val firstRecord: LocalDate?,
    val lastEntry: LocalDate?,
    val lastEpisode: LocalDate?,
    val lastIntake: LocalDate?,
    val lastPeriodStart: LocalDate?,
    /** Die letzten 7 Tage des Zeitraums: Datum → was erfasst wurde (leer = nichts erfasst). */
    val lastWeek: List<Pair<LocalDate, List<String>>>,
) {
    /** Einträge, die außerhalb des Zeitraums liegen und deshalb fehlen. */
    val outsideRange: Int get() = (entryDaysTotal - entryDays) + (episodesTotal - episodes)
    val complete: Boolean get() = outsideRange == 0 && periods == periodsTotal

    /** Kurzfassung in einem Satz, z. B. für die Export-Seite und den Kopf des Exports. */
    fun summary(): String = listOf(
        "$entryDays ${if (entryDays == 1) "Tag" else "Tage"} mit Tageseinträgen",
        "$episodes Unruhe-${if (episodes == 1) "Episode" else "Episoden"}",
        "$periods ${if (periods == 1) "Periode" else "Perioden"}",
        "$intakeDays abgehakte ${if (intakeDays == 1) "Einnahme" else "Einnahmen"}",
    ).joinToString(", ")

    fun toJson(): JsonObject = buildJsonObject {
        put("range_from", from.toString()); put("range_to", to.toString())
        put("days_with_any_record", recordedDays)
        put("days_with_daily_entry", entryDays); put("days_with_daily_entry_all_time", entryDaysTotal)
        put("unrest_episodes", episodes); put("unrest_episodes_all_time", episodesTotal)
        put("periods", periods); put("periods_all_time", periodsTotal)
        put("intake_days", intakeDays); put("intake_days_all_time", intakeDaysTotal)
        put("first_record", firstRecord?.toString()?.let(::JsonPrimitive) ?: JsonNull)
        put("last_daily_entry", lastEntry?.toString()?.let(::JsonPrimitive) ?: JsonNull)
        put("last_unrest_episode", lastEpisode?.toString()?.let(::JsonPrimitive) ?: JsonNull)
        put("last_intake", lastIntake?.toString()?.let(::JsonPrimitive) ?: JsonNull)
        put("last_period_start", lastPeriodStart?.toString()?.let(::JsonPrimitive) ?: JsonNull)
        put("records_outside_range_not_included", outsideRange)
        putJsonArray("last_7_days") {
            lastWeek.forEach { (d, what) ->
                add(buildJsonObject { put("date", d.toString()); put("recorded", JsonArray(what.map(::JsonPrimitive))) })
            }
        }
        put("note", "Ein Tag mit leerem `recorded` wurde nicht erfasst – das ist keine Lücke im Export. Die Datei endet mit `end_of_export`.")
    }

    companion object {
        fun of(
            occurrences: List<TermOccurrence>,
            episodes: List<Episode>,
            periodStarts: List<LocalDate>,
            intakes: Collection<LocalDate>,
            from: LocalDate,
            to: LocalDate,
        ): ExportCoverage {
            fun inRange(d: LocalDate) = !d.isBefore(from) && !d.isAfter(to)
            val entryDays = occurrences.map { it.date }.toSet()
            val episodeDays = episodes.groupBy { it.date }
            val intakeDays = intakes.toSet()
            val week = (6 downTo 0).map { to.minusDays(it.toLong()) }.map { d ->
                d to listOfNotNull(
                    "Tageseintrag".takeIf { d in entryDays },
                    episodeDays[d]?.let { "Unruhe (Stufe ${it.maxOf { e -> e.level }})" },
                    "Einnahme".takeIf { d in intakeDays },
                    "Periodenbeginn".takeIf { d in periodStarts },
                )
            }
            return ExportCoverage(
                from = from, to = to,
                entryDays = entryDays.count(::inRange), entryDaysTotal = entryDays.size,
                episodes = episodes.count { inRange(it.date) }, episodesTotal = episodes.size,
                periods = periodStarts.count(::inRange), periodsTotal = periodStarts.size,
                intakeDays = intakeDays.count(::inRange), intakeDaysTotal = intakeDays.size,
                recordedDays = (entryDays + episodeDays.keys).count(::inRange),
                firstRecord = (entryDays + episodeDays.keys + periodStarts).minOrNull(),
                lastEntry = entryDays.maxOrNull(),
                lastEpisode = episodeDays.keys.maxOrNull(),
                lastIntake = intakeDays.maxOrNull(),
                lastPeriodStart = periodStarts.maxOrNull(),
                lastWeek = week,
            )
        }
    }
}

/** Bausteine, die beide Exporte (KI-Agent und Prüfdatei) gleich schreiben. */
object ExportJson {
    fun r1(v: Double) = (v * 10).roundToInt() / 10.0
    fun r2(v: Double) = (v * 100).roundToInt() / 100.0
    private fun JsonObjectBuilder.num(key: String, v: Double?) { if (v == null) put(key, JsonNull) else put(key, r1(v)) }

    fun medications(
        medications: List<MedicationPhase>, intakes: Set<Pair<Long, LocalDate>>, includeNotes: Boolean, inRange: (LocalDate) -> Boolean = { true },
        info: Map<Pair<Long, LocalDate>, IntakeInfo> = emptyMap(),
    ): JsonArray =
        JsonArray(medications.sortedBy { it.start }.map { m ->
            val name = MedicationNames.parse(m.name)
            buildJsonObject {
                put("id", m.id); put("name", m.name)
                put("substance", name.substance?.let(::JsonPrimitive) ?: JsonNull)
                name.brand?.let { put("brand", it) }
                put("form", m.form); put("dose", m.dose); put("schedule", m.schedule.name)
                m.cycleDayFrom?.let { put("cycle_day_from", it) }; m.cycleDayTo?.let { put("cycle_day_to", it) }
                if (m.weekdays.isNotEmpty()) put("weekdays", JsonArray(m.weekdays.sorted().map { JsonPrimitive(it.name) }))
                put("is_supplement", m.supplement)
                put("start", m.start.toString())
                put("end", m.end?.toString()?.let(::JsonPrimitive) ?: JsonNull)
                put("ongoing", m.end == null)
                m.reviewDate?.let { put("review_date", it.toString()) }
                if (includeNotes && m.note.isNotBlank()) put("note", m.note)
                put("intake_days_checked", JsonArray(intakes.filter { it.first == m.id && inRange(it.second) }.map { it.second }.sorted().map { JsonPrimitive(it.toString()) }))
                // nur Einnahmen, zu denen Uhrzeit oder abweichende Dosis notiert ist
                val detailed = info.filterKeys { it.first == m.id && inRange(it.second) }.toSortedMap(compareBy { it.second })
                if (detailed.isNotEmpty()) put("intake_details", JsonArray(detailed.map { (k, i) ->
                    buildJsonObject {
                        put("date", k.second.toString())
                        i.minute?.let { put("time", IntakeTime.format(it)); put("after_midnight", it >= 1440) }
                        i.dose?.let { put("dose", it) }
                    }
                }))
            }
        })

    fun daytime(d: UnrestDaytime): JsonObject = buildJsonObject {
        put("episodes_with_known_time", d.known); put("episodes_time_unknown", d.unknown)
        put("parts", JsonArray(d.parts.map { p ->
            buildJsonObject {
                put("part", p.part.name); put("hours", p.part.range); put("episodes", p.count); put("panic_attacks", p.panic)
                put("mean_level", p.meanLevel?.let { JsonPrimitive(Math.round(it * 10) / 10.0) } ?: JsonNull)
            }
        }))
        put("peak", d.peak?.let { JsonPrimitive(it.part.name) } ?: JsonNull)
    }

    fun intakeEffects(e: IntakeEffects): JsonObject = buildJsonObject {
        fun rows(l: List<IntakeEffectRow>) = JsonArray(l.map { r ->
            buildJsonObject {
                put("group", r.label); put("intakes", r.intakes); put("next_day_with_unrest", r.nextDayUnrest)
                put("mean_max_level_next_day", r.meanMaxLevel?.let { JsonPrimitive(Math.round(it * 10) / 10.0) } ?: JsonNull)
            }
        })
        put("intakes_evaluated", e.total); put("intakes_with_time", e.withTime)
        put("by_time", rows(e.byTime)); put("by_dose", rows(e.byDose))
        put("note", "Je Einnahme: Unruhe am Folgetag ja/nein. Nicht um Zyklustag oder andere Einflüsse bereinigt; unter 4 Einnahmen je Gruppe nicht aussagekräftig.")
    }

    fun completeRanges(ranges: List<CompleteRange>): JsonArray = JsonArray(ranges.sortedBy { it.start }.map { r ->
        buildJsonObject { put("start", r.start.toString()); put("end", r.end.toString()); put("days", r.days) }
    })

    /** Gleiche Behandlung zusammengefasst – so rechnet die Auswertung. */
    fun medicationGroups(medications: List<MedicationPhase>): JsonArray =
        JsonArray(MedicationNames.groups(medications).map { g ->
            buildJsonObject {
                put("label", g.label); put("is_dose_detail", g.isDoseDetail)
                put("phase_ids", JsonArray(g.phases.map { JsonPrimitive(it.id) }))
                put("spans", JsonArray(g.spans.map { sp -> buildJsonObject { put("start", sp.start.toString()); put("end", sp.end?.toString()?.let(::JsonPrimitive) ?: JsonNull) } }))
            }
        })

    fun comparison(compare: List<PeriodCompare>): JsonArray = JsonArray(compare.map { c ->
        buildJsonObject {
            put("group", c.label); put("is_baseline", c.baseline); put("is_dose_detail", c.detail)
            put("tracked_days", c.trackedDays); put("calm_days_tracked", c.calmDays); put("cycles_with_data", c.cyclesWithData)
            // false = fast nur unruhige Tage erfasst (z. B. nachgetragen): Häufigkeiten sind dann eine Untergrenze und nicht vergleichbar
            put("calm_days_also_tracked", c.dailyTracking)
            num("unrest_days_per_cycle", c.unrestDaysPerCycle)
            num("unrest_episodes_per_30_tracked_days", c.unrestPer30)
            num("mean_unrest_level", c.meanUnrestLevel)
            num("panic_per_30_tracked_days", c.panicPer30)
            num("mean_sleep_quality", c.meanSleep); num("mean_energy", c.meanEnergy)
            c.medianCycle?.let { put("median_cycle_days", it) }
            put("frequent_terms", JsonArray(c.topTerms.map { (t, share) -> buildJsonObject { put("term", t); put("share_of_tracked_days", r2(share)) } }))
        }
    })

    fun unrestPattern(p: UnrestPattern): JsonObject = buildJsonObject {
        put("method", "Je Zyklus gezählt: in wie vielen Zyklen mit Einträgen trat an einem Zyklustag Unruhe auf. Unabhängig davon, ob ruhige Tage erfasst wurden.")
        put("cycles_with_data", p.cyclesWithData)
        put("recurring_windows", JsonArray(p.windows.map { w ->
            buildJsonObject {
                put("cycle_day_from", w.fromDay); put("cycle_day_to", w.toDay); put("cycles_with_unrest", w.cycles); put("cycles_reaching_window", w.of)
                put("mean_max_level", r1(w.meanMaxLevel)); w.daysBeforePeriod?.let { put("median_days_before_next_period", it) }
            }
        }))
        p.premenstrual?.let { pre ->
            put("last_${UnrestPatterns.PRE_DAYS}_days_before_period", buildJsonObject {
                put("cycles_with_unrest", pre.cycles); put("cycles", pre.of); pre.meanMaxLevel?.let { put("mean_max_level", r1(it)) }
            })
        }
        put("cycles_with_unrest_by_cycle_day", JsonArray(p.perDay.map { JsonPrimitive(it.cycles) }))
    }

    fun weeklyTrends(trends: List<WeekTrend>): JsonArray = JsonArray(trends.map { w ->
        buildJsonObject {
            put("week", w.label); put("week_start", w.weekStart.toString()); put("tracked", w.tracked)
            w.unrestCount?.let { put("unrest_count", it) }; w.panicCount?.let { put("panic_count", it) }
            w.meanUnrestLevel?.let { put("mean_unrest_level", r1(it)) }
            w.meanSleep?.let { put("mean_sleep", r1(it)) }; w.meanEnergy?.let { put("mean_energy", r1(it)) }
            w.gad?.let { put("gad7", r1(it)) }
        }
    })

    fun pairs(list: List<PairStat>): JsonArray = JsonArray(list.map { p ->
        buildJsonObject { put("a", p.a); put("b", p.b); put("days", p.days.roundToInt()); put("lift", r1(p.lift)) }
    })
}
