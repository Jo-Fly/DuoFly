package io.github.jofly.duofly.recognize

import java.text.Normalizer
import java.util.Locale

/** Vereinfacht Texte so, dass Groß- und Kleinschreibung, Akzente und Satzzeichen keine Rolle mehr spielen. */
object TextKey {
    private val MARKS = Regex("\\p{M}+")
    private val NOT_LETTERS = Regex("[^\\p{L}\\p{N}\\n]+")
    private val WORD = Regex("\\p{L}+(?:['’]\\p{L}+)*")

    /** Zum Suchen und Vergleichen; Zeilen bleiben erhalten, denn die erste ist der Satz in der Lernsprache. */
    fun of(text: String): String = fold(text)
        .replace(NOT_LETTERS, " ")
        .split('\n')
        .joinToString("\n") { it.trim() }
        .trim()

    fun fold(text: String): String =
        Normalizer.normalize(text.lowercase(Locale.ROOT), Normalizer.Form.NFD)
            .replace(MARKS, "")
            .replace("ß", "ss").replace("æ", "ae").replace("œ", "oe").replace('ς', 'σ')

    /** Wie viele Buchstaben man ändern, einfügen oder weglassen muss, um von [a] nach [b] zu kommen. */
    fun distance(a: String, b: String): Int = UiText.editDistance(a, b)

    /** Wörter in Kleinschreibung mit Akzenten; Apostrophe gehören dazu („can't“, „l'eau“). */
    fun words(text: String): List<String> =
        WORD.findAll(text).map { it.value.lowercase(Locale.ROOT).replace('’', '\'') }.toList()
}
