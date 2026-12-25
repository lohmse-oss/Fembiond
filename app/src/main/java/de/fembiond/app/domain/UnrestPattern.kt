package de.fembiond.app.domain

import java.time.LocalDate
import kotlin.math.ceil

/** Unruhe an einem Zyklustag: in wie vielen Zyklen sie dort auftrat. */
data class CycleDayUnrest(val day: Int, val cycles: Int, val meanLevel: Double?)

/** Ein Abschnitt im Zyklus, in dem Unruhe in vielen Zyklen wiederkehrt. */
data class UnrestWindow(
    val fromDay: Int,
    val toDay: Int,
    /** Zyklen mit Unruhe in diesem Abschnitt. */
    val cycles: Int,
    /** Zyklen mit Einträgen, die diesen Abschnitt erreicht haben. */
    val of: Int,
    /** Mittlere höchste Stufe in diesem Abschnitt (nur Zyklen mit Unruhe). */
    val meanMaxLevel: Double,
    /** Typischer Abstand zur nächsten Periode in Tagen (Median), sofern bekannt. */
    val daysBeforePeriod: Int?,
) {
    val share: Double get() = if (of == 0) 0.0 else cycles.toDouble() / of
    /** Liegt der Abschnitt kurz vor der Periode? */
    val premenstrual: Boolean get() = daysBeforePeriod != null && daysBeforePeriod <= UnrestPatterns.PRE_DAYS + 1
    val dayLabel: String get() = if (fromDay == toDay) "Zyklustag $fromDay" else "Zyklustag $fromDay–$toDay"
}

/** Unruhe in den letzten Tagen vor der Periode – unabhängig von der Zykluslänge gezählt. */
data class PremenstrualUnrest(val cycles: Int, val of: Int, val meanMaxLevel: Double?) {
    val share: Double get() = if (of == 0) 0.0 else cycles.toDouble() / of
}

data class UnrestPattern(
    /** Zyklen im Zeitraum mit mindestens einem Eintrag. */
    val cyclesWithData: Int,
    val maxDay: Int,
    val perDay: List<CycleDayUnrest>,
    val windows: List<UnrestWindow>,
    val premenstrual: PremenstrualUnrest?,
) {
    val isEmpty: Boolean get() = perDay.all { it.cycles == 0 }
}

/**
 * Sucht wiederkehrende Unruhe-Abschnitte im Zyklus. Gezählt wird je Zyklus („in wie vielen Zyklen trat an
 * diesem Zyklustag Unruhe auf?“) statt je erfasstem Tag – so funktioniert die Auswertung auch dann,
 * wenn früher nur die Tage mit Unruhe nachgetragen wurden.
 */
object UnrestPatterns {
    /** Ab so vielen Zyklen mit Einträgen wird nach Abschnitten gesucht. */
    const val MIN_CYCLES = 3
    /** Breite des gleitenden Fensters in Tagen. */
    const val WINDOW = 3
    /** „Kurz vor der Periode“ = die letzten so vielen Tage davor. */
    const val PRE_DAYS = 4
    private const val MAX_DAY = 35
    /** Breiter als so viele Tage wird ein Abschnitt nicht; sonst zählt sein dichtester Kern. */
    const val MAX_WIDTH = 7
    private const val CORE_WIDTH = 5

    fun analyze(
        s: CycleSummary,
        episodes: List<Episode>,
        trackedDays: Set<LocalDate>,
        from: LocalDate,
        to: LocalDate,
        today: LocalDate = to,
    ): UnrestPattern {
        val inRange = episodes.filter { !it.date.isBefore(from) && !it.date.isAfter(to) }
        val tracked = trackedDays + inRange.map { it.date }

        class Observed(val cycle: Cycle, val reached: Int, val levels: Map<Int, Int>, val before: Map<Int, Int>)

        val observed = s.cycles.mapNotNull { c ->
            val last = c.nextStart?.minusDays(1) ?: today
            if (tracked.none { c.contains(it) && !it.isAfter(last) }) return@mapNotNull null
            val levels = HashMap<Int, Int>()
            val before = HashMap<Int, Int>()
            inRange.filter { c.contains(it.date) && !it.date.isAfter(last) }.forEach { e ->
                val day = daysBetween(c.start, e.date) + 1
                levels[day] = maxOf(levels[day] ?: 0, e.level)
                c.nextStart?.let { n -> before[day] = daysBetween(e.date, n) }
            }
            Observed(c, daysBetween(c.start, last) + 1, levels, before)
        }
        val maxDay = (observed.maxOfOrNull { it.reached } ?: 28).coerceIn(28, MAX_DAY)
        val perDay = (1..maxDay).map { d ->
            val hit = observed.mapNotNull { it.levels[d] }
            CycleDayUnrest(d, hit.size, hit.takeIf { it.isNotEmpty() }?.average())
        }
        if (observed.size < MIN_CYCLES) return UnrestPattern(observed.size, maxDay, perDay, emptyList(), premenstrual(s, observed.map { Triple(it.cycle, it.reached, it.levels) }))

        fun hits(fromDay: Int, toDay: Int) = observed.filter { o -> (fromDay..toDay).any { it in o.levels } }
        val need = maxOf(MIN_CYCLES, ceil(observed.size * 0.5).toInt())
        val starts = (1..maxDay - WINDOW + 1).filter { hits(it, it + WINDOW - 1).size >= need }
        val ranges = mutableListOf<IntRange>()
        for (st in starts) {
            val last = ranges.lastOrNull()
            if (last != null && st <= last.last) ranges[ranges.size - 1] = last.first..(st + WINDOW - 1)
            else ranges += st..(st + WINDOW - 1)
        }
        val windows = ranges.mapNotNull { r ->
            // Ränder abschneiden, an denen kaum ein Zyklus Unruhe hatte
            var a = r.first
            var b = r.last
            while (a < b && perDay[a - 1].cycles < 2) a++
            while (b > a && perDay[b - 1].cycles < 2) b--
            // Sehr breite Abschnitte sagen wenig aus („irgendwann in der ersten Zyklushälfte“) – auf den dichtesten Kern eingrenzen
            if (b - a + 1 > MAX_WIDTH) {
                val best = (a..b - CORE_WIDTH + 1).maxWith(compareBy<Int>({ hits(it, it + CORE_WIDTH - 1).size }, { st -> (st until st + CORE_WIDTH).sumOf { perDay[it - 1].cycles } }))
                a = best; b = best + CORE_WIDTH - 1
            }
            val h = hits(a, b)
            if (h.size < need) return@mapNotNull null
            val before = h.flatMap { o -> (a..b).mapNotNull { o.before[it] } }
            UnrestWindow(
                fromDay = a, toDay = b, cycles = h.size, of = observed.count { it.reached >= a },
                meanMaxLevel = h.map { o -> (a..b).mapNotNull { o.levels[it] }.max() }.average(),
                daysBeforePeriod = before.takeIf { it.isNotEmpty() }?.let { median(it).toInt() },
            )
        }.sortedWith(compareByDescending<UnrestWindow> { it.share }.thenByDescending { it.cycles })

        return UnrestPattern(observed.size, maxDay, perDay, windows, premenstrual(s, observed.map { Triple(it.cycle, it.reached, it.levels) }))
    }

    /** Letzte [PRE_DAYS] Tage vor der Periode; im laufenden Zyklus die Tage ab „übliche Länge − [PRE_DAYS] + 1“. */
    private fun premenstrual(s: CycleSummary, observed: List<Triple<Cycle, Int, Map<Int, Int>>>): PremenstrualUnrest? {
        val maxLevels = mutableListOf<Int>()
        var of = 0
        for ((cycle, reached, levels) in observed) {
            val length = cycle.length
            val fromDay = (length ?: s.baselineLength) - PRE_DAYS + 1
            val toDay = length ?: reached
            if (fromDay < 1 || (length == null && reached < fromDay)) continue
            of++
            (fromDay..toDay).mapNotNull { levels[it] }.maxOrNull()?.let { maxLevels += it }
        }
        if (of == 0) return null
        return PremenstrualUnrest(maxLevels.size, of, maxLevels.takeIf { it.isNotEmpty() }?.average())
    }
}
