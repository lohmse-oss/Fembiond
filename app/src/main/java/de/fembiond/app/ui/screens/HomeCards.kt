package de.fembiond.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.MedicalServices
import androidx.compose.material.icons.rounded.Mood
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Quiz
import androidx.compose.material.icons.rounded.Waves
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedTextField
import de.fembiond.app.domain.IntakeTime
import de.fembiond.app.ui.dm
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.height
import androidx.compose.material3.FloatingActionButtonMenuItem
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.ShowChart
import androidx.compose.material.icons.rounded.TipsAndUpdates
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import de.fembiond.app.Routes
import de.fembiond.app.data.AppData
import de.fembiond.app.data.Selection
import de.fembiond.app.domain.Category
import de.fembiond.app.domain.CycleEngine
import de.fembiond.app.domain.EventRisk
import de.fembiond.app.domain.Mrs
import de.fembiond.app.domain.PeriStats
import de.fembiond.app.domain.ScaleTerms
import de.fembiond.app.domain.de1
import de.fembiond.app.ui.AppViewModel
import de.fembiond.app.ui.ChipFlow
import de.fembiond.app.ui.HintText
import de.fembiond.app.ui.LevelBadge
import de.fembiond.app.ui.SectionCard
import de.fembiond.app.ui.Sparkline
import de.fembiond.app.ui.TermChip
import de.fembiond.app.ui.icon
import de.fembiond.app.ui.relativeDays
import de.fembiond.app.ui.short
import de.fembiond.app.ui.theme.LocalPhaseColors
import de.fembiond.app.ui.unrestColor
import de.fembiond.app.ui.weekdayLong
import java.time.LocalDate
import java.time.LocalDateTime
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Medication
import androidx.compose.material3.Checkbox
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import de.fembiond.app.domain.IntakeDay
import de.fembiond.app.domain.IntakeOverview
import de.fembiond.app.domain.IntakePlan
import de.fembiond.app.ui.weekdayAbbr
import de.fembiond.app.ui.weekdayShort

/** Kurzinfo zu einem im Ring angetippten Tag. */
@Composable
fun DayPeek(
    data: AppData, date: LocalDate, cycleDay: Int, nav: NavController,
    onPrev: (() -> Unit)? = null, onNext: (() -> Unit)? = null,
    onIntake: ((IntakeDay, Boolean) -> Unit)? = null,
    onIntakeDetails: ((IntakeDay, Int?, String?) -> Unit)? = null,
    onClose: () -> Unit,
) {
    val pc = LocalPhaseColors.current
    val info = if (date.isAfter(data.today)) CycleEngine.projectDay(data.summary, date) else CycleEngine.dayInfo(data.summary, date)
    val terms = data.occurrences.filter { it.date == date && it.term != ScaleTerms.SLEEP_QUALITY && it.term != ScaleTerms.ENERGY }
        .groupBy { it.term }.keys.take(5)
    val maxUnrest = data.episodes.filter { it.date == date }.maxOfOrNull { it.level }
    val events = data.events.filter { it.date == date }
    Card(
        Modifier.fillMaxWidth().padding(top = 8.dp),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                // Tageweise weiter: trifft man im Ring den Nachbartag, genügt ein Tipp auf den Pfeil
                IconButton(onClick = { onPrev?.invoke() }, enabled = onPrev != null) { Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, "Einen Tag zurück") }
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(date.weekdayShort(), style = MaterialTheme.typography.titleMedium)
                        if (maxUnrest != null) { Spacer(Modifier.width(8.dp)); LevelBadge(maxUnrest, 24.dp) }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        info?.let {
                            Icon(it.phase.icon(), null, tint = pc.of(it.phase), modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(4.dp))
                        }
                        Text("Zyklustag $cycleDay" + (info?.let { " · ${it.phase.label}" } ?: "") + if (date.isAfter(data.today)) " (Prognose)" else "",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                    }
                }
                IconButton(onClick = { onNext?.invoke() }, enabled = onNext != null) { Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, "Einen Tag weiter") }
            }
            // Einnahme direkt hier abhaken oder nachtragen – der Haken gilt für den angezeigten Tag
            if (onIntake != null && !date.isAfter(data.today)) {
                IntakePlan.dueOn(data.medications, data.summary, data.intakes, date, data.intakeInfo).forEach { d ->
                    IntakeCheckRow(d, data.today, onDetails = onIntakeDetails?.let { f -> { min, dose -> f(d, min, dose) } }) { onIntake(d, it) }
                }
            }
            events.forEach { HintText("Ereignis: ${it.displayName}") }
            if (terms.isNotEmpty()) ChipFlow { terms.forEach { TermChip(it, false, null, {}) } }
            if (terms.isEmpty() && maxUnrest == null && events.isEmpty()) HintText(if (date.isAfter(data.today)) "Dieser Tag liegt in der Zukunft." else "Keine Einträge an diesem Tag.")
            val knowledge = de.fembiond.app.domain.CycleKnowledge.forDate(data.summary, data.medications, date, data.today)
            if (knowledge != null && knowledge.facts.isNotEmpty()) {
                Text("Im Zyklus typisch", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 4.dp))
                TypicalFacts(knowledge.facts)
            }
            ChipFlow {
                if (!date.isAfter(data.today)) TextButton(onClick = { nav.navigate(Routes.day(date)) }) { Text("Tag öffnen") }
                TextButton(onClick = { nav.navigate(Routes.knowledge(cycleDay)) }) { Text("Zyklus-Wissen") }
                TextButton(onClick = onClose) { Text("Schließen") }
            }
        }
    }
}

/** Eine Zeile „Einnahme am … abgehakt“ – die ganze Zeile ist antippbar, das Datum steht immer dabei. */
@Composable
fun IntakeCheckRow(
    day: IntakeDay,
    today: LocalDate,
    showName: Boolean = true,
    /** Uhrzeit (Minuten, ab 1440 = nach Mitternacht) und Dosis speichern. Ohne diesen Parameter gibt es nur den Haken. */
    onDetails: ((Int?, String?) -> Unit)? = null,
    onChange: (Boolean) -> Unit,
) {
    val whenText = when (java.time.temporal.ChronoUnit.DAYS.between(today, day.date)) { 0L -> "Heute"; -1L -> "Gestern"; else -> "Am ${day.date.weekdayShort()}" }
    var details by remember { mutableStateOf(false) }
    Column {
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                .toggleable(day.taken, role = Role.Checkbox, onValueChange = onChange).heightIn(min = 48.dp).padding(end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Checkbox(checked = day.taken, onCheckedChange = null, modifier = Modifier.padding(12.dp))
            Column {
                Text(when { day.taken -> "$whenText eingenommen"; day.due -> "$whenText noch offen"; else -> "$whenText bei Bedarf genommen?" }, style = MaterialTheme.typography.bodyLarge)
                if (showName) Text(day.label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (day.taken && onDetails != null) {
            val info = day.info
            val known = listOfNotNull(info?.minute?.let { IntakeTime.format(it) + " Uhr" + if (it >= 1440) " (nach Mitternacht)" else "" }, info?.dose).joinToString(" · ")
            // eigene Zeile unter dem Haken: bleibt auch auf schmalen Displays lesbar
            TextButton(onClick = { details = true }, modifier = Modifier.padding(start = 36.dp)
                .semantics { contentDescription = if (known.isBlank()) "Uhrzeit und Dosis der Einnahme ergänzen" else "Einnahme $known – ändern" }) {
                Icon(Icons.Rounded.Schedule, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp))
                Text(known.ifBlank { "Uhrzeit ergänzen" })
            }
        }
    }
    if (details && onDetails != null) IntakeDetailDialog(day, onDismiss = { details = false }) { minute, dose -> onDetails(minute, dose); details = false }
}

/** Uhrzeit und Dosis einer Einnahme festhalten – für die Frage, ob späte Einnahme oder Dosis mit Unruhe am Folgetag zusammenhängt. */
@Composable
fun IntakeDetailDialog(day: IntakeDay, onDismiss: () -> Unit, onSave: (Int?, String?) -> Unit) {
    var time by remember { mutableStateOf(day.info?.minute?.let(IntakeTime::format).orEmpty()) }
    val options = remember(day) { day.phase?.let { IntakeTime.doseOptions(de.fembiond.app.domain.MedicationNames.dose(it)) }.orEmpty() }
    var dose by remember { mutableStateOf(day.info?.dose.orEmpty()) }
    val parsed = IntakeTime.parse(time)
    val invalid = time.isNotBlank() && parsed == null
    val minute = parsed?.let(IntakeTime::withMidnight)
    AppDialog(
        onDismissRequest = onDismiss,
        title = { Text("Einnahme am ${day.date.weekdayShort()}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(day.label, style = MaterialTheme.typography.bodyMedium)
                OutlinedTextField(time, { time = it }, label = { Text("Uhrzeit, z. B. 22:30") }, singleLine = true, isError = invalid, modifier = Modifier.fillMaxWidth(),
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number),
                    supportingText = {
                        Text(when {
                            invalid -> "Uhrzeit nicht erkannt"
                            minute != null && minute >= 1440 -> "Nach Mitternacht – zählt zur Einnahme vom ${day.date.weekdayShort()}"
                            else -> "Leer lassen, wenn du es nicht mehr weißt"
                        })
                    })
                ChipFlow { listOf("20:00", "21:00", "22:00", "23:00", "00:30").forEach { t -> FilterChip(time == t, { time = if (time == t) "" else t }, { Text(t) }) } }
                OutlinedTextField(dose, { dose = it }, label = { Text("Dosis an diesem Tag (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                    supportingText = { Text("Nur nötig, wenn sie vom üblichen Schema abweicht") })
                if (options.size > 1) ChipFlow { options.forEach { o -> FilterChip(dose == o, { dose = if (dose == o) "" else o }, { Text(o) }) } }
            }
        },
        confirmButton = { TextButton(enabled = !invalid, onClick = { onSave(minute, dose.trim().ifBlank { null }) }) { Text("Speichern") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Abbrechen") } },
    )
}

/**
 * Medikation auf dem Startbildschirm: heute abhaken und die letzten Tage auf einen Blick.
 * Jeder Tag der Woche ist antippbar – so lässt sich eine vergessene Einnahme ohne Umweg nachtragen.
 */
@Composable
fun IntakeCard(o: IntakeOverview, today: LocalDate, onDetails: ((IntakeDay, Int?, String?) -> Unit)? = null, onSet: (IntakeDay, Boolean) -> Unit) {
    val m = o.current
    SectionCard(title = m.displayName(), icon = Icons.Rounded.Medication) {
        if (o.today.loggable) IntakeCheckRow(o.today, today, showName = false, onDetails = onDetails?.let { f -> { min, dose -> f(o.today, min, dose) } }) { onSet(o.today, it) }
        else HintText("Heute keine Einnahme laut Schema (${m.scheduleLabel()}).")

        if (o.days.dropLast(1).any { it.due || it.taken } || m.schedule == de.fembiond.app.domain.ScheduleType.AS_NEEDED) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                o.days.forEach { d -> IntakeDayCell(d, d.date == today, Modifier.weight(1f)) { onSet(d, it) } }
            }
            val open = o.open
            if (open.isEmpty()) HintText("Tag antippen, um eine Einnahme nachzutragen oder zu korrigieren.")
            else {
                HintText("Noch offen: ${open.joinToString { it.date.weekdayShort() }} – Tag antippen zum Nachtragen.")
                open.lastOrNull { it.date == today.minusDays(1) }?.let { y ->
                    // kurz nach Mitternacht: Die Einnahme gehört noch zum Vorabend, die Uhrzeit wird mit festgehalten
                    val late = java.time.LocalTime.now().hour < IntakeTime.LATE_UNTIL_HOUR
                    FilledTonalButton(onClick = { onSet(y, true) }) { Text(if (late) "Für gestern Abend: jetzt eingenommen" else "Gestern eingenommen") }
                }
            }
        }
        m.reviewDate?.let { r ->
            val days = java.time.temporal.ChronoUnit.DAYS.between(today, r)
            if (days in 0..14) HintText("Neubefund/Arzttermin ${relativeDays(today, r)} (${r.dm()}). Den Arztbericht kannst du unter Mehr → Export erstellen.")
        }
    }
}

@Composable
private fun IntakeDayCell(d: IntakeDay, isToday: Boolean, modifier: Modifier, onChange: (Boolean) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val state = when { d.taken -> "eingenommen" + d.info?.minute?.let { " um ${IntakeTime.format(it)} Uhr" }.orEmpty(); d.due -> "offen"; d.loggable -> "bei Bedarf, nicht genommen"; else -> "keine Einnahme vorgesehen" }
    Column(
        modifier.clip(RoundedCornerShape(12.dp))
            .then(if (d.loggable) Modifier.toggleable(d.taken, role = Role.Checkbox, onValueChange = onChange) else Modifier)
            .semantics(mergeDescendants = true) { contentDescription = "${d.date.weekdayLong()}: $state" }
            .heightIn(min = 64.dp).padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(d.date.weekdayAbbr(), style = MaterialTheme.typography.labelMedium,
            color = if (isToday) scheme.primary else scheme.onSurfaceVariant, fontWeight = if (isToday) FontWeight.Bold else null)
        Box(
            Modifier.size(28.dp).then(when {
                d.taken -> Modifier.background(scheme.primary, CircleShape)
                d.due -> Modifier.border(2.dp, scheme.primary, CircleShape)
                // bei Bedarf: antippbar, aber nicht fällig
                d.loggable -> Modifier.border(1.dp, scheme.outline, CircleShape)
                else -> Modifier
            }),
            contentAlignment = Alignment.Center,
        ) {
            when {
                d.taken -> Icon(Icons.Rounded.Check, null, tint = scheme.onPrimary, modifier = Modifier.size(18.dp))
                !d.loggable -> Box(Modifier.size(6.dp).background(scheme.outlineVariant, CircleShape))
            }
        }
        Text("${d.date.dayOfMonth}.", style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
    }
}

/** Freundlicher Planungshinweis für ein anstehendes Ereignis. */
@Composable
fun StressHintCard(r: EventRisk, data: AppData, nav: NavController) {
    SectionCard(
        title = (if (r.elevated) "Gut vorbereiten: " else "Hinweis: ") + r.event.displayName,
        icon = Icons.Rounded.TipsAndUpdates,
        container = if (r.elevated) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Text("${r.event.date.weekdayLong()} (${relativeDays(data.today, r.event.date)})", style = MaterialTheme.typography.labelLarge)
        r.factors.forEach { Text("• ${it.replaceFirstChar { c -> c.uppercase() }}", style = MaterialTheme.typography.bodyMedium) }
        Text("Was helfen kann", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 4.dp))
        r.tips.forEach { HintText("• $it") }
        TextButton(onClick = { nav.navigate(Routes.EVENTS) }) { Text("Zum Ereignis") }
    }
}

/** Mini-Verläufe der letzten 14 Tage. */
@Composable
fun TrendsCard(data: AppData, nav: NavController) {
    val days = 14
    val today = data.today
    val unrest = (days - 1 downTo 0).map { b -> val d = today.minusDays(b.toLong()); data.episodes.filter { it.date == d }.maxOfOrNull { it.level }?.toDouble() ?: 0.0 }
    fun scale(term: String) = (days - 1 downTo 0).map { b ->
        val d = today.minusDays(b.toLong())
        data.occurrences.filter { it.term == term && it.date == d }.mapNotNull { it.intensity }.takeIf { it.isNotEmpty() }?.average()
    }
    val sleep = scale(ScaleTerms.SLEEP_QUALITY)
    val energy = scale(ScaleTerms.ENERGY)
    val periTerms = de.fembiond.app.domain.Lexicon.PERI_TYPICAL
    val hot = PeriStats.dailyCounts(data.occurrences, periTerms, today, days).map { it.toDouble() }
    if (unrest.all { it == 0.0 } && sleep.all { it == null } && energy.all { it == null } && hot.all { it == 0.0 }) return
    SectionCard(title = "Letzte 14 Tage", icon = Icons.Rounded.ShowChart) {
        @Composable
        fun row(label: String, value: String, content: @Composable () -> Unit) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.width(96.dp)) {
                    Text(label, style = MaterialTheme.typography.labelLarge)
                    Text(value, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Column(Modifier.weight(1f)) { content() }
            }
        }
        row("Unruhe", "${unrest.count { it > 0 }} Tage") { Sparkline(unrest, 5.0, unrestColor(3), Modifier.fillMaxWidth(), bars = true) }
        if (sleep.any { it != null }) row("Schlaf", "Ø " + de1(sleep.filterNotNull().average())) { Sparkline(sleep, 5.0, MaterialTheme.colorScheme.secondary, Modifier.fillMaxWidth()) }
        if (energy.any { it != null }) row("Energie", "Ø " + de1(energy.filterNotNull().average())) { Sparkline(energy, 5.0, MaterialTheme.colorScheme.tertiary, Modifier.fillMaxWidth()) }
        if (hot.any { it > 0 }) row("Perimeno.", "${hot.sum().toInt()}×") { Sparkline(hot, (hot.maxOrNull() ?: 1.0).coerceAtLeast(3.0), LocalPhaseColors.current.follicular, Modifier.fillMaxWidth(), bars = true) }
        TextButton(onClick = { nav.navigate(Routes.ANALYSIS) }) { Text("Zur Auswertung") }
    }
}

/** Perimenopause: eigene häufige Beschwerden mit einem Tipp erfassen, MRS-Fragebogen. */
@Composable
fun PeriCard(vm: AppViewModel, data: AppData, nav: NavController) {
    val haptic = LocalHapticFeedback.current
    val context = LocalContext.current
    val today = data.today
    val quick = PeriStats.quickTerms(data.occurrences, today)
    val ownCount = PeriStats.symptomStats(data.occurrences, today.minusDays(120), today).size
    val last = data.mrs.maxByOrNull { it.date }
    fun categoryOf(t: String): Category =
        data.terms.firstOrNull { it.label == t && it.category.isDaily }?.category
            ?: de.fembiond.app.domain.Lexicon.entries.firstOrNull { it.label == t && it.category.isDaily }?.category
            ?: Category.BODY
    var pending by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf<String?>(null) }
    SectionCard(title = "Perimenopause", icon = Icons.Rounded.LocalFireDepartment) {
        HintText(
            if (ownCount > 0) "Deine häufigsten Beschwerden – mit einem Tipp erfassen, die Uhrzeit wird gespeichert."
            else "Häufige Beschwerden der Perimenopause laut aktueller Forschung – mit einem Tipp erfassen. Danach erscheinen hier deine eigenen."
        )
        ChipFlow {
            quick.forEach { t ->
                val n = PeriStats.countOn(data.occurrences, t, today)
                androidx.compose.material3.AssistChip(
                    onClick = { haptic.performHapticFeedback(HapticFeedbackType.SegmentTick); pending = t },
                    label = { Text(if (n > 0) "$t ($n)" else t) },
                    leadingIcon = { Icon(Icons.Rounded.Add, null, Modifier.size(16.dp)) },
                )
            }
        }
        pending?.let { t ->
            de.fembiond.app.ui.StrengthPrompt(t, onCancel = { pending = null }, onSave = { level ->
                haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                vm.run { saveEntry(LocalDateTime.now(), "", listOf(Selection(t, categoryOf(t), level)), "quick") }
                android.widget.Toast.makeText(context, "„$t“ erfasst", android.widget.Toast.LENGTH_SHORT).show()
                pending = null
            })
        }
        TextButton(onClick = { nav.navigate(Routes.entry()) }) { Text("Weitere Beschwerden eintragen") }
        if (last != null) HintText("MRS zuletzt ${last.date.short()}: ${last.total} Punkte – ${Mrs.severity(last.total)}")
        if (data.mrsDue) {
            Text("Menopause-Fragebogen (MRS) ist wieder dran – 11 kurze Fragen.", style = MaterialTheme.typography.bodyMedium)
            FilledTonalButton(onClick = { nav.navigate(Routes.MRS) }) { Text("Jetzt ausfüllen") }
        } else TextButton(onClick = { nav.navigate(Routes.MRS) }) { Text("MRS-Fragebogen") }
    }
}

/** Ein Hinweis in „Heute wichtig“. */
data class TodayItem(
    val key: String,
    val icon: androidx.compose.ui.graphics.vector.ImageVector,
    val title: String,
    val text: String,
    val action: String?,
    val emphasized: Boolean = false,
    val onAction: () -> Unit = {},
)

fun todayItems(data: AppData, nav: NavController): List<TodayItem> {
    val s = data.summary
    val today = data.today
    val out = mutableListOf<TodayItem>()
    de.fembiond.app.domain.StressForecast.upcoming(s, data.events, data.episodes, data.occurrences, today).forEach { r ->
        out += TodayItem("risk-${r.event.id}", Icons.Rounded.TipsAndUpdates,
            (if (r.elevated) "Gut vorbereiten: " else "Hinweis: ") + r.event.displayName,
            "${relativeDays(today, r.event.date).replaceFirstChar { it.uppercase() }}: " + r.factors.first().replaceFirstChar { it.uppercase() } + ". " + r.tips.first() + ".",
            "Details", r.elevated) { nav.navigate(Routes.EVENTS) }
    }
    val c = s.current
    if (c != null && !c.inPeriod && c.prediction.overdueDays == 0 && de.fembiond.app.domain.daysBetween(today, c.prediction.from) in 0..5) {
        val pms = de.fembiond.app.domain.Pms.analyze(s, data.occurrences, data.episodes, today)
        if (pms.typical > 0 && pms.typicalSymptoms.isNotEmpty()) out += TodayItem("pms", Icons.Rounded.Psychology, "Die Tage vor der Periode",
            "Bisher oft: ${pms.typicalSymptoms.joinToString()}. Etwas mehr Ruhe und weniger Termine können helfen.", "PMS-Auswertung") { nav.navigate(Routes.ANALYSIS) }
    }
    if (data.settings.weeklyReview && (today.dayOfWeek == java.time.DayOfWeek.SUNDAY || today.dayOfWeek == java.time.DayOfWeek.MONDAY)) {
        val review = de.fembiond.app.domain.WeeklyReviewBuilder.build(s, data.occurrences, data.episodes, data.events,
            if (today.dayOfWeek == java.time.DayOfWeek.MONDAY) today.minusDays(1) else today)
        out += TodayItem("weekly", Icons.Rounded.AutoStories, "Dein Wochenrückblick", de.fembiond.app.domain.WeeklyReviewBuilder.shortText(review), "Ansehen") { nav.navigate(Routes.WEEKLY) }
    }
    data.medications.filter { it.activeOn(today) }.forEach { m ->
        m.reviewDate?.let { r ->
            val d = de.fembiond.app.domain.daysBetween(today, r)
            if (d in 0..14) out += TodayItem("review-${m.id}", Icons.Rounded.MedicalServices, "Arzttermin ${relativeDays(today, r)}",
                "Neubefund zu ${m.name} am ${r.dm()} – den Arztbericht kannst du vorher als PDF erstellen.", "Arztbericht") { nav.navigate(Routes.EXPORT) }
        }
    }
    if (s.straw == de.fembiond.app.domain.StrawStage.EARLY || s.straw == de.fembiond.app.domain.StrawStage.LATE)
        out += TodayItem("straw", Icons.Rounded.Info, s.straw.label, s.straw.description, "Perimenopause") { nav.navigate(Routes.ANALYSIS) }
    if (data.gadDue && data.occurrences.size > 3)
        out += TodayItem("gad", Icons.Rounded.Quiz, "Kurzer Angst-Check (GAD-7)", "7 Fragen zu den letzten zwei Wochen – ergibt einen vergleichbaren Wert über die Monate.", "Ausfüllen") { nav.navigate(Routes.GAD) }
    if (data.mrsDue && data.occurrences.size > 3)
        out += TodayItem("mrs", Icons.Rounded.LocalFireDepartment, "Menopause-Fragebogen (MRS)", "11 kurze Fragen zu Beschwerden – alle 4 Wochen für den Verlauf.", "Ausfüllen") { nav.navigate(Routes.MRS) }
    val insight = de.fembiond.app.domain.Analytics.analyze(
        data.analysisInput(today.minusDays(120), today)
    ).insights.firstOrNull { !it.startsWith("Bisher gibt es") && !it.startsWith("Der übliche Zyklus") && !it.contains("STRAW") }
    if (insight != null) out += TodayItem("insight", Icons.Rounded.AutoAwesome, "Erkenntnis", insight, "Auswertung") { nav.navigate(Routes.ANALYSIS) }
    if (data.entries.size < 5) out += TodayItem("new", Icons.Rounded.Info, "Neu hier?", "Die Anleitung erklärt in wenigen Minuten Eingabe, Unruhe-Stufen, Ereignisse und Auswertung.", "Anleitung") { nav.navigate(Routes.guide("start")) }
    return out
}

/** „Heute wichtig“: wischbare Karten statt vieler Karten untereinander. */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun TodayCarousel(data: AppData, nav: NavController) {
    val items = remember(data) { todayItems(data, nav) }
    if (items.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Heute wichtig" + if (items.size > 1) " · ${items.size}" else "", style = MaterialTheme.typography.titleMedium)
        if (items.size == 1) TodayCard(items.first(), Modifier.fillMaxWidth())
        else {
            // Wischbare Karten: jede vollständig sichtbar, Text bricht um, alle gleich hoch
            val width = (androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp.dp - 32.dp - 28.dp).coerceAtMost(340.dp)
            Row(
                Modifier.fillMaxWidth().horizontalScroll(androidx.compose.foundation.rememberScrollState())
                    .height(androidx.compose.foundation.layout.IntrinsicSize.Max),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items.forEach { item -> TodayCard(item, Modifier.width(width).fillMaxHeight()) }
            }
        }
    }
}

@Composable
private fun TodayCard(item: TodayItem, modifier: Modifier) {
    Card(
        modifier.heightIn(min = 150.dp),
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(containerColor = if (item.emphasized) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.secondaryContainer),
    ) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                Icon(item.icon, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(8.dp))
                Text(item.title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            }
            Text(item.text, style = MaterialTheme.typography.bodyMedium)
            item.action?.let { TextButton(onClick = item.onAction, contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp)) { Text(it) } }
        }
    }
}

/** Plus-Menü (Material 3 Expressive): alle Erfassungen an einer Stelle. */
@OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun CaptureFabMenu(
    open: Boolean,
    onOpen: (Boolean) -> Unit,
    onEntry: () -> Unit,
    onUnrest: () -> Unit,
    onSymptom: () -> Unit,
    onNote: () -> Unit,
    onEvent: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptic = LocalHapticFeedback.current
    androidx.compose.foundation.layout.Box(Modifier.fillMaxSize()) {
        if (open) androidx.compose.foundation.layout.Box(
            Modifier.fillMaxSize().background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.32f))
                .clickable(interactionSource = null, indication = null) { onOpen(false) }
        )
        androidx.compose.material3.FloatingActionButtonMenu(
            expanded = open,
            button = {
                androidx.compose.material3.ToggleFloatingActionButton(
                    checked = open,
                    onCheckedChange = { haptic.performHapticFeedback(HapticFeedbackType.ContextClick); onOpen(it) },
                ) {
                    val icon = if (checkedProgress > 0.5f) Icons.Rounded.Close else Icons.Rounded.Add
                    Icon(icon, if (open) "Schließen" else "Erfassen", with(androidx.compose.material3.ToggleFloatingActionButtonDefaults) { Modifier.animateIcon({ checkedProgress }) })
                }
            },
            modifier = modifier.align(Alignment.BottomEnd).padding(end = 4.dp, bottom = 4.dp),
        ) {
            listOf(
                Triple("Wie geht es dir?", Icons.Rounded.Mood, onEntry),
                Triple("Unruhe", Icons.Rounded.Waves, onUnrest),
                Triple("Beschwerde", Icons.Rounded.LocalFireDepartment, onSymptom),
                Triple("Notiz", Icons.Rounded.EditNote, onNote),
                Triple("Ereignis planen", Icons.Rounded.Event, onEvent),
            ).forEach { (label, icon, action) ->
                FloatingActionButtonMenuItem(
                    onClick = { onOpen(false); action() },
                    text = { Text(label) },
                    icon = { Icon(icon, null) },
                )
            }
        }
    }
}
