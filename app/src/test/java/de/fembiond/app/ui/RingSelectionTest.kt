package de.fembiond.app.ui

import android.app.Application
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.click
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.navigation.compose.rememberNavController
import de.fembiond.app.data.ThemeMode
import de.fembiond.app.domain.IntakeDay
import de.fembiond.app.domain.IntakePlan
import de.fembiond.app.ui.screens.DayPeek
import de.fembiond.app.ui.screens.IntakeCard
import de.fembiond.app.ui.theme.FembiondTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.math.cos
import kotlin.math.sin

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w320dp-h640dp-xhdpi", application = Application::class)
class RingSelectionTest {
    @get:Rule val compose = createComposeRule()
    private val data = SampleData.build()

    /** Punkt auf dem Ring für Zyklustag [day], [at] = Anteil des Radius (1 = Mitte des gezeichneten Rings). */
    private fun point(size: Float, total: Int, day: Int, at: Float = 1f): Offset {
        val stroke = size * 0.075f
        val r = (size / 2f - stroke * 1.6f) * at
        val a = Math.toRadians((-90f + (day - 0.5f) * 360f / total).toDouble())
        return Offset(size / 2f + (r * cos(a)).toFloat(), size / 2f + (r * sin(a)).toFloat())
    }

    @Test
    fun hitAreaIsWiderThanTheDrawnRing() {
        val size = 500f
        for (day in listOf(1, 7, 14, 21, 28)) {
            assertEquals(day, ringDayAt(point(size, 28, day), size, size, 28, false))
            // knapp innerhalb und am äußeren Rand – vorher ging beides ins Leere
            assertEquals(day, ringDayAt(point(size, 28, day, 0.7f), size, size, 28, false))
            assertEquals(day, ringDayAt(point(size, 28, day, 1.3f), size, size, 28, false))
        }
        // die Mitte (Zyklustag, Phase) bleibt frei
        assertNull(ringDayAt(point(size, 28, 7, 0.3f), size, size, 28, false))
        assertNull(ringDayAt(Offset(size / 2f, size / 2f), size, size, 28, true))
        // beim Ziehen zählt nur die Richtung
        assertEquals(7, ringDayAt(point(size, 28, 7, 0.3f), size, size, 28, true))
    }

    @Test
    fun tapSelectsAndLongPressDragScrubsAlongTheRing() {
        var selected by mutableStateOf<Int?>(null)
        val state = data.summary.current!!
        val total = maxOf(state.expectedLength, state.cycleDay)
        compose.setContent {
            FembiondTheme(ThemeMode.LIGHT) {
                CycleRing(state, emptySet(), Modifier.size(280.dp), selectedDay = selected,
                    onDayTap = { selected = if (selected == it) null else it }, onDayScrub = { selected = it }) {}
            }
        }
        compose.mainClock.advanceTimeBy(1500)
        compose.onNodeWithTag("cycleRing").performTouchInput { click(point(width.toFloat(), total, 5)) }
        compose.runOnIdle { assertEquals(5, selected) }
        // derselbe Tag noch einmal: Auswahl aufheben
        compose.onNodeWithTag("cycleRing").performTouchInput { click(point(width.toFloat(), total, 5)) }
        compose.runOnIdle { assertNull(selected) }
        // lange drücken und ziehen: die Auswahl folgt dem Finger und bleibt nach dem Loslassen stehen
        compose.onNodeWithTag("cycleRing").performTouchInput {
            down(point(width.toFloat(), total, 5)); advanceEventTime(viewConfiguration.longPressTimeoutMillis + 100)
            moveTo(point(width.toFloat(), total, 6)); moveTo(point(width.toFloat(), total, 8)); up()
        }
        compose.runOnIdle { assertEquals(8, selected) }
        // ein normaler Tipp funktioniert danach wieder
        compose.onNodeWithTag("cycleRing").performTouchInput { click(point(width.toFloat(), total, 3)) }
        compose.runOnIdle { assertEquals(3, selected) }
    }

    @Test
    fun dayPeekStepsDayByDayAndTicksTheShownDay() {
        val state = data.summary.current!!
        val yesterdayDay = state.cycleDay - 1
        var day by mutableStateOf(yesterdayDay + 1)
        val calls = mutableListOf<Pair<IntakeDay, Boolean>>()
        compose.setContent {
            FembiondTheme(ThemeMode.LIGHT) {
                DayPeek(data, state.cycleStart.plusDays(day - 1L), day, rememberNavController(),
                    onPrev = { day-- }, onNext = { day++ }, onIntake = { d, t -> calls += d to t }) {}
            }
        }
        compose.onNodeWithContentDescription("Einen Tag zurück").performClick()
        compose.runOnIdle { assertEquals(yesterdayDay, day) }
        val yesterday = data.today.minusDays(1)
        val expected = IntakePlan.dueOn(data.medications, data.summary, data.intakes, yesterday).single()
        compose.onNodeWithText(if (expected.taken) "Gestern eingenommen" else "Gestern noch offen").performClick()
        compose.runOnIdle {
            assertEquals(1, calls.size)
            assertEquals(yesterday, calls[0].first.date)
            assertEquals(!expected.taken, calls[0].second)
        }
    }

    @Test
    fun weekStripBackfillsYesterdayWithOneTap() {
        // gestern nicht abgehakt
        val yesterday = data.today.minusDays(1)
        val intakes = data.intakes.filter { it.second != yesterday }.toSet()
        val calls = mutableListOf<Pair<IntakeDay, Boolean>>()
        compose.setContent {
            FembiondTheme(ThemeMode.LIGHT) {
                Column { IntakePlan.overviews(data.medications, data.summary, intakes, data.today).forEach { o -> IntakeCard(o, data.today) { d, t -> calls += d to t } } }
            }
        }
        compose.onNodeWithContentDescription("${yesterday.weekdayLong()}: offen").assertIsOff()
        compose.onNodeWithText("Gestern eingenommen").performClick()
        compose.onNodeWithContentDescription("${yesterday.weekdayLong()}: offen").performClick()
        compose.runOnIdle {
            assertEquals(listOf(yesterday, yesterday), calls.map { it.first.date })
            assertEquals(listOf(true, true), calls.map { it.second })
        }
        compose.onNodeWithContentDescription("${data.today.minusDays(2).weekdayLong()}: eingenommen").assertIsOn()
    }
}
