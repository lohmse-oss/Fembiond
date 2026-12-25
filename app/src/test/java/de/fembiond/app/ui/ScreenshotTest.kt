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

    @Config(qualifiers = "w412dp-h7600dp-xxhdpi")
    @Test fun analysis() = shot("06_auswertung") { AnalysisScreen(data, rememberNavController()) }

    @Config(qualifiers = "w412dp-h5600dp-xxhdpi")
    @Test fun analysisDark() = shot("06_auswertung_dunkel", dark = true) { AnalysisScreen(data, rememberNavController()) }
}
