package io.github.jofly.duofly.recognize

import io.github.jofly.duofly.data.Language
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max

/** Eine Textzeile aus dem Übungsbereich; [weight] sinkt, wenn die Texterkennung unsicher war. */
data class Evidence(val text: String, val weight: Double = 1.0, val isExercise: Boolean = true)

/** Was außer dem Text für oder gegen eine Sprache spricht. */
data class Clues(
    /** Kürzel der Sprache, in der Duolingo selbst eingestellt ist, falls erkennbar. */
    val interfaceLanguage: String? = null,
    /** Die Übung zeigt ausdrücklich eine Übersetzung („Bedeutung:“, „Übersetze diesen Satz“). */
    val showsTranslation: Boolean = false,
    /** Beim Hören und Nachsprechen steht in der Übung selbst nur die Lernsprache. */
    val exerciseIsForeign: Boolean = false,
    /** Sprache des zeitlich nächsten Screenshots. */
    val neighbour: Language? = null,
)

data class Judgement(
    val language: Language?,
    /** 0 bis 1 */
    val certainty: Double,
    /** Je Zeile: größer als 0 heißt Lernsprache, kleiner als 0 heißt Übersetzung. */
    val foreignness: List<Double>,
) {
    val isCertain: Boolean get() = language != null && certainty >= 0.9
}

/**
 * Entscheidet, welche Sprache gelernt wird.
 *
 * In den meisten Übungen stehen zwei Sprachen nebeneinander: die gelernte und die Übersetzung. Deshalb
 * wird für jede mögliche Lernsprache gefragt, wie gut sie *zusammen mit der Übersetzungssprache* alle
 * Zeilen erklärt. Ein einzelnes Wort kann dabei nie den Ausschlag gegen den ganzen Rest geben.
 */
object LanguageJudge {
    private const val GREEK = "el"
    private val models: Map<String, LanguageModel> by lazy {
        (Vocabulary.latinScript + Vocabulary.cyrillicScript).mapValues { LanguageModel(it.value) }
    }
    private val codes = listOf(Vocabulary.GERMAN) + Language.entries.map { it.code }

    /** So viel kann ein einzelnes Wort höchstens beitragen; weniger, wenn es in keiner Wortliste steht. */
    private const val WORD_LIMIT = 5.0
    private const val UNKNOWN_WORD_LIMIT = 3.0
    private const val FOREIGN_SEEN = 3.0
    private const val UNEXPECTED = 6.0
    private const val NEIGHBOUR_BONUS = 2.0
    private const val PURE_GUESS = 0.3

    /** @param known feststehende Sprache; dann wird nur noch der Satz von der Übersetzung getrennt */
    fun judge(lines: List<Evidence>, clues: Clues = Clues(), known: Language? = null): Judgement {
        val scores = lines.map { line -> scoreLine(line) }
        val bases = clues.interfaceLanguage?.let(::listOf) ?: listOf("en", Vocabulary.GERMAN)
        val options = (known?.let(::listOf) ?: Language.entries).map { language ->
            bases.map { base -> Option(language, base, explain(language, base, lines, scores, clues)) }
                .maxBy { it.score }
        }
        val best = options.maxBy { it.score }
        val certainty = 1.0 / options.sumOf { exp(it.score - best.score) }
        val foreignness = lines.mapIndexed { i, line ->
            when {
                best.language.code == best.base -> 1.0
                clues.exerciseIsForeign && line.isExercise -> WORD_LIMIT
                else -> scores[i].getValue(best.language.code) - scores[i].getValue(best.base)
            }
        }
        return Judgement(best.language.takeIf { certainty >= PURE_GUESS }, certainty, foreignness)
    }

    private class Option(val language: Language, val base: String, val score: Double)

    private fun explain(
        language: Language,
        base: String,
        lines: List<Evidence>,
        scores: List<Map<String, Double>>,
        clues: Clues,
    ): Double {
        val explained = lines.indices.sumOf { i ->
            val isForeign = clues.exerciseIsForeign && lines[i].isExercise
            max(scores[i].getValue(language.code), if (isForeign) Double.NEGATIVE_INFINITY else scores[i].getValue(base))
        }
        val foreign = scores.sumOf { max(0.0, it.getValue(language.code) - it.getValue(base)) }
        val exerciseWords = lines.filter { it.isExercise && it.weight > 0.3 }.sumOf { TextKey.words(it.text).size }
        val surprise = when {
            // Fortgeschrittene Kurse kommen ganz ohne Übersetzung aus; dann steht der Satz aber in der Übung.
            language.code == base -> if (clues.showsTranslation || exerciseWords < 2) UNEXPECTED else 0.0
            foreign >= FOREIGN_SEEN || clues.showsTranslation -> 0.0
            else -> UNEXPECTED
        }
        val bonus = if (language == clues.neighbour) NEIGHBOUR_BONUS else 0.0
        return explained - surprise + bonus + ln(expected(language, clues.interfaceLanguage))
    }

    /**
     * Welche Kurse es für welche Oberfläche gibt: Latein, Tschechisch, Russisch, Ukrainisch und
     * Griechisch lernt man über Englisch, die anderen meist über Deutsch.
     */
    private fun expected(language: Language, interfaceLanguage: String?): Double = when (interfaceLanguage) {
        "en" -> when (language) {
            Language.FRENCH, Language.ITALIAN, Language.SPANISH -> 0.02
            Language.ENGLISH -> 0.09
            else -> 0.17
        }
        Vocabulary.GERMAN -> when (language) {
            Language.FRENCH, Language.ITALIAN, Language.SPANISH, Language.ENGLISH -> 0.24
            else -> 0.008
        }
        null -> 0.11
        else -> if (language.code == interfaceLanguage) 0.9 else 0.0125
    }

    private fun scoreLine(line: Evidence): Map<String, Double> {
        val total = codes.associateWithTo(HashMap()) { 0.0 }
        for (word in TextKey.words(line.text)) {
            val scores = scoreWord(word)
            val weight = if (word.length <= 2 && models.none { it.value.knows(word) }) 0.3 else 1.0
            for ((code, score) in scores) total[code] = total.getValue(code) + score * weight * line.weight
        }
        return total
    }

    private fun scoreWord(word: String): Map<String, Double> {
        val candidates: Map<String, Double> = when (Script.of(word)) {
            Script.GREEK -> mapOf(GREEK to 0.0)
            Script.CYRILLIC -> Vocabulary.cyrillicScript.mapValues { models.getValue(it.key).score(word) }
            Script.LATIN -> Vocabulary.latinScript.mapValues { models.getValue(it.key).score(word) }
            null -> return emptyMap()
        }
        val best = candidates.values.max()
        val isKnown = candidates.keys.any { models[it]?.knows(word) ?: true }
        return codes.associateWith { code ->
            val score = candidates[code] ?: return@associateWith -WORD_LIMIT
            max(score - best, if (isKnown) -WORD_LIMIT else -UNKNOWN_WORD_LIMIT)
        }
    }
}

enum class Script {
    LATIN, CYRILLIC, GREEK;

    companion object {
        fun of(char: Char): Script? = when (Character.UnicodeBlock.of(char)) {
            Character.UnicodeBlock.GREEK, Character.UnicodeBlock.GREEK_EXTENDED -> GREEK
            Character.UnicodeBlock.CYRILLIC, Character.UnicodeBlock.CYRILLIC_SUPPLEMENTARY -> CYRILLIC
            else -> if (char.isLetter()) LATIN else null
        }

        /** Die Schrift, in der die meisten Buchstaben geschrieben sind. */
        fun of(text: String): Script? =
            text.mapNotNull { of(it) }.groupingBy { it }.eachCount().maxByOrNull { it.value }?.key
    }
}
