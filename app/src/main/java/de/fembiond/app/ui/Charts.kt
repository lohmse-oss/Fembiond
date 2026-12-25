package de.fembiond.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.roundToInt

/*
 * Diagramme der Auswertung. Gemeinsame Regeln:
 * – ruhige Achsen: wenige, glatte Werte links, feine durchgezogene Hilfslinien
 * – Daten zuerst: 2-dp-Linien, schmale Säulen mit abgerundetem Ende
 * – Zahlen und Beschriftungen stehen in Textfarbe, nie in der Farbe der Datenreihe
 * – Antippen oder Ziehen zeigt den genauen Wert; für Screenreader gibt es eine Zusammenfassung
 */

private val AXIS_WIDTH = 30.dp
private val PLOT_HEIGHT = 132.dp
private val LABEL_HEIGHT = 18.dp
private val TOP_PAD = 8.dp

/**
 * Farben für Unruhe-Diagramme. Unruhe ist in jedem Diagramm violett, die Panikattacke als höchste Stufe rot.
 * Beide Paare sind auf Unterscheidbarkeit geprüft (auch bei Rot-Grün-Schwäche) – hell auf #FCF0F2, dunkel auf #221B20.
 */
data class ChartColors(val unrest: Color, val panic: Color)

@Composable
fun chartColors(): ChartColors {
    val bg = MaterialTheme.colorScheme.background
    val dark = 0.2126f * bg.red + 0.7152f * bg.green + 0.0722f * bg.blue < 0.3f
    return if (dark) ChartColors(Color(0xFF9B8AE8), Color(0xFFF2685A)) else ChartColors(Color(0xFF7E6BC0), Color(0xFFBA1A1A))
}

/** Glatte Achsenwerte von [min] bis höchstens [max] – höchstens vier Stück. */
fun axisTicks(min: Double, max: Double): List<Double> {
    val range = max - min
    if (range <= 0) return listOf(min)
    val step = listOf(1.0, 2.0, 5.0, 10.0, 20.0, 50.0, 100.0, 200.0, 500.0).firstOrNull { range / it <= 3.0 } ?: range
    return generateSequence(min) { it + step }.takeWhile { it <= max + 1e-9 }.toList()
}

private fun tickText(v: Double): String = if (abs(v - v.roundToInt()) < 1e-9) v.roundToInt().toString() else v.fmt1()

/** Welche Beschriftungen der x-Achse gezeigt werden: Anfang, Mitte, Ende – nie alle. */
private fun xLabelIndices(n: Int): List<Int> = when {
    n <= 0 -> emptyList()
    n == 1 -> listOf(0)
    n < 7 -> listOf(0, n - 1)
    else -> listOf(0, (n - 1) / 2, n - 1)
}

private class PlotArea(val left: Float, val top: Float, val right: Float, val bottom: Float) {
    val width get() = right - left
    val height get() = bottom - top
}

private fun DrawScope.plotArea(): PlotArea =
    PlotArea(AXIS_WIDTH.toPx(), TOP_PAD.toPx(), size.width - 6.dp.toPx(), size.height - LABEL_HEIGHT.toPx())

private fun DrawScope.drawAxes(
    area: PlotArea, ticks: List<Double>, minY: Double, maxY: Double, grid: Color, tm: TextMeasurer, style: TextStyle,
) {
    ticks.forEach { t ->
        val y = area.bottom - ((t - minY) / (maxY - minY)).toFloat() * area.height
        drawLine(grid, Offset(area.left, y), Offset(area.right, y), strokeWidth = 1.dp.toPx())
        val layout = tm.measure(tickText(t), style)
        drawText(layout, topLeft = Offset(area.left - layout.size.width - 6.dp.toPx(), y - layout.size.height / 2f))
    }
}

private fun DrawScope.drawXLabels(area: PlotArea, labels: List<String>, x: (Int) -> Float, tm: TextMeasurer, style: TextStyle, all: Boolean = false) {
    val idx = if (all) labels.indices.toList() else xLabelIndices(labels.size)
    idx.forEach { i ->
        val layout = tm.measure(labels[i], style, overflow = TextOverflow.Clip, maxLines = 1)
        val w = layout.size.width
        val left = (x(i) - w / 2f).coerceIn(area.left - 4.dp.toPx(), (size.width - w).coerceAtLeast(0f))
        drawText(layout, topLeft = Offset(left, area.bottom + 4.dp.toPx()))
    }
}

/** Kopfzeile eines Diagramms: Titel links, rechts der zuletzt gemessene oder der angetippte Wert. */
@Composable
private fun ChartHeader(title: String?, detail: String?) {
    if (title == null && detail == null) return
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
        Text(title.orEmpty(), style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f).padding(end = 8.dp))
        if (detail != null) Text(detail, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
    }
}

private fun Modifier.selectByTouch(count: Int, position: (Int) -> Float, onSelect: (Int?) -> Unit): Modifier =
    if (count == 0) this else this
        .pointerInput(count) {
            detectTapGestures { o -> onSelect((0 until count).minByOrNull { abs(position(it) - o.x) }) }
        }
        .pointerInput(count) {
            detectHorizontalDragGestures(onDragEnd = {}) { change, _ ->
                onSelect((0 until count).minByOrNull { abs(position(it) - change.position.x) })
            }
        }

/**
 * Liniendiagramm für einen Verlauf. null-Werte erzeugen Lücken (z. B. Wochen ohne Einträge).
 * Antippen oder waagerecht ziehen zeigt den Wert eines Punktes.
 */
@Composable
fun LineChart(
    values: List<Double?>,
    labels: List<String>,
    minY: Double,
    maxY: Double,
    color: Color,
    modifier: Modifier = Modifier,
    title: String? = null,
    format: (Double) -> String = { it.fmt1() },
    surface: Color = MaterialTheme.colorScheme.surfaceContainerLow,
    /** Für selten erhobene Werte (z. B. Fragebögen alle paar Wochen): Punkte über Lücken hinweg verbinden. */
    connectGaps: Boolean = false,
) {
    val grid = MaterialTheme.colorScheme.outlineVariant
    val ink = MaterialTheme.colorScheme.onSurface
    val axisStyle = MaterialTheme.typography.labelSmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant)
    val tm = rememberTextMeasurer()
    var selected by remember(values) { mutableStateOf<Int?>(null) }
    val n = values.size
    val lastIdx = values.indexOfLast { it != null }
    val known = values.filterNotNull()
    val ticks = remember(minY, maxY) { axisTicks(minY, maxY) }
    val shown = selected?.takeIf { values.getOrNull(it) != null } ?: lastIdx.takeIf { it >= 0 }
    val detail = shown?.let { i -> (if (selected == null) "zuletzt " else "") + format(values[i]!!) + labels.getOrNull(i)?.let { " · $it" }.orEmpty() }
    val summary = if (known.isEmpty()) "${title ?: "Verlauf"}: keine Werte" else
        "${title ?: "Verlauf"}: ${known.size} Werte von ${labels.firstOrNull().orEmpty()} bis ${labels.lastOrNull().orEmpty()}, " +
            "zuletzt ${format(values[lastIdx]!!)}, niedrigster ${format(known.min())}, höchster ${format(known.max())}"

    var areaLeft by remember { mutableStateOf(0f) }
    var areaWidth by remember { mutableStateOf(1f) }
    fun xAt(i: Int) = if (n <= 1) areaLeft + areaWidth / 2f else areaLeft + areaWidth * i / (n - 1)

    Column(modifier.semantics(mergeDescendants = true) { contentDescription = summary }, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        ChartHeader(title, detail)
        Canvas(
            Modifier.fillMaxWidth().height(PLOT_HEIGHT + LABEL_HEIGHT)
                .selectByTouch(n, ::xAt) { i -> selected = i?.let { c -> values.indices.filter { values[it] != null }.minByOrNull { abs(it - c) } } },
        ) {
            val area = plotArea()
            areaLeft = area.left
            areaWidth = area.width
            if (n == 0) return@Canvas
            fun y(v: Double) = area.bottom - ((v - minY) / (maxY - minY)).toFloat().coerceIn(0f, 1f) * area.height
            drawAxes(area, ticks, minY, maxY, grid, tm, axisStyle)

            // Zusammenhängende Abschnitte: Fläche als zarte Tönung, darüber die Linie
            val runs = mutableListOf<MutableList<Offset>>()
            values.forEachIndexed { i, v ->
                if (v == null) return@forEachIndexed
                val p = Offset(xAt(i), y(v))
                if (runs.isNotEmpty() && (connectGaps || (i > 0 && values[i - 1] != null))) runs.last() += p else runs += mutableListOf(p)
            }
            runs.forEach { run ->
                if (run.size >= 2) {
                    val fill = Path().apply {
                        moveTo(run.first().x, area.bottom)
                        run.forEach { lineTo(it.x, it.y) }
                        lineTo(run.last().x, area.bottom)
                        close()
                    }
                    if (!connectGaps) drawPath(fill, color.copy(alpha = 0.10f))
                    val line = Path().apply { moveTo(run.first().x, run.first().y); run.drop(1).forEach { lineTo(it.x, it.y) } }
                    drawPath(line, color, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                }
            }
            fun marker(p: Offset, r: Dp) {
                drawCircle(surface, r.toPx() + 2.dp.toPx(), p)
                drawCircle(color, r.toPx(), p)
            }
            // Punkte: bei wenigen Werten alle, sonst nur einzeln stehende – der letzte Wert ist immer betont
            val sparse = known.size <= 14
            runs.forEach { run -> if (sparse || connectGaps || run.size == 1) run.forEach { marker(it, 3.dp) } }
            if (lastIdx >= 0) marker(Offset(xAt(lastIdx), y(values[lastIdx]!!)), 4.dp)
            selected?.let { i ->
                val v = values.getOrNull(i) ?: return@let
                drawLine(ink.copy(alpha = 0.35f), Offset(xAt(i), area.top), Offset(xAt(i), area.bottom), strokeWidth = 1.dp.toPx())
                marker(Offset(xAt(i), y(v)), 5.dp)
            }
            drawXLabels(area, labels, ::xAt, tm, axisStyle)
        }
    }
}

/** Eine Säule mit unterem Teil [base] und oberem, gesondert gefärbtem Teil [top] (z. B. Panikattacken). */
data class ColumnValue(val base: Int, val top: Int = 0) {
    val total: Int get() = base + top
}

private fun DrawScope.column(left: Float, width: Float, top: Float, bottom: Float, color: Color, roundTop: Boolean) {
    if (bottom - top <= 0f) return
    val r = if (roundTop) minOf(4.dp.toPx(), width / 2f, bottom - top) else 0f
    val path = Path().apply {
        addRoundRect(RoundRect(Rect(left, top, left + width, bottom), topLeft = CornerRadius(r), topRight = CornerRadius(r)))
    }
    drawPath(path, color)
}

/**
 * Säulendiagramm für Anzahlen je Zeitabschnitt. null = Abschnitt ohne Einträge (Lücke).
 * Der obere Teil einer Säule ([ColumnValue.top]) wird in [topColor] gezeichnet und in der Legende benannt.
 */
@Composable
fun ColumnChart(
    values: List<ColumnValue?>,
    labels: List<String>,
    color: Color,
    modifier: Modifier = Modifier,
    title: String? = null,
    topColor: Color = chartColors().panic,
    baseLabel: String = "",
    topLabel: String = "",
    unit: (Int) -> String = { "$it" },
    surface: Color = MaterialTheme.colorScheme.surfaceContainerLow,
    /** Jede Säule beschriften – für wenige, benannte Kategorien statt einer Zeitachse. */
    allLabels: Boolean = false,
) {
    val grid = MaterialTheme.colorScheme.outlineVariant
    val ink = MaterialTheme.colorScheme.onSurface
    val axisStyle = MaterialTheme.typography.labelSmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant)
    val tm = rememberTextMeasurer()
    var selected by remember(values) { mutableStateOf<Int?>(null) }
    val n = values.size
    val hasTop = values.any { (it?.top ?: 0) > 0 }
    val maxValue = (values.maxOfOrNull { it?.total ?: 0 } ?: 0).coerceAtLeast(2)
    val maxY = (if (maxValue % 2 == 0) maxValue else maxValue + 1).toDouble()
    val ticks = remember(maxY) { axisTicks(0.0, maxY) }
    val tracked = values.filterNotNull()
    val detail = selected?.let { i ->
        val v = values.getOrNull(i)
        labels.getOrNull(i).orEmpty() + ": " + when {
            v == null -> "keine Einträge"
            hasTop && v.top > 0 -> "${unit(v.total)}, davon ${v.top}× $topLabel"
            else -> unit(v.total)
        }
    } ?: tracked.takeIf { it.isNotEmpty() }?.let { "insgesamt ${unit(it.sumOf { v -> v.total })}" }
    val summary = "${title ?: "Anzahl"}: ${tracked.size} Abschnitte mit Einträgen, insgesamt ${tracked.sumOf { it.total }}" +
        (if (hasTop) ", davon ${tracked.sumOf { it.top }} $topLabel" else "") + ", höchster Wert ${tracked.maxOfOrNull { it.total } ?: 0}"

    var areaLeft by remember { mutableStateOf(0f) }
    var areaWidth by remember { mutableStateOf(1f) }
    fun xAt(i: Int) = areaLeft + areaWidth * (i + 0.5f) / n.coerceAtLeast(1)

    Column(modifier.semantics(mergeDescendants = true) { contentDescription = summary }, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        ChartHeader(title, detail)
        Canvas(Modifier.fillMaxWidth().height(PLOT_HEIGHT + LABEL_HEIGHT).selectByTouch(n, ::xAt) { selected = if (selected == it) null else it }) {
            val area = plotArea()
            areaLeft = area.left
            areaWidth = area.width
            if (n == 0) return@Canvas
            drawAxes(area, ticks, 0.0, maxY, grid, tm, axisStyle)
            val slot = area.width / n
            val w = minOf(24.dp.toPx(), slot * 0.62f).coerceAtLeast(2f)
            val gap = 2.dp.toPx()
            fun y(v: Int) = area.bottom - (v / maxY).toFloat() * area.height
            values.forEachIndexed { i, v ->
                val left = xAt(i) - w / 2f
                if (v == null) return@forEachIndexed
                val dim = selected != null && selected != i
                val c = if (dim) color.copy(alpha = 0.45f) else color
                val t = if (dim) topColor.copy(alpha = 0.45f) else topColor
                if (v.top > 0 && v.base > 0) {
                    column(left, w, y(v.base), area.bottom, c, roundTop = false)
                    column(left, w, y(v.total), y(v.base) - gap, t, roundTop = true)
                } else if (v.top > 0) column(left, w, y(v.total), area.bottom, t, roundTop = true)
                else if (v.base > 0) column(left, w, y(v.base), area.bottom, c, roundTop = true)
                else drawLine(ink.copy(alpha = 0.35f), Offset(left, area.bottom), Offset(left + w, area.bottom), strokeWidth = 2.dp.toPx())
            }
            drawXLabels(area, labels, ::xAt, tm, axisStyle, all = allLabels)
        }
        if (hasTop) ChartLegend(listOf(color to baseLabel, topColor to topLabel))
    }
}

/** Legende – nur nötig, wenn ein Diagramm mehr als eine Datenreihe zeigt. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ChartLegend(items: List<Pair<Color, String>>, modifier: Modifier = Modifier) {
    FlowRow(modifier, horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        items.forEach { (c, label) ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(10.dp).clip(RoundedCornerShape(3.dp)).background(c))
                Spacer(Modifier.width(6.dp))
                Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/**
 * Säulen je Zyklustag (1 … n). [highlight] markiert Abschnitte (von–bis), die hinterlegt und kräftig gezeichnet werden;
 * die übrigen Säulen treten zurück.
 */
@Composable
fun CycleDayChart(
    counts: List<Int>,
    maxCount: Int,
    highlight: List<IntRange>,
    color: Color,
    modifier: Modifier = Modifier,
    title: String? = null,
    describe: (day: Int, count: Int) -> String,
    summary: String,
) {
    val grid = MaterialTheme.colorScheme.outlineVariant
    val ink = MaterialTheme.colorScheme.onSurface
    val axisStyle = MaterialTheme.typography.labelSmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant)
    val tm = rememberTextMeasurer()
    var selected by remember(counts) { mutableStateOf<Int?>(null) }
    val n = counts.size
    val top = maxCount.coerceAtLeast(2)
    val maxY = (if (top % 2 == 0) top else top + 1).toDouble()
    val ticks = remember(maxY) { axisTicks(0.0, maxY) }
    var areaLeft by remember { mutableStateOf(0f) }
    var areaWidth by remember { mutableStateOf(1f) }
    fun xAt(i: Int) = areaLeft + areaWidth * (i + 0.5f) / n.coerceAtLeast(1)

    Column(modifier.semantics(mergeDescendants = true) { contentDescription = summary }, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        ChartHeader(title, selected?.let { describe(it + 1, counts[it]) })
        Canvas(Modifier.fillMaxWidth().height(PLOT_HEIGHT + LABEL_HEIGHT).selectByTouch(n, ::xAt) { selected = if (selected == it) null else it }) {
            val area = plotArea()
            areaLeft = area.left
            areaWidth = area.width
            if (n == 0) return@Canvas
            val slot = area.width / n
            highlight.forEach { r ->
                val l = area.left + slot * (r.first - 1)
                val rgt = area.left + slot * r.last
                drawRoundRect(color.copy(alpha = 0.10f), Offset(l, area.top), Size(rgt - l, area.height), CornerRadius(6.dp.toPx()))
            }
            drawAxes(area, ticks, 0.0, maxY, grid, tm, axisStyle)
            val w = minOf(24.dp.toPx(), slot * 0.66f).coerceAtLeast(2f)
            counts.forEachIndexed { i, c ->
                if (c <= 0) return@forEachIndexed
                val strong = highlight.any { (i + 1) in it }
                val alpha = when { selected == i -> 1f; selected != null -> 0.35f; strong -> 1f; else -> 0.45f }
                column(xAt(i) - w / 2f, w, area.bottom - (c / maxY).toFloat() * area.height, area.bottom, color.copy(alpha = alpha), roundTop = true)
            }
            selected?.let { i -> drawLine(ink.copy(alpha = 0.35f), Offset(xAt(i), area.top), Offset(xAt(i), area.bottom), strokeWidth = 1.dp.toPx()) }
            listOf(1, 7, 14, 21, 28, 35).filter { it <= n }.forEach { d ->
                val layout = tm.measure("$d", axisStyle)
                drawText(layout, topLeft = Offset(xAt(d - 1) - layout.size.width / 2f, area.bottom + 4.dp.toPx()))
            }
        }
    }
}

/** Kennzahl als Kachel: große Zahl, darunter was sie bedeutet. */
@Composable
fun RowScope.StatTile(value: String, label: String, sub: String? = null) {
    Column(
        Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.surfaceContainerLow)
            .padding(horizontal = 12.dp, vertical = 12.dp)
            .semantics(mergeDescendants = true) { contentDescription = "$label: $value" + (sub?.let { ", $it" } ?: "") },
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(value, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold, maxLines = 1)
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (sub != null) Text(sub, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Eine Zeile im Gruppenvergleich. */
data class CompareRow(val label: String, val value: Double?, val text: String, val emphasis: Emphasis)

enum class Emphasis { BASELINE, MAIN, DETAIL }

/**
 * Vergleicht eine Kennzahl zwischen Gruppen (z. B. ohne und mit Medikation) als waagerechte Balken auf gemeinsamer Skala.
 * Jede Zeile ist direkt beschriftet – die Farbe trägt keine Bedeutung allein.
 */
@Composable
fun CompareBars(title: String, rows: List<CompareRow>, max: Double, modifier: Modifier = Modifier, hint: String? = null) {
    val base = MaterialTheme.colorScheme.outline
    val main = MaterialTheme.colorScheme.primary
    val track = MaterialTheme.colorScheme.surfaceContainerHighest
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(title, style = MaterialTheme.typography.labelLarge)
        rows.forEach { r ->
            val color = when (r.emphasis) { Emphasis.BASELINE -> base; Emphasis.MAIN -> main; Emphasis.DETAIL -> main.copy(alpha = 0.55f) }
            Column(Modifier.padding(start = if (r.emphasis == Emphasis.DETAIL) 12.dp else 0.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(r.label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(end = 8.dp))
                    Text(r.text, style = MaterialTheme.typography.labelLarge, maxLines = 1, softWrap = false)
                }
                Box(Modifier.padding(top = 3.dp).fillMaxWidth().height(8.dp).clip(RoundedCornerShape(topEnd = 4.dp, bottomEnd = 4.dp)).background(track)) {
                    if (r.value != null && max > 0) Box(
                        Modifier.fillMaxWidth((r.value / max).toFloat().coerceIn(0.01f, 1f)).height(8.dp)
                            .clip(RoundedCornerShape(topEnd = 4.dp, bottomEnd = 4.dp)).background(color)
                    )
                }
            }
        }
        if (hint != null) Text(hint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Glatte Obergrenze für eine Balkenskala. */
fun niceMax(v: Double): Double = when {
    v <= 1 -> 1.0
    v <= 5 -> ceil(v)
    v <= 10 -> ceil(v / 2) * 2
    else -> ceil(v / 5) * 5
}
