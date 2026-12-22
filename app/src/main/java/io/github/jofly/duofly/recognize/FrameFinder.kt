package io.github.jofly.duofly.recognize

import kotlin.math.min

/** Der Rahmen einer Wortkachel oder Antwortmöglichkeit. */
internal data class Frame(
    val box: Box,
    /** Farbig hinterlegt oder umrandet, also ausgewählt oder schon als Antwort bewertet. */
    val isTinted: Boolean,
)

/**
 * Findet die dünnen Rahmen um Wortkacheln und die Linien, auf denen Antworten abgelegt werden. Damit
 * lassen sich übrig gebliebene Wörter der Wortbank vom Satz unterscheiden.
 */
internal class FrameFinder(private val page: Page) {
    /** So weit kann der Rahmen über einem Wort ohne Ober- und Unterlängen („sowa“) liegen. */
    private val reach = (27 * page.dp).toInt()

    /** Der Rahmen um ein Wort, oder null, wenn darüber oder darunter keine durchgehende Linie liegt. */
    fun around(text: Box): Frame? {
        val left = text.left.coerceIn(0, page.width - 2)
        val right = text.right.coerceIn(left + 1, page.width - 1)
        val above = edge(left, right, text.top - 2, step = -1) ?: return null
        val below = edge(left, right, text.bottom + 1, step = 1) ?: return null
        val tintLimit = if (page.isDark) 12 else 24
        val isTinted = Page.distance(above.base, page.background) >= tintLimit || saturation(above.color) > 60
        return Frame(Box(endOf(above, left, -1), above.y, endOf(above, right, 1), below.y), isTinted)
    }

    /** Folgt der Rahmenlinie zur Seite, bis sie ihre Farbe verliert; einzelne Störpunkte zählen nicht. */
    private fun endOf(edge: Edge, start: Int, step: Int): Int {
        var end = start
        var x = start
        var misses = 0
        while (x in 0 until page.width && misses < 4) {
            if (Page.distance(page.color(x, edge.y), edge.color) <= EDGE_CONTRAST) {
                end = x
                misses = 0
            } else {
                misses++
            }
            x += step
        }
        return end
    }

    private class Edge(val y: Int, val base: Int, val color: Int)

    private fun edge(left: Int, right: Int, start: Int, step: Int): Edge? {
        if (start !in 0 until page.height) return null
        val base = commonColor(left, right, start)
        var y = start
        // Die Texterkennung misst Wörter oft etwas zu knapp; die Spitzen von b, d und l zählen nicht als Hindernis.
        val ownLetters = (4 * page.dp).toInt()
        repeat(reach) { distance ->
            if (y !in 0 until page.height) return null
            if (share(left, right, y, base) >= (if (distance < ownLetters) 0.85f else 0.1f)) {
                // Weiche Kanten: Die Linie kann erst ein, zwei Punkte weiter voll ausgeprägt sein.
                for (extra in 0..3) {
                    val row = y + step * extra
                    if (row in 0 until page.height && share(left, right, row, base) >= 0.85f) {
                        return Edge(row, base, page.color((left + right) / 2, row))
                    }
                }
                return null
            }
            y += step
        }
        return null
    }

    /**
     * Unterste Antwortlinie zwischen zwei Höhen: dünn, blass und fast über die ganze Breite. Gleich
     * darunter muss wieder Hintergrund kommen, sonst ist es die Oberkante eines Knopfs oder Kastens.
     */
    fun lowestRule(top: Int, bottom: Int): Int {
        val gap = (3 * page.dp).toInt()
        val lowest = min(bottom, page.height - gap) - 1
        for (y in lowest downTo top.coerceAtLeast(0)) {
            if (acrossPage(y) { it in EDGE_CONTRAST..RULE_CONTRAST } && acrossPage(y + gap) { it < EDGE_CONTRAST }) return y
        }
        return -1
    }

    /** Gilt [test] für den Farbabstand zum Hintergrund auf fast der ganzen Zeile? */
    private inline fun acrossPage(y: Int, test: (Int) -> Boolean): Boolean {
        val from = (page.width * 0.07f).toInt()
        val to = (page.width * 0.93f).toInt()
        var hits = 0
        var total = 0
        for (x in from until to step 3) {
            if (test(Page.distance(page.color(x, y), page.background))) hits++
            total++
        }
        return hits >= total * 0.9f
    }

    private fun share(left: Int, right: Int, y: Int, base: Int): Float {
        var different = 0
        var total = 0
        var x = left
        while (x <= right) {
            if (Page.distance(page.color(x, y), base) >= EDGE_CONTRAST) different++
            total++
            x += 2
        }
        return different.toFloat() / total
    }

    private fun commonColor(left: Int, right: Int, y: Int): Int {
        val counts = HashMap<Int, Int>()
        for (x in left..right) counts.merge(page.color(x, y) and 0xF0F0F0, 1, Int::plus)
        val key = counts.maxBy { it.value }.key
        for (x in left..right) if (page.color(x, y) and 0xF0F0F0 == key) return page.color(x, y)
        return page.background
    }

    private fun saturation(c: Int): Int {
        val r = c shr 16 and 255
        val g = c shr 8 and 255
        val b = c and 255
        return maxOf(r, g, b) - minOf(r, g, b)
    }

    private companion object {
        const val EDGE_CONTRAST = 12
        const val RULE_CONTRAST = 70
    }
}
