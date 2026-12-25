package de.fembiond.app.domain

import java.time.LocalDate

/**
 * Ein Tag im Einnahmeplan einer Behandlung.
 * [phase] ist die Phase, unter der eine Einnahme an diesem Tag gespeichert wird: die laut Schema fällige –
 * oder bei „bei Bedarf“ die laufende Phase. Null = an diesem Tag ist nichts vorgesehen.
 * [takenPhaseIds]: Phasen der Behandlung, bei denen der Tag abgehakt ist – beim Entfernen des Hakens werden alle gelöst.
 */
data class IntakeDay(
    val date: LocalDate,
    val label: String,
    val phase: MedicationPhase?,
    val takenPhaseIds: List<Long>,
    /** Laut Schema fällig. Bei „bei Bedarf“ nie – dort lässt sich jeder Tag frei abhaken. */
    val due: Boolean = phase != null,
    /** Uhrzeit und abweichende Dosis, soweit notiert. */
    val info: IntakeInfo? = null,
) {
    val taken: Boolean get() = takenPhaseIds.isNotEmpty()
    /** Lässt sich an diesem Tag etwas abhaken? */
    val loggable: Boolean get() = phase != null || taken
}

/** Die letzten Tage einer Behandlung – für das schnelle Abhaken und Nachtragen auf dem Startbildschirm. */
data class IntakeOverview(val group: MedicationGroup, val current: MedicationPhase, val days: List<IntakeDay>) {
    val today: IntakeDay get() = days.last()
    /** Vergangene Tage mit vorgesehener, aber nicht abgehakter Einnahme. */
    val open: List<IntakeDay> get() = days.dropLast(1).filter { it.due && !it.taken }
}

/**
 * Einnahmen je Behandlung statt je Phase: Wird eine Behandlung unter anderem Namen oder mit neuer Dosis fortgeführt,
 * bleibt das Nachtragen für frühere Tage trotzdem an einer Stelle möglich.
 */
object IntakePlan {
    const val DAYS = 7

    private fun day(
        group: MedicationGroup, summary: CycleSummary, intakes: Set<Pair<Long, LocalDate>>, date: LocalDate,
        info: Map<Pair<Long, LocalDate>, IntakeInfo>,
    ): IntakeDay {
        val due = group.phases.filter { CycleEngine.intakeDue(it, summary, date) }.maxByOrNull { it.start }
        val asNeeded = group.phases.filter { it.schedule == ScheduleType.AS_NEEDED && it.activeOn(date) }.maxByOrNull { it.start }
        val phase = due ?: asNeeded
        val takenIds = group.phases.map { it.id }.filter { (it to date) in intakes }
        return IntakeDay(date, phase?.displayName() ?: group.shortLabel, phase, takenIds, due != null, takenIds.firstNotNullOfOrNull { info[it to date] })
    }

    private fun treatments(medications: List<MedicationPhase>) = MedicationNames.groups(medications).filter { !it.isDoseDetail }

    /** Vorgesehene Einnahmen an einem Datum – eine Zeile je Behandlung. */
    fun dueOn(
        medications: List<MedicationPhase>, summary: CycleSummary, intakes: Set<Pair<Long, LocalDate>>, date: LocalDate,
        info: Map<Pair<Long, LocalDate>, IntakeInfo> = emptyMap(),
    ): List<IntakeDay> = treatments(medications).map { day(it, summary, intakes, date, info) }.filter { it.loggable }

    /** Übersicht der letzten [days] Tage für jede Behandlung, die heute läuft oder in diesen Tagen eine Einnahme vorsah. */
    fun overviews(
        medications: List<MedicationPhase>,
        summary: CycleSummary,
        intakes: Set<Pair<Long, LocalDate>>,
        today: LocalDate,
        days: Int = DAYS,
        info: Map<Pair<Long, LocalDate>, IntakeInfo> = emptyMap(),
    ): List<IntakeOverview> = treatments(medications).mapNotNull { g ->
        val list = (days - 1 downTo 0).map { day(g, summary, intakes, today.minusDays(it.toLong()), info) }
        val active = g.phases.filter { it.activeOn(today) }.maxByOrNull { it.start }
        if (active == null && list.none { it.due }) return@mapNotNull null
        IntakeOverview(g, active ?: list.last { it.due }.phase!!, list)
    }.sortedBy { it.current.supplement }   // Medikamente vor Ergänzungsmitteln

    /** Laut Schema fällige, aber nicht abgehakte Einnahmen eines Tages – für die Erinnerung. */
    fun openOn(medications: List<MedicationPhase>, summary: CycleSummary, intakes: Set<Pair<Long, LocalDate>>, date: LocalDate): List<IntakeDay> =
        dueOn(medications, summary, intakes, date).filter { it.due && !it.taken }

    /** Alle abgehakten Einnahmen mit ihrer Phase – Grundlage für Auswertung und Export. */
    fun records(medications: List<MedicationPhase>, intakes: Set<Pair<Long, LocalDate>>, info: Map<Pair<Long, LocalDate>, IntakeInfo>): List<IntakeRecord> {
        val byId = medications.associateBy { it.id }
        return intakes.mapNotNull { (id, date) -> byId[id]?.let { IntakeRecord(date, it, info[id to date] ?: IntakeInfo()) } }.sortedBy { it.date }
    }
}
