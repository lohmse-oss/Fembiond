package de.fembiond.app.ui.screens

import androidx.compose.material.icons.rounded.HelpOutline
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Medication
import androidx.compose.material.icons.rounded.MergeType
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Checkbox
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import de.fembiond.app.data.AppData
import de.fembiond.app.domain.CycleEngine
import de.fembiond.app.domain.DateInput
import de.fembiond.app.domain.MedicationNames
import de.fembiond.app.domain.MedicationPhase
import de.fembiond.app.domain.ScheduleType
import de.fembiond.app.ui.AppViewModel
import de.fembiond.app.ui.ChipFlow
import de.fembiond.app.ui.HintText
import de.fembiond.app.ui.SectionCard
import de.fembiond.app.ui.short

/** Einnahmetreue: eingenommen / laut Schema fällig (bis heute). */
fun adherence(m: MedicationPhase, data: AppData): Pair<Int, Int> {
    val end = minOf(m.end ?: data.today, data.today)
    var due = 0
    var taken = 0
    var d = m.start
    while (!d.isAfter(end)) {
        if (CycleEngine.intakeDue(m, data.summary, d)) {
            due++
            if ((m.id to d) in data.intakes) taken++
        }
        d = d.plusDays(1)
    }
    return taken to due
}

@Composable
fun MedicationScreen(vm: AppViewModel, data: AppData, nav: NavController) {
    var editing by remember { mutableStateOf<MedicationPhase?>(null) }
    var replacing by remember { mutableStateOf<MedicationPhase?>(null) }
    val today = data.today
    val groups = remember(data.medications) { MedicationNames.groups(data.medications).filter { !it.isDoseDetail } }
    val duplicates = remember(data.medications) { MedicationNames.duplicateClusters(data.medications) }
    val invalid = remember(data.medications) { MedicationNames.invalid(data.medications) }
    val knownNames = remember(data.medications) { data.medications.sortedByDescending { it.start }.map { MedicationNames.clean(it.name) }.filter { it.isNotBlank() }.distinct() }
    fun period(m: MedicationPhase) = if (m.end == null) "seit ${m.start.short()}" else "${m.start.short()} – ${m.end.short()}"

    Screen(title = "Medikation", nav = nav, actions = { androidx.compose.material3.IconButton(onClick = { nav.navigate(de.fembiond.app.Routes.guide("meds")) }) { androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.Rounded.HelpOutline, "Hilfe") } }) {
        HintText("Jede Behandlungsphase hat Start und optional Ende. Tippfehler, Name oder Datum lassen sich jederzeit rückwirkend korrigieren. Nur wenn sich Dosis, Form oder Schema wirklich ändern, beginnt eine neue Phase.")
        Button(onClick = {
            editing = MedicationPhase(name = "", form = "oral", dose = "", schedule = ScheduleType.CYCLIC, cycleDayFrom = 14, cycleDayTo = 25, start = today)
        }, modifier = Modifier.fillMaxWidth()) { Icon(Icons.Rounded.Add, null); Spacer(Modifier.width(8.dp)); Text("Neue Behandlungsphase") }

        duplicates.forEach { cluster ->
            val merged = MedicationNames.merged(cluster)
            SectionCard(title = "Doppelt eingetragen?", icon = Icons.Rounded.MergeType, container = MaterialTheme.colorScheme.tertiaryContainer) {
                Text("Diese Phasen beschreiben dieselbe Behandlung und schließen direkt aneinander an:")
                cluster.forEach { HintText("„${it.name}“ · ${period(it)}") }
                HintText("Zusammengeführt: „${merged.displayName()}“, ${period(merged)}. Abgehakte Einnahmen bleiben erhalten.")
                Button(onClick = { vm.run { mergeMedications(cluster) } }) { Text("Zusammenführen") }
            }
        }
        invalid.forEach { m ->
            SectionCard(title = "Phase ohne Zeitraum", icon = Icons.Rounded.Warning, container = MaterialTheme.colorScheme.errorContainer) {
                Text("„${m.name}“ endet (${m.end?.short()}) vor dem Start (${m.start.short()}) und wird deshalb nirgends berücksichtigt.")
                ChipFlow {
                    OutlinedButton(onClick = { editing = m }) { Text("Korrigieren") }
                    OutlinedButton(onClick = { vm.run { deleteMedication(m.id) } }) { Text("Löschen") }
                }
            }
        }

        data.medications.sortedByDescending { it.start }.forEach { m ->
            val active = m.activeOn(today)
            val (taken, due) = adherence(m, data)
            val group = groups.firstOrNull { g -> g.phases.any { it.id == m.id } }
            SectionCard(title = m.displayName(), icon = Icons.Rounded.Medication, container = if (active) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerLow) {
                Text("Schema: ${m.scheduleLabel()}" + if (m.supplement) " · Ergänzungsmittel" else "")
                HintText(if (m.end == null) "seit ${m.start.short()} (laufend)" else "${m.start.short()} – ${m.end.short()}")
                if (group != null && (group.phases.size > 1 || !group.shortLabel.equals(MedicationNames.clean(m.name), ignoreCase = true))) {
                    HintText("In der Auswertung: ${group.shortLabel}" + if (group.phases.size > 1) " (${group.phases.size} Phasen zusammengefasst)" else "")
                }
                if (due > 0) HintText("Einnahme: $taken von $due fälligen Tagen abgehakt")
                if (m.schedule == ScheduleType.AS_NEEDED) data.intakes.count { it.first == m.id }.let { n -> HintText(if (n == 0) "Bisher keine Einnahme abgehakt" else "$n-mal eingenommen") }
                m.reviewDate?.let { HintText("Neubefund/Arzttermin: ${it.short()}") }
                if (m.note.isNotBlank()) HintText(m.note)
                ChipFlow {
                    OutlinedButton(onClick = { editing = m }) { Text("Korrigieren") }
                    if (active) {
                        OutlinedButton(onClick = { replacing = m }) { Text("Neue Dosis / neues Schema") }
                        OutlinedButton(onClick = { vm.run { saveMedication(m.copy(end = today)) } }) { Text("Beenden") }
                    }
                }
            }
        }
        if (data.medications.isEmpty()) HintText("Noch keine Medikation erfasst.")
    }

    editing?.let { m ->
        MedicationDialog(m, title = if (m.id == 0L) "Neue Behandlungsphase" else "Korrigieren", today = today, knownNames = knownNames,
            hint = if (m.id == 0L) null else "Änderungen gelten rückwirkend für die ganze Phase – es entsteht kein neuer Eintrag.",
            onDismiss = { editing = null },
            onDelete = if (m.id != 0L) ({ vm.run { deleteMedication(m.id) }; editing = null }) else null,
            onSave = { vm.run { saveMedication(it) }; editing = null })
    }
    replacing?.let { old ->
        MedicationDialog(old.copy(id = 0, start = today, end = null), title = "Neue Dosis / neues Schema", today = today, knownNames = knownNames,
            hint = "Ab dem Startdatum gilt die neue Angabe, die bisherige Phase endet am Tag davor. Nur ein Tippfehler oder ein anderer Name? Dann „Abbrechen“ und „Korrigieren“ wählen.",
            onDismiss = { replacing = null }, onDelete = null,
            onSave = { new ->
                vm.run {
                    when {
                        // Nur Name oder Notiz geändert: dieselbe Behandlung – rückwirkend korrigieren statt doppelt anlegen
                        MedicationNames.sameTreatment(old, new) -> saveMedication(new.copy(id = old.id, start = old.start))
                        // Neue Angabe gilt schon ab dem Beginn der alten Phase: ersetzen
                        !new.start.isAfter(old.start) -> saveMedication(new.copy(id = old.id))
                        else -> {
                            saveMedication(old.copy(end = new.start.minusDays(1)))
                            saveMedication(new)
                        }
                    }
                }
                replacing = null
            })
    }
}

@Composable
internal fun MedicationDialog(
    initial: MedicationPhase,
    title: String,
    today: java.time.LocalDate,
    knownNames: List<String>,
    hint: String?,
    onDismiss: () -> Unit,
    onDelete: (() -> Unit)?,
    onSave: (MedicationPhase) -> Unit,
) {
    var name by remember { mutableStateOf(initial.name) }
    var form by remember { mutableStateOf(initial.form) }
    var dose by remember { mutableStateOf(initial.dose) }
    var schedule by remember { mutableStateOf(initial.schedule) }
    var from by remember { mutableStateOf(initial.cycleDayFrom ?: 14) }
    var to by remember { mutableStateOf(initial.cycleDayTo ?: 25) }
    var start by remember { mutableStateOf(initial.start.short()) }
    var end by remember { mutableStateOf(initial.end?.short() ?: "") }
    var review by remember { mutableStateOf(initial.reviewDate?.short() ?: "") }
    var note by remember { mutableStateOf(initial.note) }
    var weekdays by remember { mutableStateOf(initial.weekdays) }
    var supplement by remember { mutableStateOf(initial.supplement) }
    val startDate = DateInput.parseRange(start, today.plusYears(1))?.first
    val endDate = end.takeIf { it.isNotBlank() }?.let { DateInput.parseRange(it, today.plusYears(1))?.first }
    val reviewDate = review.takeIf { it.isNotBlank() }?.let { DateInput.parseRange(it, today.plusYears(1))?.first }
    val endInvalid = end.isNotBlank() && (endDate == null || (startDate != null && endDate.isBefore(startDate)))
    val parsed = remember(name) { MedicationNames.parse(name) }

    AppDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (hint != null) HintText(hint)
                OutlinedTextField(name, { name = it }, label = { Text("Wirkstoff / Präparat") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                    supportingText = {
                        Text(when {
                            name.isBlank() -> "z. B. „Progesteron“ oder der Name des Präparats"
                            parsed.substance != null && parsed.brand != null -> "Erkannt: ${parsed.substance}, Präparat ${parsed.brand}"
                            parsed.substance != null -> "Erkannt: ${parsed.substance}"
                            else -> "Schreibweise egal – Leerzeichen, Striche und ® werden vereinheitlicht."
                        })
                    })
                val others = knownNames.filter { !it.equals(MedicationNames.clean(name), ignoreCase = true) }.take(4)
                if (others.isNotEmpty()) {
                    HintText("Schon eingetragen – antippen, um denselben Namen zu verwenden:")
                    ChipFlow { others.forEach { n -> FilterChip(false, { name = n }, { Text(n) }) } }
                }
                OutlinedTextField(start, { start = it }, label = { Text("Start (TT.MM.JJJJ)") }, isError = startDate == null, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(end, { end = it }, label = { Text("Ende (optional)") }, isError = endInvalid, singleLine = true, modifier = Modifier.fillMaxWidth(),
                    supportingText = if (endInvalid) ({ Text(if (endDate == null) "Datum nicht erkannt" else "Das Ende liegt vor dem Start") }) else null)
                ChipFlow { listOf("oral", "vaginal", "Creme/Gel", "Pflaster", "andere").forEach { f -> FilterChip(form == f, { form = f }, { Text(f) }) } }
                OutlinedTextField(dose, { dose = it }, label = { Text("Dosis (optional), z. B. 200 mg") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Text("Einnahmeschema", style = MaterialTheme.typography.labelLarge)
                ChipFlow {
                    FilterChip(schedule == ScheduleType.CYCLIC, { schedule = ScheduleType.CYCLIC }, { Text("zyklisch") })
                    FilterChip(schedule == ScheduleType.CONTINUOUS, { schedule = ScheduleType.CONTINUOUS }, { Text("durchgehend") })
                    FilterChip(schedule == ScheduleType.WEEKLY, { schedule = ScheduleType.WEEKLY }, { Text("wöchentlich") })
                    FilterChip(schedule == ScheduleType.AS_NEEDED, { schedule = ScheduleType.AS_NEEDED }, { Text("bei Bedarf") })
                }
                when (schedule) {
                    ScheduleType.CYCLIC -> {
                        Stepper("ab Zyklustag", from, 1..40, "") { from = it; if (to < it) to = it }
                        Stepper("bis Zyklustag", to, from..60, "") { to = it }
                        HintText("${to - from + 1} Einnahmetage pro Zyklus")
                    }
                    ScheduleType.WEEKLY -> {
                        ChipFlow {
                            java.time.DayOfWeek.entries.forEach { d ->
                                FilterChip(d in weekdays, { weekdays = if (d in weekdays) weekdays - d else weekdays + d }, { Text(de.fembiond.app.domain.WEEKDAY_SHORT[d.value - 1]) })
                            }
                        }
                        HintText(if (weekdays.isEmpty()) "Wähle mindestens einen Wochentag." else "Einnahme an ${weekdays.size} ${if (weekdays.size == 1) "Tag" else "Tagen"} pro Woche – nur an diesen Tagen wird erinnert.")
                    }
                    ScheduleType.AS_NEEDED -> HintText("Kein fester Plan: Es wird nicht erinnert und nichts gilt als offen. Jede Einnahme lässt sich auf dem Startbildschirm abhaken.")
                    ScheduleType.CONTINUOUS -> {}
                }
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).toggleable(supplement, role = Role.Checkbox, onValueChange = { supplement = it }).heightIn(min = 48.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(checked = supplement, onCheckedChange = null, modifier = Modifier.padding(end = 12.dp))
                    Column {
                        Text("Ergänzungsmittel", style = MaterialTheme.typography.bodyLarge)
                        Text("z. B. Vitamin D oder Magnesium: Einnahme wird geführt, zählt aber nicht als Medikation für Prognose und Vorher/Nachher-Vergleich.",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                OutlinedTextField(review, { review = it }, label = { Text("Neubefund / Arzttermin (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(note, { note = it }, label = { Text("Notiz") }, modifier = Modifier.fillMaxWidth())
                if (onDelete != null) TextButton(onClick = onDelete) { Text("Phase löschen", color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            TextButton(enabled = name.isNotBlank() && startDate != null && !endInvalid && (schedule != ScheduleType.WEEKLY || weekdays.isNotEmpty()), onClick = {
                onSave(
                    initial.copy(
                        name = name.trim(), form = form, dose = dose.trim(), schedule = schedule,
                        cycleDayFrom = if (schedule == ScheduleType.CYCLIC) from else null,
                        cycleDayTo = if (schedule == ScheduleType.CYCLIC) to else null,
                        start = startDate!!, end = endDate, reviewDate = reviewDate, note = note.trim(),
                        weekdays = if (schedule == ScheduleType.WEEKLY) weekdays else emptySet(), supplement = supplement,
                    )
                )
            }) { Text("Speichern") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Abbrechen") } },
    )
}
