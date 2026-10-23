package com.example.expensetracker.ui.components

import com.example.expensetracker.theme.TextSize
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import com.example.expensetracker.theme.LocalDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.sp
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * Chart colours. Categorical slots are a validated reference palette (colour-blind safe in this
 * fixed order for adjacent marks, checked separately for the light and dark surfaces). Income and
 * expense keep the app's blue/red convention; that pair also passes in both modes.
 */
object ChartColors {
    private val lightSlots = listOf(0xFF2A78D6, 0xFFEB6834, 0xFF1BAF7A, 0xFFEDA100, 0xFFE87BA4, 0xFF008300, 0xFF6250D6, 0xFFE34948)
    private val darkSlots = listOf(0xFF3987E5, 0xFFD95926, 0xFF199E70, 0xFFC98500, 0xFFD55181, 0xFF008300, 0xFF9085E9, 0xFFE66767)

    /** Swatches offered when the user picks a category colour (light-mode steps; stored as ARGB). */
    val swatches: List<Int> = lightSlots.map { it.toInt() } + listOf(
        0xFF256ABF, 0xFFC94D1C, 0xFF0F8A5F, 0xFF8A5A00, 0xFFB8467A, 0xFF7A7A72,
    ).map { it.toInt() }

    @Composable
    fun categorical(): List<Color> = (if (LocalDarkTheme.current) darkSlots else lightSlots).map { Color(it) }

    @Composable
    fun income() = if (LocalDarkTheme.current) Color(0xFF3987E5) else Color(0xFF2A78D6)

    @Composable
    fun expense() = if (LocalDarkTheme.current) Color(0xFFE66767) else Color(0xFFE34948)

    /** "Other" and reference marks: neutral, never a series hue. */
    @Composable
    fun neutral() = if (LocalDarkTheme.current) Color(0xFF8A8984) else Color(0xFF9A9993)

    @Composable
    fun grid() = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f)

    @Composable
    fun axisText() = MaterialTheme.colorScheme.onSurfaceVariant
}

/**
 * The donut with each slice's category icon and share placed around the ring, at the middle of
 * its slice. Uses the same slices, colours and tap behaviour as [DonutChart].
 */
@Composable
fun IconRingChart(
    slices: List<ChartSlice>,
    centerTitle: String,
    formatValue: (Long) -> String,
    modifier: Modifier = Modifier,
) {
    val total = slices.sumOf { it.value }
    if (total <= 0) return
    // Up to two lines of name plus one of %, scaled with the text size setting.
    val fontScale = LocalDensity.current.fontScale
    val slot = 48f * fontScale
    val firstLine = 9f * fontScale // middle of the name's first line, where the leader line ends
    BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
        val width = maxWidth.value
        val height = maxHeight.value
        val side = min(width, height)
        val ring = side * 0.27f // outer radius of the donut, in dp; a little smaller leaves room for names
        val cx = width / 2f
        val cy = height / 2f
        // Labels sit in the free space left and right of the ring, never on top of it.
        val gap = 18f
        val labelWidth = (width / 2f - ring - gap - 4f).coerceAtLeast(48f)
        val angles = run {
            var start = 0f
            slices.map { s ->
                val sweep = s.value.toFloat() / total * 360f
                // Middle of the slice, measured clockwise from 12 o'clock like the chart itself.
                Math.toRadians((start + sweep / 2f - 90f).toDouble()).also { start += sweep }
            }
        }
        // Each side's labels start level with their slice, then are pushed apart so none overlap.
        val labelTop = FloatArray(slices.size)
        for (right in listOf(true, false)) {
            val onSide = slices.indices.filter { (cos(angles[it]) >= 0) == right }
                .sortedBy { sin(angles[it]) }
            val ys = onSide.map { i -> cy + (ring + 14f) * sin(angles[i]).toFloat() - firstLine }.toMutableList()
            for (k in 1 until ys.size) ys[k] = max(ys[k], ys[k - 1] + slot)
            if (ys.isNotEmpty()) ys[ys.lastIndex] = min(ys.last(), height - slot)
            for (k in ys.lastIndex - 1 downTo 0) ys[k] = min(ys[k], ys[k + 1] - slot)
            for (k in ys.indices) ys[k] = max(ys[k], if (k == 0) 0f else ys[k - 1] + slot)
            onSide.forEachIndexed { k, i -> labelTop[i] = ys[k] }
        }
        // Leader line in the slice colour: out of the ring, then across to its label.
        Canvas(Modifier.matchParentSize()) {
            slices.forEachIndexed { i, s ->
                val a = angles[i]
                val right = cos(a) >= 0
                val from = Offset((cx + (ring + 1f) * cos(a)).toFloat().dp.toPx(), (cy + (ring + 1f) * sin(a)).toFloat().dp.toPx())
                val elbow = Offset((cx + (ring + 9f) * cos(a)).toFloat().dp.toPx(), (cy + (ring + 9f) * sin(a)).toFloat().dp.toPx())
                val labelY = (labelTop[i] + firstLine).dp.toPx()
                val end = Offset((if (right) cx + ring + gap - 3f else cx - ring - gap + 3f).dp.toPx(), labelY)
                val path = Path().apply {
                    moveTo(from.x, from.y)
                    lineTo(elbow.x, elbow.y)
                    lineTo(end.x, end.y)
                }
                drawPath(path, s.color, style = Stroke(width = 1.5.dp.toPx(), cap = StrokeCap.Round))
            }
        }
        DonutChart(slices, centerTitle, formatValue, Modifier.size((ring * 2f).dp))
        slices.forEachIndexed { i, s ->
            val right = cos(angles[i]) >= 0
            Column(
                Modifier.align(Alignment.TopStart)
                    .offset(x = (if (right) cx + ring + gap else cx - ring - gap - labelWidth).dp, y = labelTop[i].dp)
                    .width(labelWidth.dp),
                horizontalAlignment = if (right) Alignment.Start else Alignment.End,
            ) {
                Text(
                    listOf(s.icon, s.label).filter { it.isNotBlank() }.joinToString(" "),
                    fontSize = TextSize.caption, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text("${(s.value * 1000 / total + 5) / 10}%", fontSize = TextSize.caption, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

data class ChartSlice(val label: String, val value: Long, val color: Color, val icon: String = "")

data class BarSeries(val name: String, val color: Color, val values: List<Long>)

data class LineSeries(val name: String, val color: Color, val values: List<Long?>, val dashed: Boolean = false)

data class DivergingItem(val label: String, val value: Long)

/** Legend row: a small colour swatch beside text in the normal ink colour (never the series colour). */
@Composable
fun ChartLegend(items: List<Pair<String, Color>>, modifier: Modifier = Modifier) {
    FlowRowCompat(modifier) {
        items.forEach { (label, color) ->
            Row(Modifier.padding(end = 16.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(10.dp).background(color, RoundedCornerShape(2.dp)))
                Text(label, fontSize = TextSize.caption, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.padding(start = 6.dp))
            }
        }
    }
}

/** Minimal wrapping row (avoids depending on the experimental FlowRow API). */
@Composable
private fun FlowRowCompat(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    androidx.compose.ui.layout.Layout(content, modifier) { measurables, constraints ->
        val placeables = measurables.map { it.measure(constraints.copy(minWidth = 0)) }
        var x = 0
        var y = 0
        var rowHeight = 0
        val positions = placeables.map { p ->
            if (x + p.width > constraints.maxWidth && x > 0) {
                x = 0
                y += rowHeight
                rowHeight = 0
            }
            val pos = x to y
            x += p.width
            rowHeight = max(rowHeight, p.height)
            pos
        }
        layout(constraints.maxWidth, y + rowHeight) {
            placeables.forEachIndexed { i, p -> p.place(positions[i].first, positions[i].second) }
        }
    }
}

/** Value readout shown above a chart for the tapped mark (the touch version of a hover tooltip). */
@Composable
private fun Readout(text: String?) {
    Text(
        text ?: " ",
        fontSize = TextSize.body,
        fontWeight = FontWeight.Medium,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp),
    )
}

/**
 * Donut with a 2dp surface gap between slices and the total (or the tapped slice) in the centre.
 */
@Composable
fun DonutChart(
    slices: List<ChartSlice>,
    centerTitle: String,
    formatValue: (Long) -> String,
    modifier: Modifier = Modifier,
) {
    val total = slices.sumOf { it.value }
    if (total <= 0) return
    var selected by remember(slices) { mutableStateOf<Int?>(null) }
    val surface = MaterialTheme.colorScheme.surface
    val summary = slices.joinToString { "${it.label} ${formatValue(it.value)}" }

    Box(modifier.semantics { contentDescription = "$centerTitle ${formatValue(total)}. $summary" }, contentAlignment = Alignment.Center) {
        Canvas(
            Modifier
                .fillMaxSize()
                .pointerInput(slices) {
                    detectTapGestures { tap ->
                        val c = Offset(size.width / 2f, size.height / 2f)
                        val dx = tap.x - c.x
                        val dy = tap.y - c.y
                        val r = min(size.width, size.height) / 2f
                        if (sqrt(dx * dx + dy * dy) !in (r * 0.55f)..r) {
                            selected = null
                            return@detectTapGestures
                        }
                        // Angle measured clockwise from 12 o'clock.
                        var angle = Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())).toFloat() + 90f
                        if (angle < 0) angle += 360f
                        var acc = 0f
                        selected = slices.indexOfFirst { s ->
                            acc += s.value.toFloat() / total * 360f
                            angle <= acc
                        }.takeIf { it >= 0 }
                    }
                },
        ) {
            val stroke = size.minDimension * 0.18f
            val arcSize = Size(size.minDimension - stroke, size.minDimension - stroke)
            val topLeft = Offset((size.width - arcSize.width) / 2f, (size.height - arcSize.height) / 2f)
            var start = -90f
            slices.forEachIndexed { i, s ->
                val sweep = s.value.toFloat() / total * 360f
                val grow = if (selected == i) stroke * 0.15f else 0f
                drawArc(
                    color = s.color,
                    startAngle = start,
                    sweepAngle = sweep,
                    useCenter = false,
                    topLeft = topLeft - Offset(grow / 2, grow / 2),
                    size = Size(arcSize.width + grow, arcSize.height + grow),
                    style = Stroke(width = stroke + grow),
                )
                // 2dp surface gap at each slice boundary.
                if (slices.size > 1) {
                    drawArc(surface, start - 0.6f, 1.2f, false, topLeft, arcSize, style = Stroke(width = stroke + grow + 2f))
                }
                start += sweep
            }
        }
        val s = selected?.let(slices::getOrNull)
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(s?.label ?: centerTitle, fontSize = TextSize.body, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
            Text(formatValue(s?.value ?: total), fontSize = TextSize.title, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
            if (s != null) {
                Text("${(s.value * 1000 / total + 5) / 10}%", fontSize = TextSize.caption, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/** Rounded "nice" axis maximum and step for [maxValue] with about [ticks] gridlines. */
internal fun niceAxis(maxValue: Long, ticks: Int = 4): Pair<Long, Long> {
    if (maxValue <= 0) return 1L to 1L
    val raw = maxValue.toDouble() / ticks
    val magnitude = 10.0.pow(floor(log10(raw)))
    val step = listOf(1.0, 2.0, 2.5, 5.0, 10.0).map { it * magnitude }.first { it >= raw }
    val niceStep = max(1L, ceil(step).toLong())
    return niceStep * ceil(maxValue.toDouble() / niceStep).toLong() to niceStep
}

/** Draws horizontal gridlines with value labels; returns the plot's left edge. */
private fun DrawScope.drawYAxis(
    axisMax: Long,
    step: Long,
    labelFor: (Long) -> String,
    measurer: androidx.compose.ui.text.TextMeasurer,
    textStyle: TextStyle,
    gridColor: Color,
    bottom: Float,
    top: Float,
): Float {
    val labels = generateSequence(0L) { it + step }.takeWhile { it <= axisMax }.toList()
    val labelWidth = labels.maxOf { measurer.measure(labelFor(it), textStyle).size.width }.toFloat()
    val left = labelWidth + 8.dp.toPx()
    labels.forEach { v ->
        val y = bottom - (bottom - top) * v / axisMax
        drawLine(gridColor, Offset(left, y), Offset(size.width, y), strokeWidth = 1.dp.toPx())
        val layout = measurer.measure(labelFor(v), textStyle)
        drawText(layout, topLeft = Offset(left - 6.dp.toPx() - layout.size.width, y - layout.size.height / 2f))
    }
    return left
}

/**
 * Grouped bars (one group per period). Thin bars with 4dp rounded tops anchored to the baseline,
 * a 2dp gap between bars in a group, one shared y-axis. Tap a group to read its values.
 */
@Composable
fun GroupedBarChart(
    labels: List<String>,
    series: List<BarSeries>,
    formatAxis: (Long) -> String,
    formatValue: (Long) -> String,
    modifier: Modifier = Modifier,
) {
    if (labels.isEmpty() || series.isEmpty()) return
    var selected by remember(labels, series) { mutableStateOf<Int?>(null) }
    val measurer = rememberTextMeasurer()
    val axisStyle = TextStyle(fontSize = TextSize.tiny, color = ChartColors.axisText())
    val grid = ChartColors.grid()
    val highlight = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f)
    val maxValue = series.maxOf { s -> s.values.maxOrNull() ?: 0L }
    val (axisMax, step) = niceAxis(maxValue)
    val readout = selected?.let { i -> labels[i] + ": " + series.joinToString(" · ") { "${it.name} ${formatValue(it.values[i])}" } }
    val summary = labels.indices.joinToString("; ") { i -> labels[i] + " " + series.joinToString { "${it.name} ${formatValue(it.values[i])}" } }

    Column(modifier) {
        Readout(readout)
        val plotLeft = remember { FloatArray(1) }
        Canvas(
            Modifier
                .fillMaxWidth()
                .height(180.dp)
                .semantics { contentDescription = summary }
                .pointerInput(labels, series) {
                    detectTapGestures { tap ->
                        val groupWidth = (size.width - plotLeft[0]) / labels.size
                        val i = ((tap.x - plotLeft[0]) / groupWidth).toInt()
                        selected = if (i in labels.indices && selected != i) i else null
                    }
                },
        ) {
            val labelHeight = 16.dp.toPx()
            val bottom = size.height - labelHeight
            val top = 6.dp.toPx()
            val left = drawYAxis(axisMax, step, formatAxis, measurer, axisStyle, grid, bottom, top)
            plotLeft[0] = left
            val groupWidth = (size.width - left) / labels.size
            val gap = 2.dp.toPx()
            val barWidth = min(18.dp.toPx(), (groupWidth * 0.7f - gap * (series.size - 1)) / series.size)
            val radius = min(4.dp.toPx(), barWidth / 2)
            labels.forEachIndexed { i, label ->
                val groupLeft = left + groupWidth * i
                if (selected == i) drawRect(highlight, Offset(groupLeft, top), Size(groupWidth, bottom - top))
                val barsWidth = barWidth * series.size + gap * (series.size - 1)
                var x = groupLeft + (groupWidth - barsWidth) / 2
                series.forEach { s ->
                    val v = s.values[i]
                    val h = (bottom - top) * v / axisMax
                    if (h > 0) {
                        val path = Path().apply {
                            addRoundRect(
                                RoundRect(
                                    left = x, top = bottom - h, right = x + barWidth, bottom = bottom,
                                    topLeftCornerRadius = CornerRadius(radius), topRightCornerRadius = CornerRadius(radius),
                                    bottomLeftCornerRadius = CornerRadius.Zero, bottomRightCornerRadius = CornerRadius.Zero,
                                )
                            )
                        }
                        drawPath(path, s.color)
                    }
                    x += barWidth + gap
                }
                val layout = measurer.measure(label, axisStyle)
                drawText(layout, topLeft = Offset(groupLeft + (groupWidth - layout.size.width) / 2, bottom + 3.dp.toPx()))
            }
            drawLine(grid.copy(alpha = 0.4f), Offset(left, bottom), Offset(size.width, bottom), strokeWidth = 1.dp.toPx())
        }
        if (series.size >= 2) ChartLegend(series.map { it.name to it.color }, Modifier.padding(top = 6.dp))
    }
}

/**
 * Line chart with 2dp lines, an optional dashed reference line (e.g. a budget), and a crosshair
 * that follows the finger to read values. Null values break the line (e.g. future days).
 */
@Composable
fun LineChart(
    xLabels: List<String>,
    series: List<LineSeries>,
    formatAxis: (Long) -> String,
    formatValue: (Long) -> String,
    modifier: Modifier = Modifier,
    reference: Pair<String, Long>? = null,
    labelEvery: Int = 1,
) {
    if (xLabels.size < 2 || series.isEmpty()) return
    var selected by remember(xLabels, series) { mutableStateOf<Int?>(null) }
    val measurer = rememberTextMeasurer()
    val axisStyle = TextStyle(fontSize = TextSize.tiny, color = ChartColors.axisText())
    val grid = ChartColors.grid()
    val neutral = ChartColors.neutral()
    val crosshair = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.35f)
    val surface = MaterialTheme.colorScheme.surface
    val maxValue = max(series.maxOf { s -> s.values.filterNotNull().maxOrNull() ?: 0L }, reference?.second ?: 0L)
    val (axisMax, step) = niceAxis(maxValue)
    val readout = selected?.let { i ->
        xLabels[i] + ": " + series.mapNotNull { s -> s.values.getOrNull(i)?.let { "${s.name} ${formatValue(it)}" } }.joinToString(" · ")
    }
    val summary = series.joinToString("; ") { s ->
        "${s.name}: " + (s.values.lastOrNull { it != null }?.let(formatValue) ?: "-")
    } + (reference?.let { "; ${it.first} ${formatValue(it.second)}" } ?: "")

    Column(modifier) {
        Readout(readout)
        val plotLeft = remember { FloatArray(1) }
        fun pick(x: Float, width: Float) {
            val i = ((x - plotLeft[0]) / (width - plotLeft[0]) * (xLabels.size - 1) + 0.5f).toInt()
            selected = i.coerceIn(0, xLabels.size - 1)
        }
        Canvas(
            Modifier
                .fillMaxWidth()
                .height(180.dp)
                .semantics { contentDescription = summary }
                .pointerInput(xLabels, series) { detectTapGestures { pick(it.x, size.width.toFloat()) } }
                .pointerInput(xLabels, series) {
                    detectDragGestures(onDragEnd = {}) { change, _ -> pick(change.position.x, size.width.toFloat()) }
                },
        ) {
            val labelHeight = 16.dp.toPx()
            val bottom = size.height - labelHeight
            val top = 6.dp.toPx()
            val left = drawYAxis(axisMax, step, formatAxis, measurer, axisStyle, grid, bottom, top)
            plotLeft[0] = left
            fun xAt(i: Int) = left + (size.width - left) * i / (xLabels.size - 1)
            fun yAt(v: Long) = bottom - (bottom - top) * v / axisMax

            reference?.let { (_, v) ->
                drawLine(
                    neutral, Offset(left, yAt(v)), Offset(size.width, yAt(v)), strokeWidth = 1.5.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f)),
                )
            }
            series.forEach { s ->
                val path = Path()
                var drawing = false
                s.values.forEachIndexed { i, v ->
                    if (v == null) {
                        drawing = false
                    } else if (!drawing) {
                        path.moveTo(xAt(i), yAt(v))
                        drawing = true
                    } else {
                        path.lineTo(xAt(i), yAt(v))
                    }
                }
                drawPath(
                    path, s.color,
                    style = Stroke(
                        width = 2.dp.toPx(), cap = StrokeCap.Round,
                        pathEffect = if (s.dashed) PathEffect.dashPathEffect(floatArrayOf(10f, 8f)) else null,
                    ),
                )
                // End marker so the latest value is easy to find.
                s.values.indexOfLast { it != null }.takeIf { it >= 0 }?.let { i ->
                    val c = Offset(xAt(i), yAt(s.values[i]!!))
                    drawCircle(surface, 6.dp.toPx(), c)
                    drawCircle(s.color, 4.dp.toPx(), c)
                }
            }
            selected?.let { i ->
                drawLine(crosshair, Offset(xAt(i), top), Offset(xAt(i), bottom), strokeWidth = 1.dp.toPx())
                series.forEach { s ->
                    s.values.getOrNull(i)?.let { v ->
                        drawCircle(surface, 6.dp.toPx(), Offset(xAt(i), yAt(v)))
                        drawCircle(s.color, 4.dp.toPx(), Offset(xAt(i), yAt(v)))
                    }
                }
            }
            xLabels.forEachIndexed { i, label ->
                if (i % labelEvery == 0 || i == xLabels.lastIndex) {
                    val layout = measurer.measure(label, axisStyle)
                    val x = (xAt(i) - layout.size.width / 2f).coerceIn(left, size.width - layout.size.width)
                    drawText(layout, topLeft = Offset(x, bottom + 3.dp.toPx()))
                }
            }
        }
        val legend = series.map { it.name to it.color } + listOfNotNull(reference?.let { it.first to neutral })
        if (legend.size >= 2) ChartLegend(legend, Modifier.padding(top = 6.dp))
    }
}

/**
 * Horizontal bars around a centre line: positive values to the right in [positive], negative to
 * the left in [negative]. Labels sit beside each bar in the normal text colour.
 */
@Composable
fun DivergingBarChart(
    items: List<DivergingItem>,
    positive: Color,
    negative: Color,
    formatValue: (Long) -> String,
    modifier: Modifier = Modifier,
) {
    if (items.isEmpty()) return
    val maxAbs = items.maxOf { abs(it.value) }.coerceAtLeast(1)
    val grid = ChartColors.grid()
    Column(modifier.semantics { contentDescription = items.joinToString { "${it.label} ${formatValue(it.value)}" } }) {
        items.forEach { item ->
            Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(item.label, fontSize = TextSize.caption, maxLines = 1, modifier = Modifier.width(84.dp), color = MaterialTheme.colorScheme.onSurface)
                Box(Modifier.weight(1f).height(18.dp)) {
                    Canvas(Modifier.fillMaxSize()) {
                        val mid = size.width / 2
                        drawLine(grid.copy(alpha = 0.5f), Offset(mid, 0f), Offset(mid, size.height), strokeWidth = 1.dp.toPx())
                        val w = (size.width / 2 - 2.dp.toPx()) * abs(item.value) / maxAbs
                        val r = CornerRadius(min(4.dp.toPx(), w / 2))
                        val barTop = size.height * 0.15f
                        val barHeight = size.height * 0.7f
                        if (item.value > 0) {
                            drawPath(Path().apply {
                                addRoundRect(RoundRect(mid, barTop, mid + w, barTop + barHeight, CornerRadius.Zero, r, r, CornerRadius.Zero))
                            }, positive)
                        } else if (item.value < 0) {
                            drawPath(Path().apply {
                                addRoundRect(RoundRect(mid - w, barTop, mid, barTop + barHeight, r, CornerRadius.Zero, CornerRadius.Zero, r))
                            }, negative)
                        }
                    }
                }
                Text(formatValue(item.value), fontSize = TextSize.caption, textAlign = TextAlign.End, modifier = Modifier.width(76.dp), color = MaterialTheme.colorScheme.onSurface)
            }
        }
    }
}

/** A small round swatch, used in pickers and lists. */
@Composable
fun ColorDot(color: Color, modifier: Modifier = Modifier, size: Int = 12) {
    Box(modifier.size(size.dp).background(color, CircleShape))
}

/**
 * Share of the total as a pill in the series colour ("42%"), as in the stats list. The text is
 * dark or light depending on the fill, so it stays readable on pale and strong colours alike.
 */
@Composable
fun PercentBadge(percentBp: Int, color: Color, modifier: Modifier = Modifier) {
    Box(
        modifier.width(52.dp).background(color, RoundedCornerShape(6.dp)).padding(vertical = 3.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            "${(percentBp + 50) / 100}%",
            fontSize = TextSize.caption, fontWeight = FontWeight.Bold,
            color = if (color.luminance() > 0.5f) Color.Black else Color.White,
        )
    }
}

/** One bar of [BudgetBarChart]: what was spent and, when set, the budget it is held against. */
data class BudgetBarItem(val label: String, val icon: String, val spent: Long, val budget: Long?, val color: Color)

/**
 * Vertical "budget vs spent" bars, one per category, scrolling sideways when there are many.
 * Spending up to the budget is drawn in the category colour and the part above it in the
 * expense red; a dashed line marks the budget. Tap a bar to read its figures.
 */
@Composable
fun BudgetBarChart(items: List<BudgetBarItem>, formatAxis: (Long) -> String, formatValue: (Long) -> String, modifier: Modifier = Modifier) {
    if (items.isEmpty()) return
    var selected by remember(items) { mutableStateOf<Int?>(null) }
    val over = ChartColors.expense()
    val neutral = ChartColors.neutral()
    val grid = ChartColors.grid()
    val maxValue = items.maxOf { max(it.spent, it.budget ?: 0L) }
    val (axisMax, _) = niceAxis(maxValue)
    val readout = selected?.let { i ->
        val bar = items[i]
        "${bar.icon} ${bar.label}: ${formatValue(bar.spent)}" + (bar.budget?.let { b -> " / ${formatValue(b)}" } ?: "")
    }
    val plotHeight = 160.dp
    Column(modifier.semantics { contentDescription = items.joinToString("; ") { "${it.label} ${formatValue(it.spent)}" + (it.budget?.let { b -> " / ${formatValue(b)}" } ?: "") } }) {
        Readout(readout)
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
            items.forEachIndexed { i, item ->
                Column(
                    Modifier.width(64.dp).pointerInput(items) { detectTapGestures { selected = if (selected == i) null else i } }
                        .background(if (selected == i) MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f) else Color.Transparent),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(formatAxis(item.spent), fontSize = TextSize.tiny, color = if (item.budget != null && item.spent > item.budget) over else ChartColors.axisText(), maxLines = 1)
                    Canvas(Modifier.width(64.dp).height(plotHeight)) {
                        val bottom = size.height
                        fun yAt(v: Long) = bottom - size.height * (v.toDouble() / axisMax).toFloat()
                        val barW = 22.dp.toPx()
                        val left = (size.width - barW) / 2
                        drawLine(grid, Offset(0f, bottom), Offset(size.width, bottom), strokeWidth = 1.dp.toPx())
                        val budget = item.budget
                        val within = if (budget == null) item.spent else min(item.spent, budget)
                        if (within > 0) {
                            drawRoundRect(item.color, Offset(left, yAt(within)), Size(barW, bottom - yAt(within)), CornerRadius(if (item.spent > within) 0f else 4.dp.toPx()))
                        }
                        if (budget != null && item.spent > budget) {
                            // The part over budget, in red, stacked on top with a rounded end.
                            drawRoundRect(over, Offset(left, yAt(item.spent)), Size(barW, yAt(budget) - yAt(item.spent)), CornerRadius(4.dp.toPx()))
                        }
                        if (budget != null) {
                            val y = yAt(budget)
                            drawLine(neutral, Offset(left - 8.dp.toPx(), y), Offset(left + barW + 8.dp.toPx(), y), strokeWidth = 2.dp.toPx(),
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 4f)))
                        }
                    }
                    Text(item.icon, fontSize = TextSize.body)
                    Text(item.label, fontSize = TextSize.tiny, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
                        color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.padding(horizontal = 2.dp))
                }
            }
        }
    }
}
