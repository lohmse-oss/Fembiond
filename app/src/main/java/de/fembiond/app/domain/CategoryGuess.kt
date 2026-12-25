package de.fembiond.app.domain

/**
 * Schlägt für einen neuen Begriff die passende Kategorie vor, damit z. B. „diffuse Gliederschmerzen“
 * nicht unter Psyche landet, nur weil dieser Reiter gerade offen war. Reine Wortteil-Suche, läuft lokal.
 */
object CategoryGuess {
    private val BODY = listOf(
        "schmerz", "weh", "krampf", "ubel", "schwindel", "schweiss", "schwitz", "hitze", "wallung", "kalte", "frier", "frost", "schauer", "juck", "brenn", "taub",
        "kribbel", "stech", "zieh", "blut", "schmier", "haut", "haar", "bauch", "magen", "darm", "kopf", "rucken", "nacken", "schulter", "brust", "bein",
        "gelenk", "muskel", "glieder", "herz", "puls", "atem", "luft", "husten", "schnupfen", "fieber", "schlaf", "wach", "mude", "erschopf", "schlapp", "durst",
        "hunger", "appetit", "gewicht", "wasser", "odem", "schwell", "geschwoll", "blase", "harn", "stuhl", "verdau", "durchfall", "verstopf", "blah", "migrane",
        "zitter", "verspann", "steif", "trocken", "auge", "ohren", "ohrger", "tinnitus", "zahn", "hals", "nase", "infekt", "erkalt", "allergi", "ausschlag", "akne", "pickel",
        "libido", "scheide", "vaginal", "ausfluss", "eisprung", "ovulation", "unterleib", "becken", "sodbrenn", "erbrech", "kreislauf", "ohnmacht", "hand", "fuss",
        "finger", "zeh", "knie", "hufte", "sehstor", "geruch", "geschmack", "heiser", "regel", "periode", "pms",
    )
    private val MIND = listOf(
        "angst", "angstlich", "panik", "sorge", "grubel", "gedanken", "traurig", "weinen", "geweint", "weinerlich", "gereizt", "reizbar", "wut", "wutend", "arger",
        "nervos", "unruh", "stimmung", "depress", "niedergeschlagen", "leer", "hoffnungs", "einsam", "uberfordert", "konzentr", "vergess", "nebel", "antrieb",
        "motivation", "lustlos", "freud", "glucklich", "zufrieden", "entspannt", "gelassen", "ausgeglichen", "sensib", "dunnhautig", "launisch", "aggress",
        "zweifel", "scham", "schuld", "verzweifel", "mutlos", "euphor", "aufgedreht", "fahrig", "zerstreut", "emotional", "gefuhl", "panisch", "bedruckt",
        "ungeduld", "genervt", "frustr", "selbstwert", "unsicher", "abgeschlagen im kopf", "kopfkino",
    )
    private val LIFE = listOf(
        "arbeit", "job", "buro", "termin", "besuch", "streit", "konflikt", "familie", "kind", "partner", "sport", "training", "alkohol", "kaffee", "koffein",
        "reise", "urlaub", "feier", "party", "essen", "zucker", "umzug", "prufung", "schule", "kita", "haushalt", "pflege", "meeting", "uberstunden", "schicht",
        "sauna", "yoga", "meditation", "spazier", "laufen", "joggen", "wetter", "freunde", "date", "konzert", "fahrt", "flug", "deadline", "prasentation",
        "nachtdienst", "ausgehen", "restaurant", "kino",
    )
    private val MEDICATION = listOf("einnahme", "dosis", "nebenwirkung", "vertragen", "tablette", "kapsel", "medikament", "abgesetzt", "vergessen zu nehmen")

    /** Vorgeschlagene Kategorie und der Wortteil, der den Ausschlag gab – oder null, wenn nichts passt. */
    fun guess(text: String, allowed: Collection<Category> = Category.entries.filter { it.isDaily }): Pair<Category, String>? {
        val t = TermParser.fold(text)
        if (t.length < 3) return null
        fun hits(words: List<String>) = words.filter { t.contains(it) }
        val scored = listOf(Category.BODY to hits(BODY), Category.MIND to hits(MIND), Category.LIFE to hits(LIFE), Category.MEDICATION_EFFECT to hits(MEDICATION))
            .filter { it.first in allowed && it.second.isNotEmpty() }
            .map { Triple(it.first, it.second.sumOf { w -> w.length }, it.second.maxBy { w -> w.length }) }
            .sortedByDescending { it.second }
        val best = scored.firstOrNull() ?: return null
        // Gleichstand: lieber nichts vorschlagen
        if (scored.size > 1 && scored[1].second == best.second) return null
        return best.first to best.third
    }
}
