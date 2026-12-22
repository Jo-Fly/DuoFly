package io.github.jofly.duofly.recognize

import io.github.jofly.duofly.data.Language
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Misst die Trefferquote an rund 260 Sätzen. Als sie noch ganz unabhängig von den Wortlisten waren, gab
 * es einen falschen und drei unsichere unter 243; seitdem sind die Listen gewachsen.
 *
 * Ein unsicheres Bild landet im Eingang und kostet einen Fingertipp; ein falsch einsortiertes muss man
 * erst finden. Darum darf „sicher, aber falsch“ praktisch nicht vorkommen.
 */
class LanguageAccuracyTest {

    private class Tally {
        var total = 0
        val wrong = ArrayList<String>()
        val unsure = ArrayList<String>()

        fun add(text: String, expected: Language, result: Judgement) {
            total++
            val line = "$text -> ${result.language} ${"%.2f".format(result.certainty)}"
            if (!result.isCertain) unsure += line else if (result.language != expected) wrong += line
        }

        fun check(name: String, maxWrong: Int, maxUnsureShare: Double) {
            println("$name: $total Sätze, ${wrong.size} falsch, ${unsure.size} unsicher")
            (wrong.map { "FALSCH   $it" } + unsure.map { "unsicher $it" }).forEach { println("   $it") }
            assertTrue("$name: falsch $wrong", wrong.size <= maxWrong)
            assertTrue("$name: unsicher $unsure", unsure.size <= total * maxUnsureShare)
        }
    }

    @Test
    fun `Satz mit Übersetzung`() {
        val tally = Tally()
        for (entry in Sentences.withMeaning) {
            val lines = listOf(Evidence(entry.sentence), Evidence(entry.meaning!!, isExercise = false))
            val clues = Clues(entry.interfaceLanguage, showsTranslation = true)
            tally.add(entry.sentence, entry.language, LanguageJudge.judge(lines, clues))
        }
        tally.check("Mit Übersetzung", maxWrong = 0, maxUnsureShare = 0.02)
    }

    @Test
    fun `Hörübung nur mit dem Satz`() {
        val tally = Tally()
        for (entry in Sentences.withMeaning) {
            val clues = Clues(entry.interfaceLanguage, exerciseIsForeign = true)
            tally.add(entry.sentence, entry.language, LanguageJudge.judge(listOf(Evidence(entry.sentence)), clues))
        }
        tally.check("Hören", maxWrong = 1, maxUnsureShare = 0.05)
    }

    @Test
    fun `Lückentext nur mit dem Satz`() {
        val tally = Tally()
        for (entry in Sentences.withMeaning) {
            val clues = Clues(entry.interfaceLanguage)
            tally.add(entry.sentence, entry.language, LanguageJudge.judge(listOf(Evidence(entry.sentence)), clues))
        }
        tally.check("Lückentext", maxWrong = 1, maxUnsureShare = 0.07)
    }

    @Test
    fun `Englischkurs ohne Übersetzung`() {
        val tally = Tally()
        for (sentence in Sentences.englishOnly) {
            tally.add(sentence, Language.ENGLISH, LanguageJudge.judge(listOf(Evidence(sentence)), Clues("en")))
            val words = sentence.trimEnd('.', '?').split(' ')
            val withBank = listOf(Evidence(sentence), Evidence(words.takeLast(2).joinToString(" "), weight = 0.5))
            tally.add("$sentence (+Kacheln)", Language.ENGLISH, LanguageJudge.judge(withBank, Clues("en")))
        }
        tally.check("Nur Englisch", maxWrong = 0, maxUnsureShare = 0.1)
    }

    @Test
    fun `nur die Übersetzung sichtbar`() {
        val tally = Tally()
        for (entry in Sentences.withMeaning.filter { it.interfaceLanguage == "en" }) {
            val lines = listOf(Evidence(entry.meaning!!, isExercise = false))
            tally.add(entry.meaning, entry.language, LanguageJudge.judge(lines, Clues("en", showsTranslation = true)))
        }
        println("Nur Übersetzung: ${tally.total} Sätze, ${tally.wrong.size} vorschnell entschieden")
        assertTrue("vorschnell entschieden: ${tally.wrong}", tally.wrong.isEmpty())
    }
}
