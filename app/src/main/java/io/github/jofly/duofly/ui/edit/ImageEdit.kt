package io.github.jofly.duofly.ui.edit

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

enum class Pen(val label: String) {
    /** Breiter, durchscheinender Strich über Wörtern; immer gerade. */
    MARKER("Marker"),

    /** Gerade Linie zum Unterstreichen. */
    LINE("Linie"),

    /** Folgt dem Finger. */
    FREE("Stift"),
}

/** Ein Strich in Bildpunkten des Originals; so macht er jedes Drehen und Zuschneiden von selbst mit. */
data class Mark(val pen: Pen, val color: Color, val width: Float, val points: List<Offset>)

/**
 * Alle Änderungen an einem Bild. Das Original bleibt unberührt, darum ist „Rückgängig“ einfach die
 * vorige Fassung. „Gedreht“ meint die Ansicht nach [turns] Vierteldrehungen im Uhrzeigersinn.
 *
 * @param crop sichtbarer Ausschnitt in Bildpunkten des Originals
 */
data class ImageEdit(
    val size: IntSize,
    val turns: Int = 0,
    val crop: Rect = Rect(0f, 0f, size.width.toFloat(), size.height.toFloat()),
    val marks: List<Mark> = emptyList(),
) {
    val turnedSize: Size
        get() = if (turns % 2 == 0) Size(size.width.toFloat(), size.height.toFloat())
        else Size(size.height.toFloat(), size.width.toFloat())

    /** Der Ausschnitt, wie er nach dem Drehen liegt. */
    val turnedCrop: Rect get() = turned(crop)

    val isCropped: Boolean get() = crop != ImageEdit(size).crop

    fun rotated() = copy(turns = (turns + 1) % 4)

    fun uncropped() = copy(crop = ImageEdit(size).crop)

    fun withTurnedCrop(area: Rect): ImageEdit {
        val a = unturned(area.topLeft)
        val b = unturned(area.bottomRight)
        return copy(crop = Rect(min(a.x, b.x), min(a.y, b.y), max(a.x, b.x), max(a.y, b.y)))
    }

    fun turned(point: Offset): Offset = when (turns) {
        0 -> point
        1 -> Offset(size.height - point.y, point.x)
        2 -> Offset(size.width - point.x, size.height - point.y)
        else -> Offset(point.y, size.width - point.x)
    }

    fun unturned(point: Offset): Offset = when (turns) {
        0 -> point
        1 -> Offset(point.y, size.height - point.x)
        2 -> Offset(size.width - point.x, size.height - point.y)
        else -> Offset(size.width - point.y, point.x)
    }

    private fun turned(area: Rect): Rect {
        val a = turned(area.topLeft)
        val b = turned(area.bottomRight)
        return Rect(min(a.x, b.x), min(a.y, b.y), max(a.x, b.x), max(a.y, b.y))
    }

    /** Strichstärke im Verhältnis zum Bild, damit sie auf jedem Handy gleich aussieht. */
    fun widthOf(pen: Pen): Float = min(size.width, size.height) * when (pen) {
        Pen.MARKER -> 0.052f
        Pen.LINE, Pen.FREE -> 0.009f
    }
}

/**
 * Gerader Strich zwischen zwei Punkten. Fast waagerechte und fast senkrechte rasten ein, denn Textzeilen
 * liegen gerade und Finger nicht.
 */
fun straightened(from: Offset, to: Offset): Offset {
    val way = to - from
    return when {
        abs(way.y) < SNAP * abs(way.x) -> Offset(to.x, from.y)
        abs(way.x) < SNAP * abs(way.y) -> Offset(from.x, to.y)
        else -> to
    }
}

private const val SNAP = 0.2f

/** Zeichnet das gedrehte Bild samt Strichen; der Ursprung liegt links oben im gedrehten Bild. */
fun DrawScope.drawEdited(bitmap: ImageBitmap, edit: ImageEdit) {
    withTransform({
        when (edit.turns) {
            1 -> translate(edit.size.height.toFloat(), 0f)
            2 -> translate(edit.size.width.toFloat(), edit.size.height.toFloat())
            3 -> translate(0f, edit.size.width.toFloat())
        }
        rotate(90f * edit.turns, Offset.Zero)
    }) {
        drawImage(bitmap, dstSize = edit.size, filterQuality = FilterQuality.Medium)
        edit.marks.forEach { drawMark(it) }
    }
}

private fun DrawScope.drawMark(mark: Mark) {
    val alpha = if (mark.pen == Pen.MARKER) 0.4f else 1f
    val points = mark.points
    if (points.size == 1) {
        drawCircle(mark.color, mark.width / 2, points.first(), alpha)
        return
    }
    val path = Path().apply {
        moveTo(points.first().x, points.first().y)
        // Durch die Mitten zwischen den Punkten, sonst wird ein schneller Strich eckig.
        for (i in 1 until points.size - 1) {
            val middle = (points[i] + points[i + 1]) / 2f
            quadraticTo(points[i].x, points[i].y, middle.x, middle.y)
        }
        lineTo(points.last().x, points.last().y)
    }
    val cap = if (mark.pen == Pen.MARKER) StrokeCap.Butt else StrokeCap.Round
    drawPath(path, mark.color, alpha, Stroke(mark.width, cap = cap, join = StrokeJoin.Round))
}

/** Rechnet die fertige Fassung in voller Auflösung aus. */
fun render(bitmap: ImageBitmap, edit: ImageEdit): ImageBitmap {
    val crop = edit.turnedCrop
    val width = crop.width.roundToInt().coerceAtLeast(1)
    val height = crop.height.roundToInt().coerceAtLeast(1)
    val result = ImageBitmap(width, height)
    CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(result), Size(width.toFloat(), height.toFloat())) {
        withTransform({ translate(-crop.left, -crop.top) }) { drawEdited(bitmap, edit) }
    }
    return result
}
