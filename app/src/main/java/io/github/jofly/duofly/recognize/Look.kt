package io.github.jofly.duofly.recognize

import kotlin.math.max

/**
 * Ein stark verkleinerter Screenshot, um zwei schnell zu vergleichen.
 *
 * @param cells Farben, zeilenweise, [WIDTH] mal [HEIGHT]
 */
class Look(private val cells: IntArray) {
    init {
        require(cells.size == WIDTH * HEIGHT)
    }

    private val background = (HEIGHT / 5 until HEIGHT / 2).map { cells[it * WIDTH] }
        .groupingBy { it and 0xF8F8F8 }.eachCount().maxBy { it.value }.key

    /** Wenige Farben, wie bei einer Seite voller Text; ein Foto oder Video hat viele. */
    val isPlain: Boolean by lazy {
        val counts = cells.toList().groupingBy { it and 0xF0F0F0 }.eachCount().values.sortedDescending()
        counts.take(PLAIN_COLORS).sum() >= cells.size * PLAIN_SHARE
    }

    /**
     * Zeigen beide dieselbe Übung? Tippt man in Duolingo ein Wort an, legt sich ein graues Fenster mit
     * Übersetzungen darüber; alles andere bleibt, wie es war, auch Fortschritt und Herzen ganz oben.
     *
     * @param sharedWords Anteil der gelesenen Wörter, die in beiden stehen; null, wenn nicht beide gelesen sind
     */
    fun showsSameExercise(other: Look, sharedWords: Float?): Boolean {
        if (likeness(other, HEADER) < SAME_HEADER) return false
        val exercise = likeness(other, EXERCISE)
        return if (sharedWords == null) exercise >= SAME_WITHOUT_WORDS else exercise >= SAME_EXERCISE && sharedWords >= SAME_WORDS
    }

    /** Anteil gleicher Stellen, wobei leerer Hintergrund in beiden nicht mitzählt. */
    internal fun likeness(other: Look, part: ClosedFloatingPointRange<Float>): Float {
        var drawn = 0
        var same = 0
        for (i in (part.start * HEIGHT).toInt() * WIDTH until (part.endInclusive * HEIGHT).toInt() * WIDTH) {
            val a = cells[i]
            val b = other.cells[i]
            if (Page.distance(a, background) <= DRAWN && Page.distance(b, other.background) <= DRAWN) continue
            drawn++
            if (Page.distance(a, b) <= DRAWN) same++
        }
        return same.toFloat() / max(1, drawn)
    }

    companion object {
        const val WIDTH = 72
        const val HEIGHT = 160

        /** Fortschrittsbalken und Herzen, ohne die Uhrzeit darüber. */
        internal val HEADER = 0.04f..0.09f

        /** Zwischen Kopfzeile und dem grünen oder roten Feld mit der Lösung. */
        internal val EXERCISE = 0.1f..0.76f
        private const val DRAWN = 26
        private const val SAME_HEADER = 0.85f
        private const val SAME_EXERCISE = 0.5f
        private const val SAME_WITHOUT_WORDS = 0.7f
        private const val SAME_WORDS = 0.5f
        private const val PLAIN_COLORS = 5
        private const val PLAIN_SHARE = 0.6f
    }
}
