package io.github.jofly.duofly.recognize

import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max

/**
 * Schätzt, wie wahrscheinlich ein Wort in einer Sprache ist: bekannte Wörter aus [Vocabulary] sicher,
 * unbekannte anhand ihrer Buchstabenfolgen („-zione“, „-tion“, „ř“ …).
 */
internal class LanguageModel(vocabulary: String) {
    private val words: Set<String> = vocabulary.split(Regex("\\s+")).filterTo(HashSet()) { it.isNotEmpty() }
    private val folded: Set<String> = words.mapTo(HashSet(), TextKey::fold)

    private val singles = HashMap<Char, Int>()
    private val pairs = HashMap<String, Int>()
    private val triples = HashMap<String, Int>()
    private var letters = 0

    init {
        for (word in words) forEachTriple(word) { a, b, c ->
            singles.increment(c)
            pairs.increment("$b$c")
            triples.increment("$a$b$c")
            letters++
        }
    }

    fun knows(word: String): Boolean = word in words

    /** Natürlicher Logarithmus der Wahrscheinlichkeit; größer heißt: passt besser. */
    fun score(word: String): Double {
        val whole = scoreWhole(word)
        val split = word.indexOf('\'')
        if (split < 0 || word in words) return whole
        // „l'eau“, „dell'acqua“: Kürzung und Wort einzeln betrachten.
        val parts = scoreWhole(word.substring(0, split + 1)) + scoreWhole(word.substring(split + 1))
        return max(whole, parts)
    }

    private fun scoreWhole(word: String): Double {
        val known = when {
            word in words -> KNOWN_SHARE / words.size
            TextKey.fold(word) in folded -> KNOWN_SHARE / words.size / 4
            else -> 0.0
        }
        return ln(known + (1 - KNOWN_SHARE) * exp(spelling(word)))
    }

    private fun spelling(word: String): Double {
        var sum = 0.0
        forEachTriple(word) { a, b, c ->
            val single = ((singles[c] ?: 0) + 0.05) / (letters + 0.05 * ALPHABET)
            val pair = ((pairs["$b$c"] ?: 0) + 3 * single) / ((singlesBefore(b)) + 3)
            val triple = ((triples["$a$b$c"] ?: 0) + 2 * pair) / ((pairs["$a$b"] ?: startPairs(a, b)) + 2)
            sum += ln(triple)
        }
        return sum
    }

    private fun singlesBefore(b: Char): Int = if (b == EDGE) words.size else singles[b] ?: 0

    private fun startPairs(a: Char, b: Char): Int = if (a == EDGE && b == EDGE) words.size else 0

    private inline fun forEachTriple(word: String, action: (Char, Char, Char) -> Unit) {
        var a = EDGE
        var b = EDGE
        for (c in word) {
            action(a, b, c)
            a = b
            b = c
        }
        action(a, b, EDGE)
    }

    private fun <K> HashMap<K, Int>.increment(key: K) {
        this[key] = (this[key] ?: 0) + 1
    }

    private companion object {
        const val EDGE = '|'
        const val KNOWN_SHARE = 0.7
        const val ALPHABET = 60
    }
}
