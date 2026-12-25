package de.fembiond.app.ui

import android.app.Application
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.click
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.navigation.compose.rememberNavController
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import de.fembiond.app.data.ThemeMode
import de.fembiond.app.ui.screens.AnalysisScreen
import de.fembiond.app.ui.screens.CalendarScreen
import de.fembiond.app.ui.screens.DayScreen
import de.fembiond.app.ui.screens.EntryScreen
import de.fembiond.app.ui.screens.HomeScreen
import de.fembiond.app.ui.screens.MedicationScreen
import de.fembiond.app.ui.screens.UnrestScreen
import de.fembiond.app.ui.screens.EventsScreen
import de.fembiond.app.ui.screens.MoreScreen
import de.fembiond.app.ui.screens.ExportScreen
import de.fembiond.app.ui.screens.SettingsScreen
import de.fembiond.app.ui.screens.HistoryScreen
import de.fembiond.app.ui.theme.FembiondTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private fun androidx.compose.ui.Modifier.androidxPadding() = this.padding(24.dp)

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w412dp-h915dp-xxhdpi", application = Application::class)
class ScreenshotTest {
    @get:Rule val compose = createComposeRule()
    private val data = SampleData.build()
    private val dir = "../docs/screenshots"

    private fun shot(name: String, dark: Boolean = false, content: @Composable (AppViewModel) -> Unit) {
        val vm = AppViewModel(ApplicationProvider.getApplicationContext<Application>())
        compose.setContent { FembiondTheme(if (dark) ThemeMode.DARK else ThemeMode.LIGHT) { content(vm) } }
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(1500)
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("$dir/$name.png")
    }

    @Config(qualifiers = "w412dp-h3600dp-xxhdpi")
    @Test fun home() = shot("01_heute") { HomeScreen(it, data, rememberNavController()) }
    @Config(qualifiers = "w412dp-h3600dp-xxhdpi")
    @Test fun homeDark() = shot("01_heute_dunkel", dark = true) { HomeScreen(it, data, rememberNavController()) }
    /** Kleines Display: gestern im Ring gewählt, die Einnahme lässt sich direkt dort oder im Wochenstreifen nachtragen. */
    @Config(qualifiers = "w320dp-h1700dp-xhdpi")
    @Test fun homeDaySelected() {
        val vm = AppViewModel(ApplicationProvider.getApplicationContext<Application>())
        val yesterday = data.today.minusDays(1)
        val d = data.copy(intakes = data.intakes.filter { it.second != yesterday }.toSet())
        compose.setContent { FembiondTheme(ThemeMode.LIGHT) { HomeScreen(vm, d, rememberNavController()) } }
        compose.waitForIdle(); compose.mainClock.advanceTimeBy(1500); compose.waitForIdle()
        val state = d.summary.current!!
        val total = maxOf(state.expectedLength, state.cycleDay)
        compose.onNodeWithTag("cycleRing").performTouchInput {
            val stroke = width * 0.075f
            val r = width / 2f - stroke * 1.6f
            val a = Math.toRadians((-90f + (state.cycleDay - 1.5f) * 360f / total).toDouble())
            click(androidx.compose.ui.geometry.Offset(width / 2f + (r * kotlin.math.cos(a)).toFloat(), height / 2f + (r * kotlin.math.sin(a)).toFloat()))
        }
        compose.waitForIdle(); compose.mainClock.advanceTimeBy(800); compose.waitForIdle()
        compose.onRoot().captureRoboImage("$dir/01_heute_tag_gewaehlt.png")
    }
    @Test fun entry() = shot("02_eingabe") {
        EntryScreen(it, data, rememberNavController(), null, false, "Bin heute ziemlich müde, hab seit Mittag Kopfweh und so eine innere Unruhe, so Stärke drei. Ohrensausen")
    }
    @Test fun unrest() = shot("03_unruhe") { UnrestScreen(it, data, rememberNavController()) }
    @Test fun events() = shot("08_ereignisse") { EventsScreen(it, data, rememberNavController()) }
    @Test fun appIcon() = shot("00_app_symbol") {
        androidx.compose.foundation.layout.Row(androidx.compose.ui.Modifier.androidxPadding()) {
            for (shape in listOf(androidx.compose.foundation.shape.CircleShape, androidx.compose.foundation.shape.RoundedCornerShape(28)))
                androidx.compose.foundation.layout.Box(
                    androidx.compose.ui.Modifier.size(160.dp).clip(shape),
                ) {
                    androidx.compose.foundation.Image(androidx.compose.ui.res.painterResource(de.fembiond.app.R.drawable.ic_launcher_background), null, androidx.compose.ui.Modifier.fillMaxSize())
                    androidx.compose.foundation.Image(androidx.compose.ui.res.painterResource(de.fembiond.app.R.drawable.ic_launcher_foreground), null, androidx.compose.ui.Modifier.fillMaxSize())
                }
        }
    }
    @Config(qualifiers = "w412dp-h2400dp-xxhdpi")
    @Test fun about() = shot("13_ueber") { de.fembiond.app.ui.screens.AboutScreen(data, rememberNavController()) }
    @Config(qualifiers = "w412dp-h2400dp-xxhdpi")
    @Test fun guide() = shot("14_anleitung") { de.fembiond.app.ui.screens.GuideScreen(rememberNavController(), "unrest") }
    @Config(qualifiers = "w412dp-h2000dp-xxhdpi")
    @Test fun weekly() = shot("15_wochenrueckblick") { de.fembiond.app.ui.screens.WeeklyReviewScreen(data.copy(today = java.time.LocalDate.of(2026, 11, 22)), rememberNavController()) }
    @Config(qualifiers = "w412dp-h2600dp-xxhdpi")
    @Test fun mrs() = shot("16_mrs") { de.fembiond.app.ui.screens.MrsScreen(it, data, rememberNavController()) }
    @Config(qualifiers = "w412dp-h1600dp-xxhdpi")
    @Test fun searchScreen() = shot("17_suche") { de.fembiond.app.ui.screens.SearchScreen(data, rememberNavController()) }
    @Config(qualifiers = "w412dp-h2800dp-xxhdpi")
    @Test fun knowledge() = shot("18_zyklus_wissen") { de.fembiond.app.ui.screens.KnowledgeScreen(data, rememberNavController()) }
    @Config(qualifiers = "w412dp-h3400dp-xxhdpi")
    @Test fun classification() = shot("20_einordnung") {
        val from = data.today.minusMonths(6)
        val r = de.fembiond.app.domain.Classification.analyze(data.summary, data.occurrences, data.episodes, data.today, from, data.today, 40)
        androidx.compose.foundation.layout.Column(
            androidx.compose.ui.Modifier.padding(16.dp),
            verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(12.dp),
        ) { de.fembiond.app.ui.screens.ClassificationCards(r, de.fembiond.app.domain.Category.entries.toSet()) }
    }
    /** Karten aus den Reitern „Unruhe“ und „Zyklus“: Muster je Zyklustag, Ereignisse, Medikationsvergleich. */
    @Config(qualifiers = "w412dp-h2040dp-xxhdpi")
    @Test fun analysisCards() = shot("22_auswertung_muster") {
        val from = data.periods.minOf { p -> p.start }
        val r = de.fembiond.app.domain.Analytics.analyze(de.fembiond.app.domain.AnalysisInput(
            data.summary, data.occurrences, data.episodes, data.medications, data.gad, from, data.today, events = data.events))
        androidx.compose.foundation.layout.Column(
            androidx.compose.ui.Modifier.padding(16.dp),
            verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(12.dp),
        ) {
            de.fembiond.app.ui.screens.UnrestPatternCard(r.unrestPattern)
            de.fembiond.app.ui.screens.MedicationCompareCard(r.compare)
            SectionCard(title = "Unruhe rund um Ereignisse") { de.fembiond.app.ui.screens.AnticipationChart(r.anticipation) }
        }
    }
    @Config(qualifiers = "w412dp-h3000dp-xxhdpi")
    @Test fun terms() = shot("21_begriffe") { de.fembiond.app.ui.screens.TermsScreen(it, data, rememberNavController()) }
    @Test fun more() = shot("09_mehr") { MoreScreen(data, rememberNavController()) }
    @Test fun export() = shot("10_export") { ExportScreen(it, data, rememberNavController()) }
    @Test fun settings() = shot("11_einstellungen") { SettingsScreen(it, data, rememberNavController()) }
    @Test fun history() = shot("12_historie") { HistoryScreen(it, data, rememberNavController()) }

    // Große Systemschrift (Pixel: Schriftgröße „Groß“)
    @Config(qualifiers = "w412dp-h3000dp-xxhdpi", fontScale = 1.3f)
    @Test fun homeLargeFont() = shot("90_heute_grosse_schrift") { HomeScreen(it, data, rememberNavController()) }
    @Config(qualifiers = "w412dp-h3000dp-xxhdpi", fontScale = 1.3f)
    @Test fun unrestLargeFont() = shot("91_unruhe_grosse_schrift") { UnrestScreen(it, data, rememberNavController()) }
    @Config(qualifiers = "w412dp-h7000dp-xxhdpi", fontScale = 1.3f)
    @Test fun analysisLargeFont() = shot("92_auswertung_grosse_schrift") { AnalysisScreen(data, rememberNavController()) }
    @Config(qualifiers = "w412dp-h3000dp-xxhdpi", fontScale = 1.3f)
    @Test fun dayLargeFont() = shot("93_tag_grosse_schrift") { DayScreen(it, data, rememberNavController(), data.today) }
    @Config(qualifiers = "w412dp-h3000dp-xxhdpi", fontScale = 1.3f)
    @Test fun medsLargeFont() = shot("94_medikation_grosse_schrift") { MedicationScreen(it, data, rememberNavController()) }
    @Config(qualifiers = "w412dp-h3000dp-xxhdpi", fontScale = 1.3f)
    @Test fun eventsLargeFont() = shot("95_ereignisse_grosse_schrift") { EventsScreen(it, data, rememberNavController()) }
    @Test fun calendar() = shot("04_kalender") { CalendarScreen(data, rememberNavController()) }
    @Test fun day() = shot("05_tag") { DayScreen(it, data, rememberNavController(), data.today) }
    @Test fun meds() = shot("07_medikation") { MedicationScreen(it, data, rememberNavController()) }

    /** Dieselbe Behandlung dreimal unterschiedlich eingetragen – die App fasst zusammen und bietet das Zusammenführen an. */
    @Config(qualifiers = "w412dp-h2000dp-xxhdpi")
    @Test fun medsDuplicate() = shot("07_medikation_zusammenfuehren") {
        val m = data.medications[0]
        val meds = listOf(
            m.copy(id = 1, name = "FAMENITA® l", end = data.today.minusDays(40)),
            m.copy(id = 2, name = "Progesteron", start = data.today.minusDays(12), end = data.today.minusDays(1)),
            m.copy(id = 3, name = "Famenita", start = data.today, end = null),
        )
        MedicationScreen(it, data.copy(medications = meds), rememberNavController())
    }

    @Composable
    private fun column(content: @Composable () -> Unit) = androidx.compose.foundation.layout.Column(
        androidx.compose.ui.Modifier.padding(16.dp), verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(12.dp),
    ) { content() }

    private fun daytimeCards(): @Composable (AppViewModel) -> Unit = {
        val t = data.today
        fun ep(back: Long, hour: Int, level: Int = 3) = de.fembiond.app.domain.Episode(time = t.minusDays(back).atTime(hour, 20), durationMinutes = null, level = level,
            symptoms = emptyList(), triggers = emptyList(), helped = emptyList())
        val eps = listOf(ep(2, 5), ep(5, 6), ep(9, 5, 4), ep(14, 7), ep(20, 5, 5), ep(26, 6), ep(31, 4), ep(11, 15), ep(17, 20, 2), ep(23, 10, 2), ep(29, 23), ep(35, 12)) +
            (40L..43L).map { de.fembiond.app.domain.Episode(time = t.minusDays(it).atTime(12, 0), durationMinutes = null, level = 3, symptoms = emptyList(), triggers = emptyList(), helped = emptyList(), backfilled = true) }
        val med = data.medications[0].copy(dose = "200 mg, ab Zyklustag 22 auf 100 mg reduziert")
        val intakes = (1L..6L).map { de.fembiond.app.domain.IntakeRecord(t.minusDays(40 + it * 2), med, de.fembiond.app.domain.IntakeInfo(21 * 60 + 30)) } +
            listOf(3L, 6L, 10L, 15L, 21L).map { de.fembiond.app.domain.IntakeRecord(t.minusDays(it), med, de.fembiond.app.domain.IntakeInfo(1440 + 25, "100 mg")) } +
            listOf(27L, 33L).map { de.fembiond.app.domain.IntakeRecord(t.minusDays(it), med, de.fembiond.app.domain.IntakeInfo(23 * 60 + 20)) } +
            listOf(60L, 62L).map { de.fembiond.app.domain.IntakeRecord(t.minusDays(it), med) }
        column {
            de.fembiond.app.ui.screens.UnrestDaytimeCard(de.fembiond.app.domain.UnrestDaytimes.analyze(eps))
            de.fembiond.app.ui.screens.IntakeEffectsCard(de.fembiond.app.domain.IntakeEffectsAnalysis.analyze(intakes, eps, t.minusDays(90), t))
        }
    }
    /** Reiter „Unruhe“: Tageszeit der Episoden und Unruhe am Tag nach der Einnahme, nach Uhrzeit und Dosis. */
    @Config(qualifiers = "w412dp-h1500dp-xxhdpi")
    @Test fun analysisDaytime() = shot("23_auswertung_tageszeit", content = daytimeCards())
    @Config(qualifiers = "w412dp-h1500dp-xxhdpi")
    @Test fun analysisDaytimeDark() = shot("23_auswertung_tageszeit_dunkel", dark = true, content = daytimeCards())

    /** Einnahme mit Uhrzeit und Tagesdosis, wöchentliches Ergänzungsmittel, Einnahme bei Bedarf, vollständig erfasster Zeitraum. */
    @Config(qualifiers = "w360dp-h1900dp-xhdpi")
    @Test fun intakeSchedules() = shot("24_einnahme_schemata") { vm ->
        val t = data.today
        val med = data.medications[0].copy(dose = "200 mg, ab Zyklustag 22 auf 100 mg reduziert")
        val vitamin = de.fembiond.app.domain.MedicationPhase(50, "Vitamin D", "oral", "20000 IE", de.fembiond.app.domain.ScheduleType.WEEKLY, null, null, t.minusDays(90), null,
            weekdays = setOf(t.minusDays(3).dayOfWeek), supplement = true)
        val magnesium = de.fembiond.app.domain.MedicationPhase(51, "Magnesium", "oral", "300 mg", de.fembiond.app.domain.ScheduleType.AS_NEEDED, null, null, t.minusDays(90), null, supplement = true)
        val meds = listOf(med, vitamin, magnesium)
        val taken = data.intakes + (med.id to t) + (vitamin.id to t.minusDays(3)) + (magnesium.id to t.minusDays(1)) + (magnesium.id to t.minusDays(4))
        val info = mapOf((med.id to t) to de.fembiond.app.domain.IntakeInfo(22 * 60 + 40, "100 mg"), (med.id to t.minusDays(1)) to de.fembiond.app.domain.IntakeInfo(1440 + 20))
        val d = data.copy(medications = meds, intakes = taken, intakeInfo = info,
            completeRanges = listOf(de.fembiond.app.domain.CompleteRange(1, t.minusDays(200), t.minusDays(120))))
        column {
            de.fembiond.app.domain.IntakePlan.overviews(meds, d.summary, taken, t, info = info).forEach { o ->
                de.fembiond.app.ui.screens.IntakeCard(o, t, onDetails = { _, _, _ -> }) { _, _ -> }
            }
            de.fembiond.app.ui.screens.CompleteRangesCard(vm, d)
        }
    }

    private fun dialogShot(name: String, content: @Composable () -> Unit) {
        // Dialogfenster kommen unter Robolectric nicht zur Ruhe – der Dialog wird deshalb als Karte im Inhalt gezeichnet
        compose.setContent {
            FembiondTheme(ThemeMode.LIGHT) {
                androidx.compose.runtime.CompositionLocalProvider(de.fembiond.app.ui.screens.LocalInlineDialogs provides true) { content() }
            }
        }
        compose.waitForIdle(); compose.mainClock.advanceTimeBy(1500); compose.waitForIdle()
        compose.onRoot().captureRoboImage("$dir/$name.png")
    }
    /** Uhrzeit und Dosis einer Einnahme nachtragen – hier kurz nach Mitternacht für den Vorabend. */
    @Config(qualifiers = "w360dp-h760dp-xhdpi")
    @Test fun intakeDetailDialog() = dialogShot("25_einnahme_uhrzeit") {
        val med = data.medications[0].copy(dose = "200 mg, ab Zyklustag 22 auf 100 mg reduziert")
        val y = data.today.minusDays(1)
        de.fembiond.app.ui.screens.IntakeDetailDialog(
            de.fembiond.app.domain.IntakeDay(y, med.displayName(), med, listOf(med.id), info = de.fembiond.app.domain.IntakeInfo(1440 + 20, "100 mg")), onDismiss = {}) { _, _ -> }
    }
    /** Medikation anlegen: wöchentliches Ergänzungsmittel. */
    @Config(qualifiers = "w360dp-h1500dp-xhdpi")
    @Test fun medicationDialogWeekly() = dialogShot("26_medikation_woechentlich") {
        de.fembiond.app.ui.screens.MedicationDialog(
            de.fembiond.app.domain.MedicationPhase(0, "Vitamin D", "oral", "20000 IE", de.fembiond.app.domain.ScheduleType.WEEKLY, null, null, data.today, null,
                weekdays = setOf(java.time.DayOfWeek.SUNDAY), supplement = true),
            "Neue Phase", data.today, emptyList(), null, onDismiss = {}, onDelete = null, onSave = {})
    }
    /** Neuer Begriff: Die Kategorie wird aus dem Wort vorgeschlagen, auch wenn der Reiter „Psyche“ offen war. */
    @Config(qualifiers = "w360dp-h900dp-xhdpi")
    @Test fun newTermCategoryGuess() = dialogShot("27_begriff_kategorie") {
        de.fembiond.app.ui.screens.NewTermDialog(data, "diffuse Gliederschmerzen", de.fembiond.app.domain.Category.MIND, onDismiss = {}, onNew = { _, _ -> }, onMap = { _, _ -> })
    }
    /** Unruhe für einen früheren Tag nachtragen: Tageszeit statt Uhrzeit. */
    @Config(qualifiers = "w360dp-h1300dp-xhdpi")
    @Test fun unrestPastDay() = shot("03_unruhe_nachtragen") { UnrestScreen(it, data, rememberNavController(), day = data.today.minusDays(3)) }

    @Config(qualifiers = "w412dp-h7600dp-xxhdpi")
    @Test fun analysis() = shot("06_auswertung") { AnalysisScreen(data, rememberNavController()) }

    @Config(qualifiers = "w412dp-h5600dp-xxhdpi")
    @Test fun analysisDark() = shot("06_auswertung_dunkel", dark = true) { AnalysisScreen(data, rememberNavController()) }
}
