package de.fembiond.app.domain

import java.time.LocalDate
import java.time.LocalDateTime

/** Uhrzeit und Dosis einer Einnahme: sinnvolle Vorgaben, Eingabe und Einteilung für die Auswertung. */
object IntakeTime {
    /** Bis zu dieser Stunde zählt ein Haken für gestern als „gestern Abend, nach Mitternacht eingenommen“. */
    const val LATE_UNTIL_HOUR = 5

    /**
     * Uhrzeit, die sich beim Abhaken aus dem Moment ergibt: heute = jetzt; gestern kurz nach Mitternacht = nach Mitternacht.
     * Beim Nachtragen für frühere Tage ist die Uhrzeit unbekannt.
     */
    fun defaultMinute(date: LocalDate, now: LocalDateTime): Int? {
        val minute = now.hour * 60 + now.minute
        return when {
            date == now.toLocalDate() -> minute
            date == now.toLocalDate().minusDays(1) && now.hour < LATE_UNTIL_HOUR -> 1440 + minute
            else -> null
        }
    }

    /** Liest „22:15“, „22.15“, „2215“, „22 Uhr“ oder „22“ als Minuten ab Mitternacht. */
    fun parse(text: String): Int? {
        val t = text.trim().lowercase().removeSuffix("uhr").trim()
        val m = Regex("""^(\d{1,2})(?:[:.,h ]\s?(\d{1,2}))?$""").find(t) ?: Regex("""^(\d{2})(\d{2})$""").find(t) ?: return null
        val h = m.groupValues[1].toInt()
        val min = m.groupValues.getOrNull(2)?.takeIf { it.isNotBlank() }?.toInt() ?: 0
        return if (h in 0..23 && min in 0..59) h * 60 + min else null
    }

    fun format(minute: Int): String = "%02d:%02d".format((minute % 1440) / 60, minute % 60)

    /** Einnahmen in den frühen Morgenstunden gehören zum Vorabend: 00:30 → 1470. */
    fun withMidnight(minuteOfDay: Int): Int = if (minuteOfDay < LATE_UNTIL_HOUR * 60) 1440 + minuteOfDay else minuteOfDay

    private val DOSE = Regex("""\d+(?:[.,]\d+)?\s?(?:mg|µg|mcg|ml|g|IE|Hub|Hübe|Tropfen|Kapseln?|Tabletten?)(?![\p{L}])""", RegexOption.IGNORE_CASE)

    /** Dosisangaben aus dem Freitext einer Phase („200 mg, ab Zyklustag 22 auf 100 mg reduziert“ → 200 mg, 100 mg). */
    fun doseOptions(phaseDose: String): List<String> =
        DOSE.findAll(phaseDose).map { MedicationNames.cleanDose(it.value) }.distinct().toList()

    /** Dosis, die an einem Tag gilt: die für den Tag notierte, sonst die erste Angabe der Phase. */
    fun effectiveDose(phase: MedicationPhase, info: IntakeInfo?): String =
        info?.dose?.takeIf { it.isNotBlank() } ?: doseOptions(MedicationNames.dose(phase)).firstOrNull() ?: MedicationNames.dose(phase)

    enum class Slot(val label: String) {
        EARLY("vor 21 Uhr"), EVENING("21–23 Uhr"), LATE("23–24 Uhr"), AFTER_MIDNIGHT("nach Mitternacht");

        companion object {
            fun of(minute: Int): Slot = when {
                minute >= 1440 -> AFTER_MIDNIGHT
                minute >= 23 * 60 -> LATE
                minute >= 21 * 60 -> EVENING
                else -> EARLY
            }
        }
    }
}

/** Eine abgehakte Einnahme mit dem, was über sie bekannt ist. */
data class IntakeRecord(val date: LocalDate, val phase: MedicationPhase, val info: IntakeInfo = IntakeInfo())

/** Unruhe am Tag nach der Einnahme, für eine Gruppe von Einnahmen (z. B. „nach Mitternacht“ oder „200 mg“). */
data class IntakeEffectRow(val label: String, val intakes: Int, val nextDayUnrest: Int, val meanMaxLevel: Double?) {
    val share: Double get() = if (intakes == 0) 0.0 else nextDayUnrest.toDouble() / intakes
}

data class IntakeEffects(
    val byTime: List<IntakeEffectRow> = emptyList(),
    val byDose: List<IntakeEffectRow> = emptyList(),
    /** Abgehakte Einnahmen mit auswertbarem Folgetag. */
    val total: Int = 0,
    val withTime: Int = 0,
) {
    val isEmpty: Boolean get() = byTime.isEmpty() && byDose.isEmpty()
}

/**
 * Hängt die Unruhe am Folgetag mit Uhrzeit oder Dosis der Einnahme zusammen?
 * Gezählt wird je Einnahme, ob am Tag danach Unruhe erfasst wurde. Ein Hinweis, kein Beleg – andere Einflüsse
 * (Zyklustag, Schlaf, Termine) sind nicht herausgerechnet.
 */
object IntakeEffectsAnalysis {
    /** Ab so vielen Einnahmen je Gruppe wird ein Unterschied als Erkenntnis genannt. */
    const val MIN_PER_GROUP = 4

    fun analyze(intakes: List<IntakeRecord>, episodes: List<Episode>, from: LocalDate, to: LocalDate): IntakeEffects {
        val levelByDay = episodes.groupBy { it.date }.mapValues { (_, l) -> l.maxOf { it.level } }
        // je Tag eine Einnahme (bei mehreren Mitteln die mit Uhrzeit); Ergänzungsmittel bleiben außen vor
        val perDay = intakes.filter { !it.phase.supplement && !it.date.isBefore(from) && !it.date.isAfter(to) }
            .groupBy { it.date }.map { (_, l) -> l.maxBy { if (it.info.minute != null) 1 else 0 } }
            // der Folgetag muss schon vorbei sein – oder es ist dort bereits Unruhe erfasst
            .filter { it.date.plusDays(1).isBefore(to) || levelByDay.containsKey(it.date.plusDays(1)) }
        if (perDay.isEmpty()) return IntakeEffects()

        fun row(label: String, list: List<IntakeRecord>): IntakeEffectRow {
            val levels = list.mapNotNull { levelByDay[it.date.plusDays(1)] }
            return IntakeEffectRow(label, list.size, levels.size, levels.takeIf { it.isNotEmpty() }?.average())
        }

        val timed = perDay.filter { it.info.minute != null }
        val byTime = IntakeTime.Slot.entries.mapNotNull { slot ->
            timed.filter { IntakeTime.Slot.of(it.info.minute!!) == slot }.takeIf { it.isNotEmpty() }?.let { row(slot.label, it) }
        }.takeIf { it.size >= 2 }.orEmpty()

        val byDose = perDay.groupBy { IntakeTime.effectiveDose(it.phase, it.info) }.filterKeys { it.isNotBlank() }
            .map { (dose, list) -> row(dose, list) }.sortedByDescending { it.intakes }.takeIf { it.size >= 2 }.orEmpty()

        return IntakeEffects(byTime, byDose, perDay.size, timed.size)
    }

    /** Deutlichster Unterschied zwischen zwei ausreichend belegten Gruppen, als Satz. */
    fun insight(e: IntakeEffects): String? {
        fun best(rows: List<IntakeEffectRow>, what: String): Pair<Double, String>? {
            val ok = rows.filter { it.intakes >= MIN_PER_GROUP }
            if (ok.size < 2) return null
            val hi = ok.maxBy { it.share }
            val lo = ok.minBy { it.share }
            val diff = hi.share - lo.share
            if (diff < 0.25) return null
            return diff to "Nach Einnahme $what „${hi.label}“ folgte an ${hi.nextDayUnrest} von ${hi.intakes} Tagen Unruhe, bei „${lo.label}“ an ${lo.nextDayUnrest} von ${lo.intakes}. Das ist ein Hinweis fürs Arztgespräch, kein Beleg – Zyklustag und andere Einflüsse sind nicht herausgerechnet."
        }
        return listOfNotNull(best(e.byTime, "zur Uhrzeit"), best(e.byDose, "mit Dosis")).maxByOrNull { it.first }?.second
    }
}
