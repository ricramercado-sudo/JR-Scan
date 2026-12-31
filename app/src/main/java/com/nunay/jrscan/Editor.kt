package com.nunay.jrscan

import android.graphics.*
import android.graphics.Canvas as Pixels
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.exifinterface.media.ExifInterface
import com.nunay.jrscan.ui.theme.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.*

/* Los cambios se guardan junto a la foto; el original nunca se toca. */
val FULL = listOf(0f, 0f, 1f, 0f, 1f, 1f, 0f, 1f)
data class Edit(val turns: Int = 0, val angle: Float = 0f, val filter: Int = 0, val quad: List<Float> = FULL)

private fun sidecar(f: File) = File(f.path + ".edit")
fun readEdit(f: File): Edit = runCatching {
    val v = sidecar(f).readText().split(" ").map { it.toFloat() }
    Edit(v[0].toInt(), v[1], v[2].toInt(), v.subList(3, 11))
}.getOrDefault(Edit())
fun writeEdit(f: File, e: Edit) {
    if (e == Edit()) sidecar(f).delete()
    else sidecar(f).writeText((listOf(e.turns, e.angle, e.filter) + e.quad).joinToString(" "))
}

/* Carga con orientación EXIF, fondo blanco y lado máximo "max". */
fun load(f: File, max: Int): Bitmap {
    val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(f.path, o)
    var s = 1
    while (maxOf(o.outWidth, o.outHeight) / s > max) s *= 2
    val b = BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { inSampleSize = s })!!
    val x = ExifInterface(f.path)
    val m = Matrix()
    if (x.isFlipped) m.postScale(-1f, 1f)
    m.postRotate(x.rotationDegrees.toFloat())
    val r = Bitmap.createBitmap(b, 0, 0, b.width, b.height, m, true)
    val out = Bitmap.createBitmap(r.width, r.height, Bitmap.Config.ARGB_8888)
    Pixels(out).apply { drawColor(Color.WHITE); drawBitmap(r, 0f, 0f, null) }
    return out
}

fun turn(b: Bitmap, turns: Int): Bitmap =
    Bitmap.createBitmap(b, 0, 0, b.width, b.height, Matrix().apply { postRotate(turns * 90f) }, true)

fun render(base: Bitmap, e: Edit): Bitmap {
    var b = turn(base, e.turns)
    if (e.quad != FULL) {
        val src = FloatArray(8) { e.quad[it] * if (it % 2 == 0) b.width else b.height }
        fun side(i: Int, j: Int) = hypot(src[i * 2] - src[j * 2], src[i * 2 + 1] - src[j * 2 + 1])
        val w = maxOf(side(0, 1), side(3, 2)).toInt().coerceAtLeast(1)
        val h = maxOf(side(0, 3), side(1, 2)).toInt().coerceAtLeast(1)
        val m = Matrix()
        m.setPolyToPoly(src, 0, floatArrayOf(0f, 0f, w.toFloat(), 0f, w.toFloat(), h.toFloat(), 0f, h.toFloat()), 0, 4)
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        Pixels(out).drawBitmap(b, m, Paint(Paint.FILTER_BITMAP_FLAG))
        b = out
    }
    if (e.angle != 0f) {
        val a = Math.toRadians(abs(e.angle).toDouble())
        val ratio = maxOf(b.width.toFloat() / b.height, b.height.toFloat() / b.width)
        val zoom = (cos(a) + sin(a) * ratio).toFloat()
        val out = Bitmap.createBitmap(b.width, b.height, Bitmap.Config.ARGB_8888)
        val m = Matrix().apply {
            postRotate(e.angle, b.width / 2f, b.height / 2f)
            postScale(zoom, zoom, b.width / 2f, b.height / 2f)
        }
        Pixels(out).drawBitmap(b, m, Paint(Paint.FILTER_BITMAP_FLAG))
        b = out
    }
    return when (e.filter) {
        1 -> tint(b, ColorMatrix(floatArrayOf(1.3f, 0f, 0f, 0f, -22f, 0f, 1.3f, 0f, 0f, -22f, 0f, 0f, 1.3f, 0f, -22f, 0f, 0f, 0f, 1f, 0f)))
        2 -> document(b)
        3 -> tint(b, ColorMatrix().apply { setSaturation(0f) })
        else -> b
    }
}

private fun tint(b: Bitmap, cm: ColorMatrix): Bitmap {
    val out = Bitmap.createBitmap(b.width, b.height, Bitmap.Config.ARGB_8888)
    Pixels(out).drawBitmap(b, 0f, 0f, Paint().apply { colorFilter = ColorMatrixColorFilter(cm) })
    return out
}

private fun lum(p: Int) = (Color.red(p) * 3 + Color.green(p) * 6 + Color.blue(p)) / 10

/* B/N: estima el fondo por zonas para quitar sombras y luego resalta el texto. */
private fun document(b: Bitmap): Bitmap {
    val w = b.width
    val h = b.height
    val cell = (maxOf(w, h) / 40).coerceAtLeast(8)
    val gw = (w + cell - 1) / cell
    val gh = (h + cell - 1) / cell
    val grid = IntArray(gw * gh)
    val row = IntArray(w)
    for (y in 0 until h) {
        b.getPixels(row, 0, w, 0, y, w, 1)
        for (x in 0 until w) {
            val i = y / cell * gw + x / cell
            grid[i] = maxOf(grid[i], lum(row[x]))
        }
    }
    val small = Bitmap.createBitmap(grid.map { Color.rgb(it, it, it) }.toIntArray(), gw, gh, Bitmap.Config.ARGB_8888)
    val bg = Bitmap.createScaledBitmap(small, gw * cell, gh * cell, true)
    val back = IntArray(w)
    val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    for (y in 0 until h) {
        b.getPixels(row, 0, w, 0, y, w, 1)
        bg.getPixels(back, 0, w, 0, y, w, 1)
        for (x in 0 until w) {
            val v = lum(row[x]) * 255 / maxOf(Color.red(back[x]), 1)
            val c = ((v - 140) * 255 / 80).coerceIn(0, 255)
            row[x] = Color.rgb(c, c, c)
        }
        out.setPixels(row, 0, w, 0, y, w, 1)
    }
    return out
}

/* Detección básica: la mancha clara más grande (hoja sobre fondo oscuro). */
fun detect(b: Bitmap): List<Float>? {
    val k = 200f / maxOf(b.width, b.height)
    val s = Bitmap.createScaledBitmap(b, (b.width * k).toInt().coerceAtLeast(2), (b.height * k).toInt().coerceAtLeast(2), true)
    val w = s.width
    val h = s.height
    val px = IntArray(w * h).also { s.getPixels(it, 0, w, 0, 0, w, h) }.map { lum(it) }
    val hist = IntArray(256).also { a -> px.forEach { a[it]++ } }
    val total = px.sum().toDouble()
    var n = 0
    var sum = 0.0
    var best = 0.0
    var cut = 127
    for (t in 0..255) {
        n += hist[t]
        sum += t * hist[t].toDouble()
        if (n == 0 || n == px.size) continue
        val d = sum / n - (total - sum) / (px.size - n)
        val score = n.toDouble() * (px.size - n) * d * d
        if (score > best) { best = score; cut = t }
    }
    val seen = BooleanArray(px.size)
    var big = emptyList<Int>()
    for (start in px.indices) {
        if (seen[start] || px[start] <= cut) continue
        val found = mutableListOf(start)
        seen[start] = true
        var i = 0
        while (i < found.size) {
            val p = found[i++]
            val x = p % w
            for (q in intArrayOf(if (x > 0) p - 1 else -1, if (x < w - 1) p + 1 else -1, p - w, p + w)) {
                if (q in px.indices && !seen[q] && px[q] > cut) { seen[q] = true; found.add(q) }
            }
        }
        if (found.size > big.size) big = found
    }
    if (big.size < px.size * 0.2 || big.size > px.size * 0.97) return null
    val corners = listOf(
        big.minBy { it % w + it / w }, big.maxBy { it % w - it / w },
        big.maxBy { it % w + it / w }, big.minBy { it % w - it / w }
    )
    return corners.flatMap { listOf((it % w) / (w - 1f), (it / w) / (h - 1f)) }
}

private fun convex(q: List<Float>): Boolean = (0..3).all { i ->
    val a = i * 2
    val b = (i + 1) % 4 * 2
    val c = (i + 2) % 4 * 2
    (q[b] - q[a]) * (q[c + 1] - q[b + 1]) - (q[b + 1] - q[a + 1]) * (q[c] - q[b]) > 0.001f
}

/* Posición de la imagen dentro del lienzo, con margen para las esquinas. */
private fun fit(cw: Float, ch: Float, b: Bitmap, pad: Float): Pair<Offset, Offset> {
    val k = minOf((cw - 2 * pad) / b.width, (ch - 2 * pad) / b.height)
    val size = Offset(b.width * k, b.height * k)
    return Offset((cw - size.x) / 2, (ch - size.y) / 2) to size
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Editor(file: File, onApplyAll: (Int) -> Unit, close: () -> Unit) {
    val c = LocalContext.current
    var e by remember { mutableStateOf(readEdit(file)) }
    var tab by remember { mutableStateOf(0) }
    var active by remember { mutableStateOf(-1) }
    var last by remember { mutableStateOf(0) }
    val haptic = LocalHapticFeedback.current
    val pop by animateFloatAsState(if (active >= 0) 1f else 0f, spring(dampingRatio = 0.55f, stiffness = 500f), label = "lupa")
    val base by produceState<Bitmap?>(null) { value = withContext(Dispatchers.IO) { runCatching { load(file, 1400) }.getOrNull() } }
    // Al recortar, mover una esquina no debe recargar la imagen: eso cortaba el arrastre.
    val look = if (tab == 0) Edit(turns = e.turns) else e
    val shown by produceState<Bitmap?>(null, base, look, tab) {
        val b = base ?: return@produceState
        value = withContext(Dispatchers.Default) { if (tab == 0) turn(b, look.turns) else render(b, look) }
    }
    BackHandler { close() }

    Column(Modifier.fillMaxSize().background(Fondo).padding(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            SoftText(close) { Text("✕") }
            Spacer(Modifier.weight(1f))
            SoftText({ e = Edit() }) { Text("Restaurar") }
            Button({
                if (convex(e.quad)) { writeEdit(file, e); close() }
                else Toast.makeText(c, "Las esquinas están cruzadas", Toast.LENGTH_SHORT).show()
            }) { Text("Listo") }
        }
        val bmp = shown
        Canvas(Modifier.weight(1f).fillMaxWidth().pointerInput(bmp, tab) {
            if (tab != 0 || bmp == null) return@pointerInput
            detectDragGestures(
                onDragStart = { p ->
                    val (o, s) = fit(size.width.toFloat(), size.height.toFloat(), bmp, 28.dp.toPx())
                    active = (0..3).minBy { (Offset(o.x + e.quad[it * 2] * s.x, o.y + e.quad[it * 2 + 1] * s.y) - p).getDistance() }
                    last = active
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                },
                onDragEnd = { active = -1 },
                onDragCancel = { active = -1 }
            ) { change, d ->
                change.consume()
                val (_, s) = fit(size.width.toFloat(), size.height.toFloat(), bmp, 28.dp.toPx())
                val q = e.quad.toMutableList()
                val i = active.coerceAtLeast(0) * 2
                q[i] = (q[i] + d.x / s.x).coerceIn(0f, 1f)
                q[i + 1] = (q[i + 1] + d.y / s.y).coerceIn(0f, 1f)
                e = e.copy(quad = q)
            }
        }) {
            val b = bmp ?: return@Canvas
            val img = b.asImageBitmap()
            val (o, s) = fit(size.width, size.height, b, 28.dp.toPx())
            drawImage(img, dstOffset = IntOffset(o.x.toInt(), o.y.toInt()), dstSize = IntSize(s.x.toInt(), s.y.toInt()))
            if (tab != 0) return@Canvas
            val pts = (0..3).map { Offset(o.x + e.quad[it * 2] * s.x, o.y + e.quad[it * 2 + 1] * s.y) }
            val path = Path().apply { moveTo(pts[0].x, pts[0].y); pts.drop(1).forEach { lineTo(it.x, it.y) }; this.close() }
            drawPath(path, androidx.compose.ui.graphics.Color.White, style = Stroke(6.dp.toPx()))
            drawPath(path, Crop, style = Stroke(3.dp.toPx()))
            pts.forEachIndexed { i, p ->
                drawCircle(androidx.compose.ui.graphics.Color.White, 13.dp.toPx(), p)
                drawCircle(if (i == active) Accent else Crop, 11.dp.toPx(), p)
                drawCircle(androidx.compose.ui.graphics.Color.White, 7.dp.toPx(), p)
            }
            if (pop > 0.01f) {
                val white = androidx.compose.ui.graphics.Color.White
                val full = 60.dp.toPx()
                val r = full * pop
                val point = pts[last]
                val edge = full + 8.dp.toPx()
                val center = Offset(if (point.x < size.width / 2) size.width - edge else edge, edge)
                val lens = Path().apply { addOval(androidx.compose.ui.geometry.Rect(center, r)) }
                val zoom = 2.5f
                val at = center - (point - o) * zoom
                drawCircle(
                    Brush.radialGradient(
                        0.75f to Ink.copy(alpha = 0.3f), 1f to Ink.copy(alpha = 0f),
                        center = center, radius = r * 1.25f
                    ), r * 1.25f, center
                )
                clipPath(lens) {
                    drawRect(white)
                    drawImage(img, dstOffset = IntOffset(at.x.toInt(), at.y.toInt()), dstSize = IntSize((s.x * zoom).toInt(), (s.y * zoom).toInt()))
                }
                val rim = 10.dp.toPx() * pop
                // Brillo interior, aro translúcido, filos y reflejos: efecto vidrio.
                drawCircle(Brush.radialGradient(0.7f to white.copy(alpha = 0f), 1f to white.copy(alpha = 0.45f), center = center, radius = r.coerceAtLeast(1f)), r, center)
                drawCircle(white.copy(alpha = 0.45f), r, center, style = Stroke(rim))
                drawCircle(Brush.sweepGradient(listOf(Purple, Accent, Purple), center), r + rim / 2, center, style = Stroke(2.dp.toPx()))
                drawCircle(white.copy(alpha = 0.9f), (r - rim / 2).coerceAtLeast(0f), center, style = Stroke(1.dp.toPx()))
                val shine = Stroke(3.dp.toPx(), cap = StrokeCap.Round)
                val box = Size(r * 2, r * 2)
                val corner = center - Offset(r, r)
                drawArc(white.copy(alpha = 0.95f), 195f, 70f, false, corner, box, style = shine)
                drawArc(white.copy(alpha = 0.6f), 20f, 35f, false, corner, box, style = shine)
                val arm = 16.dp.toPx() * pop
                val gap = 4.dp.toPx()
                for (d in listOf(Offset(1f, 0f), Offset(-1f, 0f), Offset(0f, 1f), Offset(0f, -1f))) {
                    drawLine(white, center + d * gap, center + d * arm, 3.dp.toPx())
                    drawLine(Purple, center + d * gap, center + d * arm, 1.dp.toPx())
                }
            }
        }
        TabRow(tab, containerColor = androidx.compose.ui.graphics.Color.Transparent) {
            listOf("Recortar", "Girar", "Filtros").forEachIndexed { i, t -> Tab(tab == i, { tab = i }, text = { Text(t) }) }
        }
        Column(Modifier.fillMaxWidth().height(120.dp), Arrangement.Center, Alignment.CenterHorizontally) {
            when (tab) {
                0 -> Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    SoftOutline({
                        val found = base?.let { detect(turn(it, e.turns)) }
                        if (found != null && convex(found)) e = e.copy(quad = found)
                        else Toast.makeText(c, "No encontré bordes claros. Mueve las esquinas.", Toast.LENGTH_SHORT).show()
                    }) { Text("Detectar bordes") }
                    SoftText({ e = e.copy(quad = FULL) }) { Text("Sin recorte") }
                }
                1 -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        SoftOutline({ e = e.copy(turns = (e.turns + 3) % 4, quad = FULL) }) { Text("↺ 90°") }
                        SoftOutline({ e = e.copy(turns = (e.turns + 1) % 4, quad = FULL) }) { Text("↻ 90°") }
                    }
                    Text("Enderezar: %.1f°".format(e.angle))
                    Slider(e.angle, { e = e.copy(angle = it) }, valueRange = -15f..15f)
                }
                else -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        listOf("Original", "Color+", "B/N", "Grises").forEachIndexed { i, t ->
                            FilterChip(e.filter == i, { e = e.copy(filter = i) }, { Text(t) })
                        }
                    }
                    SoftText({
                        onApplyAll(e.filter)
                        Toast.makeText(c, "Filtro aplicado a todo el lote", Toast.LENGTH_SHORT).show()
                    }) { Text("Aplicar filtro a todas las páginas") }
                }
            }
        }
    }
}
