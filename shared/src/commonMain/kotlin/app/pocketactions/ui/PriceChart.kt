package app.pocketactions.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.pocketactions.Fmt
import app.pocketactions.data.PricePoint
import app.pocketactions.data.Shops
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.roundToInt

// Diagrammfarben: feste, farbenblind-geprüfte Reihenfolge je Shop (nicht die Markenfarben –
// Brack, Interdiscount und MediaMarkt wären alle rot).
private val SERIES_LIGHT = listOf(0xFF257DE0, 0xFFF47230, 0xFF00B894, 0xFFF2A600, 0xFFEE7FAC, 0xFF008A17, 0xFF6A4CE2, 0xFFEC4647)
private val SERIES_DARK = listOf(0xFF338CED, 0xFFE76624, 0xFF00A888, 0xFFD28E05, 0xFFE24D8B, 0xFF0AAC23, 0xFF9887EF, 0xFFEB6263)

@Composable
fun seriesColor(shopId: String): Color {
    val dark = MaterialTheme.colorScheme.background.let { 0.2126f * it.red + 0.7152f * it.green + 0.0722f * it.blue } < 0.4f
    val i = Shops.index(shopId).let { if (it < 0) 7 else it }
    return Color((if (dark) SERIES_DARK else SERIES_LIGHT)[i % 8])
}

/** "Schöne" Achsenschritte: 1, 2, 5 × 10^n. */
fun niceStep(raw: Double): Double {
    if (raw <= 0) return 1.0
    val exp = floor(ln(raw) / ln(10.0))
    val base = 10.0.pow(exp)
    val f = raw / base
    val nice = when { f <= 1 -> 1.0; f <= 2 -> 2.0; f <= 5 -> 5.0; else -> 10.0 }
    return nice * base
}

/**
 * Preisverlauf: eine Stufenlinie pro Shop, Wunschpreis gestrichelt. Antippen/Wischen zeigt die Preise
 * aller Shops zu diesem Zeitpunkt.
 */
@Composable
fun PriceChart(points: List<PricePoint>, target: Double?, now: Long, modifier: Modifier = Modifier) {
    val cs = MaterialTheme.colorScheme
    val measurer = rememberTextMeasurer()
    val byShop = points.groupBy { it.shopId }.mapValues { e -> e.value.sortedBy { it.time } }
    val shopIds = Shops.all.map { it.id }.filter { it in byShop }
    val colors = shopIds.associateWith { seriesColor(it) }
    if (points.isEmpty()) return

    val prices = points.map { it.price } + listOfNotNull(target)
    var minY = prices.min(); var maxY = prices.max()
    val pad = maxOf((maxY - minY) * 0.12, maxY * 0.05, 1.0)
    val step = niceStep((maxY - minY + 2 * pad) / 3)
    minY = (floor((minY - pad) / step) * step).coerceAtLeast(0.0)
    maxY = ceil((maxY + pad) / step) * step
    val maxX = now.toDouble()
    var minX = points.minOf { it.time }.toDouble()
    if (maxX - minX < 3_600_000) minX = maxX - 86_400_000
    val spanDays = (maxX - minX) / 86_400_000
    fun xLabel(t: Long) = when { spanDays > 200 -> Fmt.monthYear(t); spanDays < 2.5 -> Fmt.time(t); else -> Fmt.dayMonth(t) }

    var touchX by remember(points) { mutableStateOf<Float?>(null) }
    val axis = TextStyle(fontSize = 10.sp, color = cs.onSurfaceVariant)
    val density = LocalDensity.current
    val left = with(density) { 40.dp.toPx() }
    val bottom = with(density) { 20.dp.toPx() }
    val top = with(density) { 8.dp.toPx() }
    val right = with(density) { 8.dp.toPx() }

    BoxWithConstraints(modifier) {
        val wPx = with(density) { maxWidth.toPx() }
        fun tAt(x: Float) = minX + (x - left) / (wPx - left - right) * (maxX - minX)
        Canvas(
            Modifier.fillMaxSize()
                .pointerInput(points) { detectTapGestures { touchX = if (touchX == null) it.x.coerceIn(left, wPx - right) else null } }
                .pointerInput(points) { detectDragGestures(onDragEnd = {}) { c, _ -> touchX = c.position.x.coerceIn(left, wPx - right) } },
        ) {
            val w = size.width - left - right
            val h = size.height - top - bottom
            fun x(t: Double) = left + ((t - minX) / (maxX - minX) * w).toFloat()
            fun y(p: Double) = top + ((maxY - p) / (maxY - minY) * h).toFloat()

            // Gitter + Y-Achse
            var v = minY + step
            while (v < maxY - step * 0.01) {
                drawLine(cs.outlineVariant.copy(alpha = 0.6f), Offset(left, y(v)), Offset(left + w, y(v)), 1f)
                val txt = if (step >= 1) v.roundToInt().toString() else Fmt.num(v)
                val lay = measurer.measure(txt, axis)
                drawText(lay, topLeft = Offset(left - lay.size.width - 6f, y(v) - lay.size.height / 2))
                v += step
            }
            // X-Achse: 5 Beschriftungen
            for (i in 0..4) {
                val t = minX + (maxX - minX) * i / 4
                val lay = measurer.measure(xLabel(t.toLong()), axis)
                val px = (x(t) - lay.size.width / 2).coerceIn(left - 4, size.width - lay.size.width.toFloat())
                drawText(lay, topLeft = Offset(px, top + h + 4))
            }
            // Wunschpreis
            if (target != null) {
                drawLine(cs.primary, Offset(left, y(target)), Offset(left + w, y(target)), 3f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 10f)))
                val lay = measurer.measure("Wunschpreis", axis.copy(color = cs.primary))
                drawText(lay, topLeft = Offset(left + 4, y(target) - lay.size.height - 2))
            }
            // Linien (Stufen) pro Shop, bis "jetzt" verlängert
            for (id in shopIds) {
                val pts = byShop[id]!!
                val path = Path()
                pts.forEachIndexed { i, p ->
                    val px = x(p.time.toDouble()); val py = y(p.price)
                    if (i == 0) path.moveTo(px, py) else { path.lineTo(px, y(pts[i - 1].price)); path.lineTo(px, py) }
                }
                path.lineTo(x(maxX), y(pts.last().price))
                drawPath(path, colors[id]!!, style = Stroke(width = 2.dp.toPx()))
                if (pts.size <= 2) pts.forEach { drawCircle(colors[id]!!, 4.dp.toPx(), Offset(x(it.time.toDouble()), y(it.price))) }
            }
            touchX?.let { tx -> drawLine(cs.onSurfaceVariant, Offset(tx, top), Offset(tx, top + h), 1.5f) }
        }

        // Info zum angetippten Zeitpunkt
        touchX?.let { tx ->
            val t = tAt(tx).toLong()
            val rows = shopIds.mapNotNull { id -> byShop[id]!!.lastOrNull { it.time <= t }?.let { id to it.price } }.sortedBy { it.second }
            if (rows.isNotEmpty()) {
                val boxW = 170.dp
                val boxWpx = with(density) { boxW.toPx() }
                val ox = if (tx + 12 + boxWpx < wPx) tx + 12 else tx - 12 - boxWpx
                Column(
                    Modifier.offset { IntOffset(ox.roundToInt(), 0) }.widthIn(max = boxW).clip(MaterialTheme.shapes.small)
                        .background(cs.inverseSurface).padding(horizontal = 10.dp, vertical = 6.dp),
                ) {
                    Text(Fmt.longDate(t), color = cs.inverseOnSurface, fontSize = 11.sp)
                    rows.forEachIndexed { i, (id, p) ->
                        Text(
                            "${Shops.name(id)}  ${Fmt.chf(p)}", color = colors[id]!!.copy(alpha = 1f).let { c -> androidx.compose.ui.graphics.lerp(c, cs.inverseOnSurface, 0.35f) },
                            fontSize = 12.sp, fontWeight = if (i == 0) FontWeight.Bold else FontWeight.Normal, maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

/** Legende: Farbe je Shop. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun ChartLegend(shopIds: List<String>) {
    androidx.compose.foundation.layout.FlowRow(
        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(12.dp),
        verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(2.dp),
    ) {
        for (id in shopIds) {
            androidx.compose.foundation.layout.Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                Box(Modifier.padding(end = 4.dp).clip(MaterialTheme.shapes.extraSmall).background(seriesColor(id)).padding(horizontal = 6.dp, vertical = 1.5.dp))
                Text(Shops.name(id), style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}
