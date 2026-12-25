package de.fembiond.app.domain

/** Tageszeiten für die Unruhe-Auswertung. Die Nacht reicht über Mitternacht (22–4 Uhr). */
enum class DayPart(val label: String, val range: String, val adverb: String, private val hours: IntRange, val representativeMinute: Int) {
    EARLY("Früher Morgen", "4–9 Uhr", "am frühen Morgen", 4..8, 6 * 60 + 30),
    MORNING("Vormittag", "9–12 Uhr", "am Vormittag", 9..11, 10 * 60 + 30),
    AFTERNOON("Nachmittag", "12–17 Uhr", "am Nachmittag", 12..16, 14 * 60 + 30),
    EVENING("Abend", "17–22 Uhr", "am Abend", 17..21, 19 * 60 + 30),
    NIGHT("Nacht", "22–4 Uhr", "in der Nacht", 22..27, 2 * 60);

    /** Kurzform für Auswahl-Chips. */
    val chip: String get() = when (this) { EARLY -> "früh"; MORNING -> "vormittags"; AFTERNOON -> "nachmittags"; EVENING -> "abends"; NIGHT -> "nachts" }

    companion object {
        fun of(hour: Int): DayPart = entries.first { hour in it.hours || hour + 24 in it.hours }
    }
}

data class DayPartStat(val part: DayPart, val count: Int, val meanLevel: Double?, val share: Double, val panic: Int = 0) {
    val short: String get() = when (part) { DayPart.EARLY -> "Früh"; DayPart.MORNING -> "Vorm."; DayPart.AFTERNOON -> "Nachm."; DayPart.EVENING -> "Abend"; DayPart.NIGHT -> "Nacht" }
}

data class UnrestDaytime(
    val parts: List<DayPartStat> = emptyList(),
    /** Episoden mit bekannter Uhrzeit oder Tageszeit. */
    val known: Int = 0,
    /** Nachgetragene Episoden ohne Angabe der Tageszeit. */
    val unknown: Int = 0,
    /** Tageszeit, auf die ein deutlicher Teil der Episoden fällt – oder null. */
    val peak: DayPartStat? = null,
)

/**
 * Zu welcher Tageszeit tritt Unruhe auf? Für einen früheren Tag nachgetragene Episoden ohne Tageszeit
 * stehen auf 12:00 Uhr und werden hier nicht mitgezählt.
 */
object UnrestDaytimes {
    /** Mindestzahl Episoden mit Uhrzeit, bevor eine Häufung genannt wird. */
    const val MIN_KNOWN = 8
    const val PEAK_SHARE = 0.4

    /** 12:00 Uhr ist der Platzhalter für „Tageszeit nicht angegeben“ beim Nachtragen. */
    fun timeKnown(e: Episode): Boolean = !(e.time.hour == 12 && e.time.minute == 0)

    fun analyze(episodes: List<Episode>): UnrestDaytime {
        val known = episodes.filter(::timeKnown)
        if (known.isEmpty()) return UnrestDaytime(unknown = episodes.size)
        val parts = DayPart.entries.map { p ->
            val l = known.filter { DayPart.of(it.time.hour) == p }
            DayPartStat(p, l.size, l.takeIf { it.isNotEmpty() }?.map { it.level }?.average(), l.size.toDouble() / known.size, l.count { it.isPanic })
        }
        val top = parts.maxBy { it.count }
        val peak = top.takeIf { known.size >= MIN_KNOWN && it.share >= PEAK_SHARE && parts.count { p -> p.count == it.count } == 1 }
        return UnrestDaytime(parts, known.size, episodes.size - known.size, peak)
    }
}
