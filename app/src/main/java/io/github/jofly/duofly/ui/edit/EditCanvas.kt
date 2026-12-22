package io.github.jofly.duofly.ui.edit

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** Wo [area] (Teil des gedrehten Bildes) auf der Zeichenfläche liegt. */
private class Viewport(val area: Rect, val scale: Float, val origin: Offset) {
    fun toScreen(point: Offset) = (point - area.topLeft) * scale + origin
    fun toImage(point: Offset) = (point - origin) / scale + area.topLeft
    fun toScreen(rect: Rect) = Rect(toScreen(rect.topLeft), toScreen(rect.bottomRight))

    companion object {
        fun fit(area: Rect, view: Size, margin: Float, zoom: Float = 1f, pan: Offset = Offset.Zero): Viewport {
            val fit = min((view.width - 2 * margin) / area.width, (view.height - 2 * margin) / area.height)
            val scale = fit.coerceAtLeast(0.001f) * zoom
            val origin = Offset(view.width - area.width * scale, view.height - area.height * scale) / 2f + pan
            return Viewport(area, scale, origin)
        }
    }
}

private fun DrawScope.drawEdited(bitmap: ImageBitmap, edit: ImageEdit, view: Viewport) = withTransform({
    translate(view.origin.x, view.origin.y)
    scale(view.scale, view.scale, Offset.Zero)
    translate(-view.area.left, -view.area.top)
}) { drawEdited(bitmap, edit) }

/**
 * Zeichnen mit einem Finger, vergrößern und schieben mit zweien.
 *
 * @param onMark ein fertiger Strich
 */
@Composable
fun MarkingCanvas(
    bitmap: ImageBitmap,
    edit: ImageEdit,
    pen: Pen,
    color: Color,
    onMark: (Mark) -> Unit,
    modifier: Modifier = Modifier,
) {
    var zoom by remember { mutableFloatStateOf(1f) }
    var pan by remember { mutableStateOf(Offset.Zero) }
    var fresh by remember { mutableStateOf<Mark?>(null) }
    val now by rememberUpdatedState(edit)
    val currentPen by rememberUpdatedState(pen)
    val currentColor by rememberUpdatedState(color)
    val finish by rememberUpdatedState(onMark)

    Canvas(
        modifier.fillMaxSize().clipToBounds().systemGestureExclusion().pointerInput(Unit) {
            val margin = 12.dp.toPx()
            fun viewport() = Viewport.fit(now.turnedCrop, size.toSize(), margin, zoom, pan)
            awaitEachGesture {
                val down = awaitFirstDown()
                down.consume()
                val view = viewport()
                val points = mutableListOf(view.toImage(down.position))
                var isZooming = false
                while (true) {
                    val event = awaitPointerEvent()
                    val fingers = event.changes.filter { it.pressed }
                    if (fingers.isEmpty()) break
                    if (fingers.size > 1) {
                        isZooming = true
                        fresh = null
                    }
                    if (isZooming) {
                        val old = viewport()
                        val factor = event.calculateZoom()
                        val center = event.calculateCentroid(useCurrent = false)
                        zoom = (zoom * factor).coerceIn(1f, MAX_ZOOM)
                        if (center.isValid()) {
                            // Die Stelle zwischen den Fingern bleibt unter den Fingern.
                            val target = viewport()
                            pan += center - target.toScreen(old.toImage(center)) + event.calculatePan()
                        }
                        pan = limited(pan, now.turnedCrop, size.toSize(), margin, zoom)
                    } else {
                        val change = fingers.first()
                        change.historical.forEach { points += view.toImage(it.position) }
                        points += view.toImage(change.position)
                        fresh = now.mark(currentPen, currentColor, points)
                    }
                    event.changes.forEach { it.consume() }
                }
                fresh?.let(finish)
                fresh = null
            }
        },
    ) {
        val view = Viewport.fit(edit.turnedCrop, size, 12.dp.toPx(), zoom, pan)
        val frame = view.toScreen(edit.turnedCrop)
        clipRect(frame.left, frame.top, frame.right, frame.bottom) {
            drawEdited(bitmap, fresh?.let { edit.copy(marks = edit.marks + it) } ?: edit, view)
        }
    }
}

private const val MAX_ZOOM = 6f

private fun Offset.isValid() = this != Offset.Unspecified

private fun limited(pan: Offset, area: Rect, view: Size, margin: Float, zoom: Float): Offset {
    val scale = Viewport.fit(area, view, margin, zoom).scale
    val roomX = max(0f, (area.width * scale - view.width) / 2 + margin)
    val roomY = max(0f, (area.height * scale - view.height) / 2 + margin)
    return Offset(pan.x.coerceIn(-roomX, roomX), pan.y.coerceIn(-roomY, roomY))
}

/** @param path Weg des Fingers im gedrehten Bild */
private fun ImageEdit.mark(pen: Pen, color: Color, path: List<Offset>): Mark? {
    val width = widthOf(pen)
    val points = if (pen == Pen.FREE) path else {
        val end = straightened(path.first(), path.last())
        // Nur angetippt: Ein gerader Strich braucht eine Richtung.
        if ((end - path.first()).getDistance() < width / 2) return null
        listOf(path.first(), end)
    }
    return Mark(pen, color, width, points.map(::unturned))
}

/** Rahmen zum Zuschneiden: Ecken und Kanten ziehen oder den ganzen Rahmen verschieben. */
@Composable
fun CroppingCanvas(bitmap: ImageBitmap, edit: ImageEdit, onCrop: (Rect) -> Unit, modifier: Modifier = Modifier) {
    val whole = Rect(Offset.Zero, edit.turnedSize)
    // Beim Ziehen nur hier; erst das Loslassen ist ein Schritt, den man zurücknehmen kann.
    var area by remember(edit) { mutableStateOf(edit.turnedCrop) }
    val finish by rememberUpdatedState(onCrop)
    val color = MaterialTheme.colorScheme.primary
    val rim = MaterialTheme.colorScheme.onPrimary
    Canvas(
        modifier.fillMaxSize().systemGestureExclusion().pointerInput(edit) {
            val margin = MARGIN.toPx()
            val reach = 36.dp.toPx()
            val smallest = 56.dp.toPx()
            awaitEachGesture {
                val down = awaitFirstDown()
                val view = Viewport.fit(whole, size.toSize(), margin)
                val grip = Grip.at(down.position, view.toScreen(area), reach) ?: return@awaitEachGesture
                down.consume()
                while (true) {
                    val change = awaitPointerEvent().changes.first()
                    if (!change.pressed) break
                    val way = (change.position - change.previousPosition) / view.scale
                    area = grip.drag(area, way, whole, smallest / view.scale)
                    change.consume()
                }
                finish(area)
            }
        },
    ) {
        val view = Viewport.fit(whole, size, MARGIN.toPx())
        drawEdited(bitmap, edit, view)
        val frame = view.toScreen(area)
        val picture = view.toScreen(whole)
        clipRect(picture.left, picture.top, picture.right, picture.bottom) {
            clipRect(frame.left, frame.top, frame.right, frame.bottom, ClipOp.Difference) {
                drawRect(Color.Black, alpha = 0.62f)
            }
        }
        // Mit Rand, denn der Rahmen liegt mal auf einem weißen, mal auf einem dunklen Screenshot.
        drawFrame(frame, rim, extra = 3.dp.toPx())
        drawFrame(frame, color, extra = 0f)
    }
}

private val MARGIN = 28.dp

private fun DrawScope.drawFrame(frame: Rect, color: Color, extra: Float) {
    drawRect(color, frame.topLeft, frame.size, style = Stroke(1.5.dp.toPx() + extra))
    val arm = min(22.dp.toPx(), min(frame.width, frame.height) / 3)
    val thick = 5.dp.toPx() + extra
    fun line(from: Offset, to: Offset) = drawLine(color, from, to, thick, StrokeCap.Round)
    for ((corner, inward) in listOf(
        frame.topLeft to Offset(1f, 1f), frame.topRight to Offset(-1f, 1f),
        frame.bottomLeft to Offset(1f, -1f), frame.bottomRight to Offset(-1f, -1f),
    )) {
        line(corner, corner + Offset(arm * inward.x, 0f))
        line(corner, corner + Offset(0f, arm * inward.y))
    }
    val half = arm * 0.6f
    line(frame.topCenter - Offset(half, 0f), frame.topCenter + Offset(half, 0f))
    line(frame.bottomCenter - Offset(half, 0f), frame.bottomCenter + Offset(half, 0f))
    line(frame.centerLeft - Offset(0f, half), frame.centerLeft + Offset(0f, half))
    line(frame.centerRight - Offset(0f, half), frame.centerRight + Offset(0f, half))
}

/** Welche Kanten des Rahmens der Finger hält; ohne Kante verschiebt er den ganzen Rahmen. */
internal data class Grip(val left: Boolean, val top: Boolean, val right: Boolean, val bottom: Boolean) {
    private val isMove get() = !left && !top && !right && !bottom

    fun drag(area: Rect, way: Offset, whole: Rect, smallest: Float): Rect {
        if (isMove) {
            val x = way.x.coerceIn(whole.left - area.left, whole.right - area.right)
            val y = way.y.coerceIn(whole.top - area.top, whole.bottom - area.bottom)
            return area.translate(x, y)
        }
        val leastWidth = min(smallest, whole.width)
        val leastHeight = min(smallest, whole.height)
        return Rect(
            left = if (left) (area.left + way.x).coerceIn(whole.left, max(whole.left, area.right - leastWidth)) else area.left,
            top = if (top) (area.top + way.y).coerceIn(whole.top, max(whole.top, area.bottom - leastHeight)) else area.top,
            right = if (right) (area.right + way.x).coerceIn(min(whole.right, area.left + leastWidth), whole.right) else area.right,
            bottom = if (bottom) (area.bottom + way.y).coerceIn(min(whole.bottom, area.top + leastHeight), whole.bottom) else area.bottom,
        )
    }

    companion object {
        /** @return null, wenn der Finger außerhalb liegt */
        fun at(finger: Offset, frame: Rect, reach: Float): Grip? {
            if (!frame.inflate(reach).contains(finger)) return null
            val toLeft = abs(finger.x - frame.left)
            val toRight = abs(finger.x - frame.right)
            val toTop = abs(finger.y - frame.top)
            val toBottom = abs(finger.y - frame.bottom)
            return Grip(
                left = toLeft < reach && toLeft <= toRight,
                top = toTop < reach && toTop <= toBottom,
                right = toRight < reach && toRight < toLeft,
                bottom = toBottom < reach && toBottom < toTop,
            )
        }
    }
}
