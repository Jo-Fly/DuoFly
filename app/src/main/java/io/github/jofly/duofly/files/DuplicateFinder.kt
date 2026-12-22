package io.github.jofly.duofly.files

import io.github.jofly.duofly.data.KeptApart
import io.github.jofly.duofly.data.TextEntry
import kotlin.math.abs
import kotlin.math.max

/** Bilder mit demselben oder fast demselben Satz, in der Reihenfolge der Lernreihe. */
data class DuplicateGroup(val ids: List<Long>, val isExact: Boolean)

/**
 * Findet doppelte Texte in einer Sprache.
 *
 * Verglichen wird nur der Satz in der Lernsprache (erste Zeile), denn dieselbe Übung taucht mit anderen
 * Aufgaben und leicht anderen Übersetzungen wieder auf. „Ähnlich“ fängt Lesefehler und Tippfehler ab.
 */
object DuplicateFinder {
    private const val SIMILAR = 0.9
    private const val RARE_WORDS = 3
    private const val MAX_CANDIDATES = 400

    fun find(entries: List<TextEntry>, keptApart: Collection<KeptApart> = emptyList()): List<DuplicateGroup> {
        val order = entries.withIndex().associate { (index, entry) -> entry.id to index }
        val byText = LinkedHashMap<String, MutableList<Long>>()
        for (entry in entries) {
            val sentence = entry.searchText.substringBefore('\n').trim()
            if (sentence.count { it.isLetter() } >= 2) byText.getOrPut(sentence) { ArrayList() } += entry.id
        }
        val apart = keptApart.mapTo(HashSet()) { it.firstId to it.secondId }
        fun mayJoin(a: Long, b: Long) = (minOf(a, b) to maxOf(a, b)) !in apart

        val groups = Groups()
        for (ids in byText.values) for (i in ids.indices) for (j in i + 1 until ids.size) {
            if (mayJoin(ids[i], ids[j])) groups.join(ids[i], ids[j])
        }
        for ((a, b) in similarSentences(byText.keys.toList())) {
            for (first in byText.getValue(a)) for (second in byText.getValue(b)) {
                if (mayJoin(first, second)) groups.join(first, second)
            }
        }
        val textOf = byText.flatMap { (text, ids) -> ids.map { it to text } }.toMap()
        return groups.all()
            .map { ids -> DuplicateGroup(ids.sortedBy(order::getValue), ids.map(textOf::getValue).distinct().size == 1) }
            .sortedWith(compareByDescending<DuplicateGroup> { it.isExact }.thenBy { order.getValue(it.ids.first()) })
    }

    /** Vergleicht nur Sätze, die ein seltenes Wort teilen; jeder mit jedem wäre bei tausenden zu langsam. */
    private fun similarSentences(sentences: List<String>): List<Pair<String, String>> {
        val words = sentences.map { it.split(' ').toSet() }
        val index = HashMap<String, MutableList<Int>>()
        words.forEachIndexed { i, set -> set.forEach { index.getOrPut(it) { ArrayList() } += i } }
        val result = ArrayList<Pair<String, String>>()
        for (i in sentences.indices) {
            val rare = words[i].filter { index.getValue(it).size > 1 }.sortedBy { index.getValue(it).size }.take(RARE_WORDS)
            val candidates = rare.flatMapTo(LinkedHashSet()) { index.getValue(it).take(MAX_CANDIDATES) }
            for (j in candidates) if (j > i && isSimilar(sentences[i], sentences[j])) {
                result += sentences[i] to sentences[j]
            }
        }
        return result
    }

    fun isSimilar(a: String, b: String): Boolean {
        val longer = max(a.length, b.length)
        val allowed = (longer * (1 - SIMILAR) + 1e-9).toInt()
        if (allowed == 0 || abs(a.length - b.length) > allowed) return false
        return isWithin(a, b, allowed)
    }

    /** Bearbeitungsabstand höchstens [limit]? Rechnet nur einen schmalen Streifen der Tabelle aus. */
    private fun isWithin(a: String, b: String, limit: Int): Boolean {
        val far = limit + 1
        var previous = IntArray(b.length + 1) { if (it <= limit) it else far }
        for (i in 1..a.length) {
            val current = IntArray(b.length + 1) { far }
            if (i <= limit) current[0] = i
            var best = current[0]
            for (j in max(1, i - limit)..minOf(b.length, i + limit)) {
                val change = previous[j - 1] + if (a[i - 1] == b[j - 1]) 0 else 1
                current[j] = minOf(change, previous[j] + 1, current[j - 1] + 1, far)
                best = minOf(best, current[j])
            }
            if (best > limit) return false
            previous = current
        }
        return previous[b.length] <= limit
    }

    private class Groups {
        private val parent = HashMap<Long, Long>()

        private fun root(id: Long): Long {
            var current = parent.getOrPut(id) { id }
            while (parent.getValue(current) != current) current = parent.getValue(current)
            parent[id] = current
            return current
        }

        fun join(a: Long, b: Long) {
            parent[root(b)] = root(a)
        }

        fun all(): List<List<Long>> = parent.keys.toList().groupBy(::root).values.filter { it.size > 1 }
    }
}
