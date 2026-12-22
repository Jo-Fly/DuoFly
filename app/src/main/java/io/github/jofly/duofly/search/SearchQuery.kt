package io.github.jofly.duofly.search

import io.github.jofly.duofly.data.Language
import io.github.jofly.duofly.recognize.TextKey

/** Wie genau ein Suchwort eine Fundstelle trifft. */
internal enum class Fit { NONE, INSIDE, START, WHOLE }

/** Die Wörter einer Sucheingabe. Was in Anführungszeichen steht, muss am Stück vorkommen. */
class SearchQuery(input: String) {
    internal val words: List<SearchWord>

    init {
        val parts = PART.findAll(input).map { it.value }.toList()
        // Endet die Eingabe mitten im Wort, wird daran vermutlich noch getippt.
        val isTyping = input.lastOrNull()?.isLetterOrDigit() == true
        words = parts.mapIndexed { i, part ->
            SearchWord(TextKey.of(part).filter { it.isLetterOrDigit() }, isOpen = isTyping && i == parts.lastIndex)
        }.filter { it.key.isNotEmpty() }.distinctBy { it.key }
    }

    val isEmpty: Boolean get() = words.isEmpty()
    val isSingleWord: Boolean get() = words.size == 1

    /** Alle Wörter hintereinander, um den ganzen Ausdruck zu erkennen. */
    internal val phrase: String = words.joinToString("") { it.key }

    /**
     * Fundstellen in [original], um sie hervorzuheben.
     *
     * @param isExact false zeigt für Wörter, die nicht vorkommen, die ähnlichsten
     */
    fun marks(original: String, language: Language, isExact: Boolean): List<IntRange> {
        val plain = Traced.of(original)
        val spoken = Sound.of(language)?.let { it to it.ofText(plain) }
        return words.flatMap { word ->
            val direct = plain.find(word.key, word.isOpen)
            val found = direct.ifEmpty { spoken?.let { (sound, text) -> word.spoken(sound).flatMap { text.find(it, false) } }.orEmpty() }
            when {
                found.isNotEmpty() || isExact -> found
                else -> plain.findSimilar(word, word.key)
                    .ifEmpty { spoken?.let { (sound, text) -> word.spoken(sound).flatMap { text.findSimilar(word, it) } }.orEmpty() }
            }
        }
    }

    /** Von allen Fundstellen die genauesten: Steht das ganze Wort da, zählen Wortteile nicht. */
    private fun Traced.find(key: String, isOpen: Boolean): List<IntRange> {
        val best = bestFit(text, key, isOpen)
        val result = ArrayList<IntRange>()
        if (best != Fit.NONE) forEachMatch(text, key, isOpen) { start, end, fit -> if (fit == best) result += toOriginal(start, end) }
        return result
    }

    private fun Traced.findSimilar(word: SearchWord, key: String): List<IntRange> {
        val distances = WORD.findAll(text).map { it.range to word.distance(key, it.value) }.filter { it.second != null }.toList()
        val best = distances.minOfOrNull { it.second!! }
        return distances.filter { it.second == best }.map { (range, _) -> toOriginal(range.first, range.last + 1) }
    }

    private companion object {
        val PART = Regex("[\"„“”«»][^\"„“”«»]+[\"„“”«»]|\\S+")
        val WORD = Regex("[^ \n]+")
    }
}

/**
 * Ein Suchwort in vereinfachter Form.
 *
 * @param isOpen wird vielleicht noch getippt; dann genügt schon der erste Buchstabe
 */
internal class SearchWord(val key: String, val isOpen: Boolean) {
    private val spellings: Map<Sound, List<String>> = Sound.entries.associateWith { it.ofTyped(key) }

    fun spoken(sound: Sound): List<String> = spellings.getValue(sound)

    /** So viele falsche Buchstaben gelten noch als ähnlich. */
    private val slack = when {
        key.length < 4 -> 0
        key.length < 8 -> 1
        else -> 2
    }

    /** Lohnt sich der Vergleich mit einem Wort dieser Länge? Umschriften sind bis zu drei Zeichen kürzer oder länger. */
    fun mayResemble(length: Int): Boolean =
        slack > 0 && length >= key.length - slack - 3 && (isOpen || length <= key.length + slack + 3)

    /** @return Zahl der Tippfehler zwischen [key] und [word]; null, wenn es zu viele sind */
    fun distance(key: String, word: String): Int? {
        // Halb getippte Wörter nur mit dem Anfang vergleichen.
        val other = if (isOpen && key.length > 4) word.take(key.length) else word
        if (slack == 0 || kotlin.math.abs(other.length - key.length) > slack) return null
        return TextKey.distance(key, other).takeIf { it <= slack }
    }
}

internal val Char.isGap: Boolean get() = this == ' ' || this == '\n'

internal fun bestFit(text: String, key: String, isOpen: Boolean): Fit {
    var best = Fit.NONE
    forEachMatch(text, key, isOpen) { _, _, fit -> if (fit > best) best = fit }
    return best
}

/** Kommen die Wörter genau in dieser Reihenfolge vor? Das letzte darf unvollständig sein. */
internal fun containsPhrase(text: String, phrase: String): Boolean {
    var start = text.indexOf(phrase[0])
    while (start >= 0) {
        if ((start == 0 || text[start - 1].isGap) && endOfMatch(text, start, phrase) >= 0) return true
        start = text.indexOf(phrase[0], start + 1)
    }
    return false
}

/**
 * Geht alle Stellen durch, an denen [key] in [text] steht. Dazwischen dürfen Wortlücken liegen, wenn ganze
 * Wörter getroffen sind: „cant“ findet „can’t“, „zuhause“ findet „zu Hause“.
 */
internal inline fun forEachMatch(text: String, key: String, isOpen: Boolean, onMatch: (start: Int, end: Int, fit: Fit) -> Unit) {
    var start = text.indexOf(key[0])
    while (start >= 0) {
        val end = endOfMatch(text, start, key)
        if (end >= 0) {
            val fit = fitAt(text, start, end, key, isOpen)
            if (fit != Fit.NONE) onMatch(start, end, fit)
        }
        start = text.indexOf(key[0], start + 1)
    }
}

/** @return die Stelle hinter der Fundstelle oder -1 */
internal fun endOfMatch(text: String, start: Int, key: String): Int {
    var i = start
    for (char in key) {
        while (i > start && i < text.length && text[i] == ' ') i++
        if (i == text.length || text[i] != char) return -1
        i++
    }
    return i
}

internal fun fitAt(text: String, start: Int, end: Int, key: String, isOpen: Boolean): Fit {
    val startsWord = start == 0 || text[start - 1].isGap
    val endsWord = end == text.length || text[end].isGap
    return when {
        startsWord && endsWord -> Fit.WHOLE
        end - start > key.length -> Fit.NONE
        startsWord && (key.length > 1 || isOpen) -> Fit.START
        // Zwei Buchstaben stecken in fast jedem Satz irgendwo mittendrin.
        key.length > 2 -> Fit.INSIDE
        else -> Fit.NONE
    }
}
