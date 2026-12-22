package io.github.jofly.duofly.recognize

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

data class Box(val left: Int, val top: Int, val right: Int, val bottom: Int) {
    val width: Int get() = right - left
    val height: Int get() = bottom - top
    val centerX: Int get() = (left + right) / 2
    val centerY: Int get() = (top + bottom) / 2
    val area: Int get() = max(0, width) * max(0, height)

    fun intersect(other: Box) =
        Box(max(left, other.left), max(top, other.top), min(right, other.right), min(bottom, other.bottom))

    fun union(other: Box) =
        Box(min(left, other.left), min(top, other.top), max(right, other.right), max(bottom, other.bottom))

    /** Anteil dieser Fläche, den [other] überdeckt. */
    fun coveredBy(other: Box): Float {
        val common = intersect(other)
        return if (area == 0 || common.width <= 0 || common.height <= 0) 0f else common.area.toFloat() / area
    }
}

/** Ein gelesenes Wort; [confidence] liegt zwischen 0 und 1. */
data class Word(val text: String, val confidence: Float, val box: Box)

/** Eine gelesene Zeile. */
data class Line(val words: List<Word>) {
    val text: String = words.joinToString(" ") { it.text }
    val box: Box = words.map { it.box }.reduce(Box::union)
    val confidence: Float = words.map { it.confidence }.average().toFloat()
}

/** Die Bildpunkte eines Screenshots, unabhängig von Android, damit sich die Auswertung am PC testen lässt. */
class Page(val width: Int, val height: Int, private val argb: IntArray) {
    init {
        require(argb.size >= width * height)
    }

    /** Ein „dp“ auf einem üblichen Handy; alle Abstände der Duolingo-Oberfläche richten sich danach. */
    val dp: Float = min(width, height) / 411f

    /** Hintergrund der Übungsseite, abgelesen am linken Rand, der immer frei ist. */
    val background: Int = commonColor(edgeX, (height * 0.2f).toInt(), (height * 0.5f).toInt())

    val isDark: Boolean = maxChannel(background) < 110

    val edgeX: Int get() = (width * 0.015f).toInt()

    fun color(x: Int, y: Int): Int = argb[y * width + x]

    /**
     * Wie stark sich ein Punkt vom reinen Seitenhintergrund abhebt (0 bis 255). Farbige Schrift zählt
     * dabei wie schwarze, die hellgrauen Rahmen und Platzhalter dagegen kaum.
     */
    fun ink(x: Int, y: Int): Int {
        val c = argb[y * width + x]
        return if (isDark) maxChannel(c) else 255 - min(c shr 16 and 255, min(c shr 8 and 255, c and 255))
    }

    fun looksLikeBackground(x: Int, y: Int, tolerance: Int = 20) = distance(color(x, y), background) <= tolerance

    private fun commonColor(x: Int, fromY: Int, toY: Int): Int {
        val counts = HashMap<Int, Int>()
        for (y in fromY until toY step 2) {
            val key = argb[y * width + x] and 0xF8F8F8
            counts[key] = (counts[key] ?: 0) + 1
        }
        val key = counts.maxByOrNull { it.value }?.key ?: return -1
        for (y in fromY until toY step 2) if (argb[y * width + x] and 0xF8F8F8 == key) return argb[y * width + x]
        return -1
    }

    companion object {
        fun maxChannel(c: Int): Int = max(c shr 16 and 255, max(c shr 8 and 255, c and 255))

        /** Größter Unterschied in einem der drei Farbkanäle. */
        fun distance(a: Int, b: Int): Int = max(
            abs((a shr 16 and 255) - (b shr 16 and 255)),
            max(abs((a shr 8 and 255) - (b shr 8 and 255)), abs((a and 255) - (b and 255))),
        )
    }
}
