package de.fembiond.app.domain

import java.time.LocalDate

/** Aus einem frei eingegebenen Namen erkannter Wirkstoff und Präparat. */
data class MedName(
    /** Wirkstoff, z. B. „Progesteron“ – null, wenn der Name unbekannt ist. */
    val substance: String?,
    /** Präparat, z. B. „Famenita“ – null, wenn nur der Wirkstoff genannt wurde. */
    val brand: String?,
    /** Aufgeräumter Name wie eingegeben (ohne Dosis, Sonderzeichen und doppelte Leerzeichen). */
    val cleaned: String,
    /** Dosis, die im Namen stand (z. B. „Utrogest 200 mg“). */
    val doseInName: String?,
) {
    /** Anzeigename: Wirkstoff mit Präparat in Klammern. */
    val label: String
        get() = when {
            substance != null && brand != null -> "$substance ($brand)"
            substance != null -> substance
            else -> cleaned
        }

    /** Schlüssel zum Zusammenfassen: gleicher Wirkstoff = gleiche Behandlung, egal wie er geschrieben wurde. */
    val key: String
        get() = substance?.let { MedicationNames.squash(it) } ?: MedicationNames.squash(cleaned)
}

/** Zeitraum einer Behandlung; [end] null = läuft noch. */
data class MedSpan(val start: LocalDate, val end: LocalDate?) {
    fun contains(date: LocalDate): Boolean = !date.isBefore(start) && (end == null || !date.isAfter(end))
}

/**
 * Behandlungsphasen, die dieselbe Behandlung meinen (gleicher Wirkstoff, gleiche Form) – unabhängig davon,
 * ob sie als „Progesteron“, „Famenita“ oder „Progesteron – Famenita“ eingetragen wurden.
 */
data class MedicationGroup(
    val key: String,
    /** Kurzname für Auswahlchips, z. B. „Progesteron (Famenita)“. */
    val shortLabel: String,
    /** Name mit Schema bzw. Dosis für die Auswertung. */
    val label: String,
    val phases: List<MedicationPhase>,
    val spans: List<MedSpan>,
    /** Unterteilung einer Behandlung nach Dosis. */
    val isDoseDetail: Boolean = false,
) {
    val start: LocalDate get() = spans.first().start
    val end: LocalDate? get() = spans.last().end
    fun activeOn(date: LocalDate): Boolean = spans.any { it.contains(date) }
}

/**
 * Erkennt Wirkstoffe und Präparate in frei eingegebenen Medikamentennamen, räumt Schreibweisen auf
 * und fasst Behandlungsphasen zusammen. Läuft vollständig lokal.
 */
object MedicationNames {

    private class Substance(val label: String, val aliases: List<String>, val brands: List<String> = emptyList())

    private val SUBSTANCES = listOf(
        Substance(
            "Progesteron",
            listOf("progesteron", "progesterone", "gelbkörperhormon", "mikronisiertes progesteron", "bioidentisches progesteron"),
            listOf("Famenita", "Utrogest", "Utrogestan", "Progestan", "Prometrium", "Lutinus", "Cyclogest", "Crinone"),
        ),
        Substance("Dydrogesteron", listOf("dydrogesteron"), listOf("Duphaston")),
        Substance(
            "Estradiol",
            listOf("estradiol", "östradiol", "oestradiol", "östrogen", "oestrogen", "estrogen"),
            listOf("Gynokadin", "Estreva", "Lenzetto", "Estradot", "Estramon", "Estrifam", "Oestrogel", "Sisare", "Dermestril", "Fem7", "Estrabeta"),
        ),
        Substance("Estriol", listOf("estriol", "östriol", "oestriol"), listOf("Ovestin", "Oekolp")),
        Substance("Levonorgestrel", listOf("levonorgestrel", "hormonspirale"), listOf("Mirena", "Kyleena", "Jaydess")),
        Substance("Dienogest", listOf("dienogest"), listOf("Visanne")),
        Substance("Chlormadinon", listOf("chlormadinon", "chlormadinonacetat")),
        Substance("Mönchspfeffer", listOf("mönchspfeffer", "agnus castus", "vitex"), listOf("Agnucaston", "Femicur")),
        Substance("Traubensilberkerze", listOf("traubensilberkerze", "cimicifuga"), listOf("Remifemin", "Klimadynon")),
        Substance("Johanniskraut", listOf("johanniskraut"), listOf("Laif", "Jarsin")),
        Substance("Lavendelöl", listOf("lavendelöl", "lavendel"), listOf("Lasea")),
        Substance("Baldrian", listOf("baldrian")),
        Substance("Melatonin", listOf("melatonin")),
        Substance("Magnesium", listOf("magnesium", "magnesiumcitrat")),
        Substance("Vitamin D", listOf("vitamin d", "vitamin d3", "colecalciferol", "cholecalciferol"), listOf("Vigantol", "Vigantoletten", "Dekristol")),
        Substance("Eisen", listOf("eisen", "eisentabletten", "eisenpräparat"), listOf("Ferro sanol", "Floradix")),
        Substance("L-Thyroxin", listOf("l thyroxin", "thyroxin", "levothyroxin"), listOf("Euthyrox")),
        Substance("Sertralin", listOf("sertralin"), listOf("Zoloft")),
        Substance("Escitalopram", listOf("escitalopram"), listOf("Cipralex")),
        Substance("Citalopram", listOf("citalopram")),
        Substance("Venlafaxin", listOf("venlafaxin"), listOf("Trevilor")),
        Substance("Opipramol", listOf("opipramol"), listOf("Insidon")),
        Substance("Lorazepam", listOf("lorazepam"), listOf("Tavor")),
        Substance("Promethazin", listOf("promethazin"), listOf("Atosil")),
        Substance("Ibuprofen", listOf("ibuprofen"), listOf("Ibu")),
        Substance("Naproxen", listOf("naproxen"), listOf("Dolormin")),
    )

    private class Alias(val tokens: List<String>, val substance: Substance, val brand: String?)

    private val ALIASES: List<Alias> = SUBSTANCES.flatMap { s ->
        s.aliases.map { Alias(tokens(it), s, null) } + s.brands.map { Alias(tokens(it), s, it) }
    }.sortedByDescending { it.tokens.size }

    private val DOSE = Regex("""(\d+(?:[.,]\d+)?)\s*(mg|µg|mcg|g|ml|i\.?\s?e\.?|%)(?![\p{L}])""", RegexOption.IGNORE_CASE)
    private val BARE_NUMBER = Regex("""(?<![\p{L}\d.,])(\d{2,4})(?![\p{L}\d.,%])""")

    private fun tokens(s: String): List<String> = TermParser.tokenize(s).map(TermParser::fold)

    /** Nur Buchstaben und Ziffern, klein, ohne Umlaute – „Vitamin-D“, „vitamin d“ und „VitaminD“ werden gleich. */
    fun squash(s: String): String = tokens(s).joinToString("")

    /** Räumt einen eingegebenen Namen auf: Markenzeichen weg, Striche und Leerzeichen einheitlich. */
    fun clean(raw: String): String = raw
        .replace(Regex("[®™©]"), " ")
        .replace(Regex("[–—−]"), "-")
        .replace(Regex("\\s*[/|]\\s*"), " / ")
        .replace(Regex("\\s+-\\s*|\\s*-\\s+"), " – ")
        .replace(Regex("\\s+"), " ")
        .trim()
        .trim('-', '–', ',', ';', ':', '/', ' ')

    /** Vereinheitlicht eine Dosisangabe: „200mg“ → „200 mg“. */
    fun cleanDose(raw: String): String = raw
        .replace(Regex("\\s+"), " ")
        .replace(Regex("""(\d)\s*(mg|µg|mcg|ml|g)(?![\p{L}])""", RegexOption.IGNORE_CASE)) { m -> "${m.groupValues[1]} ${m.groupValues[2].lowercase()}" }
        .replace(Regex("""(\d)\s*i\.?\s?e\.?(?![\p{L}])""", RegexOption.IGNORE_CASE)) { m -> "${m.groupValues[1]} IE" }
        .trim().trim(',', ';')

    private fun doseKey(dose: String): String = cleanDose(dose).lowercase()

    fun parse(raw: String): MedName {
        val cleaned = clean(raw)
        val dose = DOSE.find(cleaned)?.value ?: BARE_NUMBER.find(cleaned)?.value
        val withoutDose = (dose?.let { clean(cleaned.replace(it, " ")) } ?: cleaned).ifBlank { cleaned }
        val words = tokens(withoutDose)

        var substance: Substance? = null
        var brand: String? = null
        fun take(a: Alias) {
            if (substance == null) substance = a.substance
            if (brand == null && a.brand != null && a.substance === substance) brand = a.brand
        }
        // Erst genaue Treffer (auch mehrere, z. B. „Progesteron Utrogest“), dann Tippfehler und Zusammensetzungen
        ALIASES.filter { containsSequence(words, it.tokens) }.sortedBy { it.brand != null }.forEach(::take)
        if (substance == null || brand == null) {
            ALIASES.filter { it.tokens.size == 1 && it.tokens[0].length >= 6 }
                .mapNotNull { a -> words.minOfOrNull { distance(it, a.tokens[0]) }?.let { a to it } }
                .filter { (a, d) -> d <= if (a.tokens[0].length > 8) 2 else 1 }
                .sortedWith(compareBy({ it.second }, { it.first.brand != null }))
                .forEach { take(it.first) }
        }
        return MedName(substance?.label, brand, withoutDose, dose?.let(::cleanDose))
    }

    private fun containsSequence(words: List<String>, seq: List<String>): Boolean {
        if (seq.isEmpty() || seq.size > words.size) return false
        return (0..words.size - seq.size).any { i -> seq.indices.all { words[i + it] == seq[it] } }
    }

    /** Abstand für Tippfehler; Zusammensetzungen wie „Utrogestkapseln“ zählen als Treffer. */
    private fun distance(word: String, alias: String): Int = when {
        word == alias -> 0
        word.length > alias.length && word.startsWith(alias) -> 1
        kotlin.math.abs(word.length - alias.length) > 2 -> 99
        else -> TermParser.damerauLevenshtein(word, alias)
    }

    /** Dosis der Phase: das Dosisfeld, sonst eine Angabe aus dem Namen. */
    fun dose(m: MedicationPhase): String = cleanDose(m.dose).ifBlank { parse(m.name).doseInName.orEmpty() }

    private fun scheduleKey(m: MedicationPhase) = "${m.schedule}:${m.cycleDayFrom}-${m.cycleDayTo}:${m.weekdays.sorted()}"
    private fun MedicationPhase.isValid() = end == null || !end.isBefore(start)

    /** Zwischen zwei Einnahmezyklen liegt eine Pause – sie gehört bei zyklischer Einnahme zur Behandlungszeit. */
    const val CYCLIC_PAUSE_DAYS = 35

    private fun spans(phases: List<MedicationPhase>): List<MedSpan> {
        val bridge = if (phases.all { it.schedule == ScheduleType.CYCLIC }) CYCLIC_PAUSE_DAYS else 1
        val out = mutableListOf<MedSpan>()
        for (p in phases.sortedBy { it.start }) {
            val last = out.lastOrNull()
            if (last != null && (last.end == null || daysBetween(last.end, p.start) <= bridge)) {
                val end = if (last.end == null || p.end == null) null else maxOf(last.end, p.end)
                out[out.size - 1] = MedSpan(last.start, end)
            } else out += MedSpan(p.start, p.end)
        }
        return out
    }

    /**
     * Fasst Phasen zu Behandlungen zusammen (gleicher Wirkstoff und gleiche Form). Gibt es innerhalb einer
     * Behandlung verschiedene Dosierungen, folgt je Dosis eine Unterteilung ([MedicationGroup.isDoseDetail]).
     */
    fun groups(medications: List<MedicationPhase>): List<MedicationGroup> {
        val valid = medications.filter { it.isValid() }
        val names = valid.associateWith { parse(it.name) }
        val byTreatment = valid.groupBy { names.getValue(it).key + "|" + it.form.trim().lowercase() }
        val baseLabels = byTreatment.mapValues { (_, list) ->
            val newest = list.maxBy { it.start }
            val substance = list.firstNotNullOfOrNull { names.getValue(it).substance }
            val brands = list.sortedByDescending { it.start }.mapNotNull { names.getValue(it).brand }.distinct()
            when {
                substance == null -> names.getValue(newest).cleaned
                brands.isEmpty() || brands == listOf(substance) -> substance
                else -> "$substance (${brands.joinToString("/")})"
            }
        }
        val out = mutableListOf<MedicationGroup>()
        byTreatment.entries.sortedBy { e -> e.value.minOf { it.start } }.forEach { (key, list) ->
            val base = baseLabels.getValue(key)
            // Form nur nennen, wenn derselbe Wirkstoff in mehreren Formen vorkommt
            val needsForm = baseLabels.count { it.value == base } > 1
            val short = if (needsForm) "$base · ${list.first().form}" else base
            val schedules = list.map { it.scheduleLabel() }.distinct()
            out += MedicationGroup(key, short, short + (schedules.singleOrNull()?.let { ", $it" } ?: ""), list, spans(list))
            val byDose = list.filter { dose(it).isNotBlank() }.groupBy { doseKey(dose(it)) }
            if (byDose.size >= 2) byDose.entries.sortedBy { e -> e.value.minOf { it.start } }.forEach { (doseKey, sub) ->
                val text = dose(sub.maxBy { it.start }).let { if (it.length > 32) it.take(30).trimEnd() + "…" else it }
                out += MedicationGroup("$key|$doseKey", "$short · $text", "$short · $text", sub, spans(sub), isDoseDetail = true)
            }
        }
        return out
    }

    /** Gleiche Behandlung: Wirkstoff, Form, Dosis und Schema stimmen überein (nur Name oder Notiz unterscheiden sich). */
    fun sameTreatment(a: MedicationPhase, b: MedicationPhase): Boolean {
        val da = doseKey(dose(a))
        val db = doseKey(dose(b))
        return parse(a.name).key == parse(b.name).key && a.form.trim().equals(b.form.trim(), ignoreCase = true) &&
            scheduleKey(a) == scheduleKey(b) && (da == db || da.isBlank() || db.isBlank())
    }

    /**
     * Doppelt angelegte Phasen: gleiche Behandlung und direkt aneinander anschließend oder überlappend –
     * typisch, wenn zum Umbenennen eine neue Phase angelegt wurde. Jede Liste lässt sich zu einer Phase zusammenführen.
     */
    fun duplicateClusters(medications: List<MedicationPhase>): List<List<MedicationPhase>> {
        val rest = medications.filter { it.isValid() }.sortedBy { it.start }.toMutableList()
        val out = mutableListOf<List<MedicationPhase>>()
        while (rest.isNotEmpty()) {
            val cluster = mutableListOf(rest.removeAt(0))
            var grown = true
            while (grown) {
                grown = false
                val iter = rest.iterator()
                while (iter.hasNext()) {
                    val p = iter.next()
                    if (cluster.any { c -> sameTreatment(c, p) && touches(c, p) }) { cluster += p; iter.remove(); grown = true }
                }
            }
            if (cluster.size > 1) out += cluster.sortedBy { it.start }
        }
        return out
    }

    private fun touches(a: MedicationPhase, b: MedicationPhase): Boolean {
        val (first, second) = if (a.start <= b.start) a to b else b to a
        return first.end == null || !second.start.isAfter(first.end.plusDays(1))
    }

    /** Ergebnis des Zusammenführens: jüngster Name, frühester Start, spätestes Ende. */
    fun merged(cluster: List<MedicationPhase>): MedicationPhase {
        val newest = cluster.maxBy { it.start }
        return newest.copy(
            name = clean(newest.name),
            dose = cleanDose(newest.dose).ifBlank { cluster.map { cleanDose(it.dose) }.lastOrNull { it.isNotBlank() }.orEmpty() },
            start = cluster.minOf { it.start },
            end = if (cluster.any { it.end == null }) null else cluster.maxOf { it.end!! },
            reviewDate = newest.reviewDate ?: cluster.mapNotNull { it.reviewDate }.maxOrNull(),
            note = cluster.map { it.note.trim() }.filter { it.isNotEmpty() }.distinct().joinToString(" · "),
        )
    }

    /** Phasen, die nie gelten (Ende vor dem Start) – entstehen durch Fehleingaben und können gelöscht werden. */
    fun invalid(medications: List<MedicationPhase>): List<MedicationPhase> = medications.filterNot { it.isValid() }

    /**
     * Vorlage für die nächste zyklische Phase (Abfrage an Zyklustag 14): übernimmt Name, Form, Dosis und Schema
     * der letzten zyklischen Phase, damit nicht jedes Mal ein anderer Name entsteht.
     */
    fun nextCyclicPhase(medications: List<MedicationPhase>, today: LocalDate): MedicationPhase {
        val last = medications.filter { it.schedule == ScheduleType.CYCLIC && 14 in (it.cycleDayFrom ?: 0)..(it.cycleDayTo ?: -1) }.maxByOrNull { it.start }
        return last?.copy(id = 0, name = clean(last.name), start = today, end = null, reviewDate = null)
            ?: MedicationPhase(
                name = "Progesteron", form = "oral", dose = "", schedule = ScheduleType.CYCLIC,
                cycleDayFrom = 14, cycleDayTo = 25, start = today, note = "12 Tage ab Zyklustag 14, danach Neubefund",
            )
    }
}
