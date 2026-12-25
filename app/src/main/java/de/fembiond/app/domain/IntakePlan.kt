package de.fembiond.app.domain

import java.time.LocalDate

/**
 * Ein Tag im Einnahmeplan einer Behandlung.
 * [phase] ist die Phase, für die an diesem Tag laut Schema eine Einnahme vorgesehen ist (sonst null).
 * [takenPhaseIds]: Phasen der Behandlung, bei denen der Tag abgehakt ist – beim Entfernen des Hakens werden alle gelöst.
 */
data class IntakeDay(
    val date: LocalDate,
    val label: String,
    val phase: MedicationPhase?,
    val takenPhaseIds: List<Long>,
) {
    val due: Boolean get() = phase != null
    val taken: Boolean get() = takenPhaseIds.isNotEmpty()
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

    private fun day(group: MedicationGroup, summary: CycleSummary, intakes: Set<Pair<Long, LocalDate>>, date: LocalDate): IntakeDay {
        val due = group.phases.filter { CycleEngine.intakeDue(it, summary, date) }.maxByOrNull { it.start }
        return IntakeDay(date, due?.displayName() ?: group.shortLabel, due, group.phases.map { it.id }.filter { (it to date) in intakes })
    }

    private fun treatments(medications: List<MedicationPhase>) = MedicationNames.groups(medications).filter { !it.isDoseDetail }

    /** Vorgesehene Einnahmen an einem Datum – eine Zeile je Behandlung. */
    fun dueOn(medications: List<MedicationPhase>, summary: CycleSummary, intakes: Set<Pair<Long, LocalDate>>, date: LocalDate): List<IntakeDay> =
        treatments(medications).map { day(it, summary, intakes, date) }.filter { it.due || it.taken }

    /** Übersicht der letzten [days] Tage für jede Behandlung, die heute läuft oder in diesen Tagen eine Einnahme vorsah. */
    fun overviews(
        medications: List<MedicationPhase>,
        summary: CycleSummary,
        intakes: Set<Pair<Long, LocalDate>>,
        today: LocalDate,
        days: Int = DAYS,
    ): List<IntakeOverview> = treatments(medications).mapNotNull { g ->
        val list = (days - 1 downTo 0).map { day(g, summary, intakes, today.minusDays(it.toLong())) }
        val active = g.phases.filter { it.activeOn(today) }.maxByOrNull { it.start }
        if (active == null && list.none { it.due }) return@mapNotNull null
        IntakeOverview(g, active ?: list.last { it.due }.phase!!, list)
    }
}
