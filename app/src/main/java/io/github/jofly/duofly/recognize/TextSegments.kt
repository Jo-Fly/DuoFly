package io.github.jofly.duofly.recognize

import kotlin.math.max
import kotlin.math.min

/**
 * Eine freigestellte Textzeile: dunkle Schrift auf Weiß, ohne Rahmen und Farben, die Lücken zwischen
 * den Wörtern etwas verbreitert.
 */
internal class Snippet(
    val box: Box,
    val width: Int,
    val height: Int,
    val gray: ByteArray,
    /** Zu jeder Spalte des Ausschnitts die Spalte im Screenshot. */
    private val columns: IntArray,
    private val top: Int,
) {
    /** Rechnet einen Bereich des Ausschnitts in den Screenshot um. */
    fun toPage(area: Box) = Box(
        columns[area.left.coerceIn(columns.indices)], top + area.top,
        columns[area.right.coerceIn(columns.indices)], top + area.bottom,
    )
}

/**
 * Sucht Textzeilen im Bild, ohne sie zu lesen.
 *
 * Gebraucht wird das für Kyrillisch und Griechisch: Die schnelle Texterkennung kennt nur lateinische
 * Buchstaben und übersieht solche Zeilen manchmal ganz, und Tesseract kommt mit den Rahmen und Farben
 * von Duolingo nicht zurecht. Also werden Buchstaben als zusammenhängende Flecken gefunden, zu Zeilen
 * verbunden und sauber freigestellt.
 */
internal class TextSegments(private val page: Page) {
    private val dp = page.dp

    fun find(top: Int, bottom: Int): List<Snippet> {
        val y0 = top.coerceIn(0, page.height)
        val y1 = bottom.coerceIn(y0, page.height)
        if (y1 - y0 < 10 * dp) return emptyList()
        val blobs = blobs(y0, y1)
        val letters = blobs.filter { it.height in (5 * dp).toInt()..(25 * dp).toInt() && it.width <= 90 * dp }
        val rows = joinToRows(letters)
        val marks = blobs.filter { it.height < 5 * dp && it.width <= 12 * dp }
        return rows
            .map { row -> attachMarks(row, marks) }
            .filter { it.width >= 6 * dp && it.height in (7 * dp).toInt()..(30 * dp).toInt() }
            .sortedWith(compareBy({ it.top }, { it.left }))
            .map(::cutOut)
    }

    /** Buchstaben auf gleicher Höhe mit höchstens Wortabstand gehören zusammen; Kacheln bleiben getrennt. */
    private fun joinToRows(letters: List<Box>): List<Box> {
        val sorted = letters.sortedBy { it.left }
        val group = IntArray(sorted.size) { it }
        fun root(i: Int): Int {
            var r = i
            while (group[r] != r) r = group[r]
            group[i] = r
            return r
        }
        val gap = (13 * dp).toInt()
        for (i in sorted.indices) for (j in i + 1 until sorted.size) {
            val a = sorted[i]
            val b = sorted[j]
            if (b.left - a.right > gap + 40 * dp) break
            if (b.left - a.right > gap) continue
            val overlap = min(a.bottom, b.bottom) - max(a.top, b.top)
            if (overlap >= 0.45f * min(a.height, b.height)) group[root(j)] = root(i)
        }
        return sorted.indices.groupBy(::root).values.map { row -> row.map { sorted[it] }.reduce(Box::union) }
    }

    /** i-Punkte, Akzente, Punkt und Komma. */
    private fun attachMarks(row: Box, marks: List<Box>): Box {
        val near = Box(row.left, row.top - (5 * dp).toInt(), row.right + (6 * dp).toInt(), row.bottom + (3 * dp).toInt())
        return marks.filter { it.centerX in near.left..near.right && it.top >= near.top && it.bottom <= near.bottom }
            .fold(row, Box::union)
    }

    private fun cutOut(box: Box): Snippet {
        val margin = (4 * dp).toInt().coerceAtLeast(4)
        val inner = Box(
            (box.left - 2).coerceAtLeast(0), (box.top - 2).coerceAtLeast(0),
            (box.right + 2).coerceAtMost(page.width), (box.bottom + 2).coerceAtMost(page.height),
        )
        val histogram = IntArray(256)
        for (y in inner.top until inner.bottom) for (x in inner.left until inner.right) histogram[page.ink(x, y)]++
        val ground = histogram.indices.maxBy { histogram[it] }
        var seen = 0
        var strongest = 255
        // Nicht der allerdunkelste Punkt, sondern die kräftigsten zwei Prozent bestimmen Schwarz.
        while (strongest > ground + 1 && seen < inner.area / 50) seen += histogram[strongest--]
        val span = max(1, strongest - ground)
        fun level(x: Int, y: Int) = ((page.ink(x, y) - ground) * 255 / span).coerceIn(0, 255)

        val columns = columns(inner, margin) { x -> (inner.top until inner.bottom).none { y -> level(x, y) > 105 } }
        val height = inner.height + 2 * margin
        val gray = ByteArray(columns.size * height) { 255.toByte() }
        for (column in margin until columns.size - margin) {
            val x = columns[column]
            // Eingefügte Spalten bleiben weiß.
            if (column > margin && columns[column - 1] == x) continue
            for (y in inner.top until inner.bottom) {
                gray[(y - inner.top + margin) * columns.size + column] = (255 - level(x, y)).toByte()
            }
        }
        return Snippet(inner, columns.size, height, gray, columns, inner.top - margin)
    }

    /**
     * Die Spalten des Ausschnitts: Rand, Schrift und in jeder Wortlücke ein paar zusätzliche. Duolingos
     * Schrift setzt Wörter so eng, dass Tesseract sie sonst gern zusammenzieht.
     */
    private fun columns(inner: Box, margin: Int, isEmpty: (Int) -> Boolean): IntArray {
        val result = ArrayList<Int>(inner.width + 2 * margin + 40)
        repeat(margin) { result += inner.left }
        var x = inner.left
        while (x < inner.right) {
            val start = x
            while (x < inner.right && isEmpty(x)) result += x++
            if (start > inner.left && x < inner.right && x - start >= WORD_GAP * dp) {
                repeat((EXTRA_GAP * dp).toInt()) { result += x - 1 }
            }
            while (x < inner.right && !isEmpty(x)) result += x++
        }
        repeat(margin) { result += inner.right - 1 }
        return result.toIntArray()
    }

    /** Zusammenhängende dunkle Flecken, zeilenweise verbunden. */
    private fun blobs(y0: Int, y1: Int): List<Box> {
        val parent = ArrayList<Int>()
        val boxes = ArrayList<IntArray>()
        fun root(i: Int): Int {
            var r = i
            while (parent[r] != r) r = parent[r]
            var c = i
            while (parent[c] != r) c = parent[c].also { parent[c] = r }
            return r
        }

        var previous = ArrayList<IntArray>()
        for (y in y0 until y1) {
            val current = ArrayList<IntArray>()
            var x = 0
            var p = 0
            while (x < page.width) {
                if (page.ink(x, y) < LETTER_INK) {
                    x++
                    continue
                }
                val start = x
                while (x < page.width && page.ink(x, y) >= LETTER_INK) x++
                val id = parent.size
                parent += id
                boxes += intArrayOf(start, y, x, y + 1)
                current += intArrayOf(start, x, id)
                while (p < previous.size && previous[p][1] < start) p++
                var q = p
                while (q < previous.size && previous[q][0] <= x) {
                    val a = root(previous[q][2])
                    val b = root(id)
                    if (a != b) {
                        parent[b] = a
                        val boxA = boxes[a]
                        val boxB = boxes[b]
                        boxA[0] = min(boxA[0], boxB[0])
                        boxA[1] = min(boxA[1], boxB[1])
                        boxA[2] = max(boxA[2], boxB[2])
                        boxA[3] = max(boxA[3], boxB[3])
                    }
                    q++
                }
            }
            previous = current
        }
        return parent.indices.filter { parent[it] == it }.map { boxes[it].let { b -> Box(b[0], b[1], b[2], b[3]) } }
    }

    private companion object {
        /** Ab hier zählt ein Punkt als Schrift; Rahmen, Platzhalter und Kachelgrün liegen darunter. */
        const val LETTER_INK = 105

        /** Breitere Lücken trennen Wörter, schmalere nur Buchstaben (in dp). */
        const val WORD_GAP = 2.6f
        const val EXTRA_GAP = 3f
    }
}
