package io.github.jofly.duofly.recognize

import io.github.jofly.duofly.data.Language
import java.util.Locale
import kotlin.math.abs

/** Sprachdaten für Tesseract. */
enum class ScriptModel(val file: String, val language: Language, val script: Script) {
    RUSSIAN("rus", Language.RUSSIAN, Script.CYRILLIC),
    UKRAINIAN("ukr", Language.UKRAINIAN, Script.CYRILLIC),
    GREEK("ell", Language.GREEK, Script.GREEK);

    companion object {
        fun of(language: Language?): ScriptModel? = entries.find { it.language == language }
    }
}

/** Liest eine freigestellte Zeile in kyrillischer oder griechischer Schrift. */
internal fun interface ScriptReader {
    fun read(snippet: Snippet, model: ScriptModel): List<Word>
}

/** Was die App aus einem Screenshot herausgelesen hat. */
data class Reading(
    val origin: Origin,
    /** Nur gesetzt, wenn die Sprache sicher ist. */
    val language: Language?,
    /** Vermutung, wenn sie es nicht ist. */
    val guess: Language?,
    /**
     * Erste Zeile: Satz in der Lernsprache, zweite Zeile: Übersetzung (soweit erkannt). Danach steht nur noch,
     * was in beiden fehlt, etwa das Lösungswort einer Lücke.
     */
    val text: String,
) {
    enum class Origin { DUOLINGO, MAYBE, SOMETHING_ELSE }
}

/**
 * Macht aus Bildpunkten und gelesenen Zeilen eine Entscheidung: Duolingo oder nicht, welche Sprache,
 * welcher Satz. Reine Logik ohne Android, die eigentliche Texterkennung kommt von außen.
 */
internal class Recognizer(private val scriptReader: ScriptReader) {

    /**
     * @param lines alle Zeilen der schnellen Texterkennung für lateinische Schrift
     * @param isKnownDuolingo der Dateiname nennt Duolingo
     * @param language bereits feststehende Sprache; dann wird nur noch der Text ausgewertet
     */
    fun recognize(
        page: Page,
        lines: List<Line>,
        isKnownDuolingo: Boolean,
        neighbour: Language? = null,
        language: Language? = null,
    ): Reading {
        val layout = ScreenLayout.of(page, lines)
        val origin = when {
            isKnownDuolingo || language != null || layout.duolingoScore >= ScreenLayout.SURE -> Reading.Origin.DUOLINGO
            layout.duolingoScore >= 2 -> Reading.Origin.MAYBE
            else -> return Reading(Reading.Origin.SOMETHING_ELSE, null, null, "")
        }
        val clues = Clues(
            interfaceLanguage = layout.interfaceLanguage,
            showsTranslation = layout.showsMeaning || layout.headline?.kind == UiText.Kind.TRANSLATION,
            exerciseIsForeign = layout.headline?.kind == UiText.Kind.LISTENING,
            neighbour = neighbour,
        )

        var pieces = pieces(page, layout, layout.exercise, layout.solution)
        var judgement = judge(pieces, clues, language)
        if (mayHideOtherScript(pieces, clues, language)) {
            val otherScript = OtherScript(unreadSnippets(page, layout, lines))
            var model = ScriptModel.of(language) ?: otherScript.bestModel()
            // Russisch und Ukrainisch zeigen sich erst am Text; dann noch einmal mit den richtigen Sprachdaten.
            for (attempt in 1..2) {
                val found = otherScript.read(model ?: break)
                if (found.isEmpty()) break
                pieces = pieces(
                    page, layout,
                    merge(layout.exercise, found.filter { it.box.centerY < layout.exerciseBottom }),
                    merge(layout.solution, found.filter { it.box.centerY >= layout.exerciseBottom }),
                )
                judgement = judge(pieces, clues, language)
                val better = ScriptModel.of(judgement.language)
                if (better == null || better == model) break
                model = better
            }
        }
        val isCertain = judgement.isCertain && origin == Reading.Origin.DUOLINGO
        return Reading(
            origin = origin,
            language = language ?: judgement.language.takeIf { isCertain },
            guess = if (isCertain) null else judgement.language.takeIf { judgement.certainty >= 0.4 } ?: neighbour,
            text = compose(pieces, judgement, layout),
        )
    }

    private fun judge(pieces: List<Piece>, clues: Clues, known: Language?) =
        LanguageJudge.judge(pieces.map { it.evidence }, clues, known)

    // --- Kyrillisch und Griechisch ---

    /**
     * Die schnelle Erkennung hält jede Schrift für lateinisch. Nur wenn schon die sicher gelesenen Zeilen
     * eine Lernsprache in lateinischer Schrift ergeben, lohnt sich das genauere Hinsehen nicht.
     */
    private fun mayHideOtherScript(pieces: List<Piece>, clues: Clues, known: Language?): Boolean {
        if (known != null) return ScriptModel.of(known) != null
        val trusted = judge(pieces.filter { it.line.confidence >= TRUSTED }, clues, null)
        return !trusted.isCertain || trusted.language?.code == clues.interfaceLanguage
    }

    /** Textähnliche Stellen, die die schnelle Erkennung nicht oder nur unsicher gelesen hat; die größten zuerst. */
    private fun unreadSnippets(page: Page, layout: ScreenLayout, lines: List<Line>): List<Snippet> {
        val read = lines.filter { it.confidence >= TRUSTED && it.letters >= 2 }.map { it.box }
        val segments = TextSegments(page)
        val all = segments.find(layout.exerciseTop, layout.exerciseBottom) +
            segments.find(layout.feedbackTop, layout.feedbackBottom)
        return all
            .filter { snippet -> layout.controlRows.none { snippet.box.centerY in it.top..it.bottom } }
            .filter { snippet -> read.none { snippet.box.coveredBy(it) > 0.4f } }
            .sortedByDescending { it.box.width }
            .take(MAX_SNIPPETS)
    }

    private inner class OtherScript(private val snippets: List<Snippet>) {
        private val cache = HashMap<Pair<Snippet, ScriptModel>, List<Word>>()

        private fun words(snippet: Snippet, model: ScriptModel) =
            cache.getOrPut(snippet to model) { plausible(scriptReader.read(snippet, model).map(::tidy), model) }

        /** An den vier längsten Zeilen zeigt sich, welche Schrift es ist. */
        fun bestModel(): ScriptModel? {
            val probe = snippets.take(4)
            return ScriptModel.entries
                .map { model -> model to probe.sumOf { quality(words(it, model)) } }
                .maxBy { it.second }
                .takeIf { it.second > 0 }?.first
        }

        /** Leer, wenn höchstens Bildchen und Symbole wie Buchstaben aussehen. */
        fun read(model: ScriptModel): List<Line> {
            val found = snippets.map { words(it, model) }.filter { it.isNotEmpty() }
            return if (found.sumOf(::quality) >= CONVINCING) found.map(::Line) else emptyList()
        }
    }

    private fun tidy(word: Word): Word {
        // Tesseract schreibt das griechische My manchmal als Mikro-Zeichen.
        val text = word.text.replace('\u00B5', '\u03BC')
        val letters = text.filter { it.isLetter() }
        // „ЗИМНЯЯ“ statt „зимняя“: Ohne Ober- und Unterlängen sieht beides gleich aus.
        val isShouting = letters.length >= 2 && letters.all { it.isUpperCase() }
        return word.copy(text = if (isShouting) text.lowercase(Locale.ROOT) else text)
    }

    private fun plausible(words: List<Word>, model: ScriptModel): List<Word> {
        val clear = words.filter { isPlausible(it, model, minConfidence = 0.55f) }
        if (clear.isEmpty()) return clear
        // Neben deutlich gelesenen Wörtern darf eins unsicherer sein, sonst fehlte es im Satz.
        return words.filter { it in clear || (it.letters >= 3 && isPlausible(it, model, minConfidence = 0.25f)) }
    }

    private fun isPlausible(word: Word, model: ScriptModel, minConfidence: Float): Boolean {
        val letters = word.text.filter { it.isLetter() }
        if (letters.isEmpty() || letters.count { Script.of(it) == model.script } < letters.length * 0.8) return false
        return if (letters.length == 1) {
            // „я)“ und Ähnliches sind Symbole, keine Wörter.
            word.confidence >= 0.85f && word.text.trimEnd('.', ',', '!', '?').lowercase(Locale.ROOT) in ONE_LETTER_WORDS
        } else {
            word.confidence >= minConfidence
        }
    }

    private fun quality(words: List<Word>): Double =
        words.sumOf { it.letters * (it.confidence - 0.4).coerceAtLeast(0.0) }

    /** Sicher gelesene Zeilen behalten; unsichere durch die neue Lesung ersetzen, wo es eine gibt. */
    private fun merge(old: List<Line>, found: List<Line>): List<Line> =
        old.filter { line -> line.confidence >= TRUSTED || found.none { it.box.coveredBy(line.box) > 0.4f } } + found

    // --- Zeilen einordnen ---

    private enum class Role { EXERCISE, SPARE, SOLUTION }

    private class Piece(val line: Line, val role: Role) {
        /** Übrige Wörter der Wortbank zählen halb, unsicher gelesene Zeilen entsprechend weniger. */
        val evidence = Evidence(
            text = line.text,
            weight = ((line.confidence - 0.3) / 0.5).coerceIn(0.0, 1.0) * (if (role == Role.SPARE) 0.5 else 1.0),
            isExercise = role != Role.SOLUTION,
        )
    }

    private fun pieces(page: Page, layout: ScreenLayout, exercise: List<Line>, solution: List<Line>): List<Piece> {
        val readable = exercise.filter { it.confidence >= READABLE }
        val spare = if (layout.headline?.kind == UiText.Kind.PAIRS) emptySet() else spareWords(page, layout, readable)
        val result = ArrayList<Piece>()
        layout.quoted?.takeIf { it.confidence >= READABLE }?.let { result += Piece(it, Role.EXERCISE) }
        for (line in readable) {
            // Eine Zeile kann Satz und Kacheln mischen; darum wird je Wort entschieden.
            val (unused, used) = line.words.partition { it in spare }
            if (used.isNotEmpty()) result += Piece(Line(used), Role.EXERCISE)
            if (unused.isNotEmpty()) result += Piece(Line(unused), Role.SPARE)
        }
        return result + solution.filter { it.confidence >= READABLE }.map { Piece(it, Role.SOLUTION) }
    }

    /**
     * Wörter auf ungenutzten Kacheln: farblos umrahmt und unterhalb von allem, was zur Übung gehört.
     * Bei Aufgaben zum Ankreuzen sind es die Möglichkeiten neben der farbig markierten Antwort.
     */
    private fun spareWords(page: Page, layout: ScreenLayout, lines: List<Line>): Set<Word> {
        val finder = FrameFinder(page)
        val words = lines.flatMap { it.words }
        val frames = words.associateWith { finder.around(it.box) }
        val blank = words.filter { frames[it]?.isTinted == false }
        if (blank.isEmpty()) return emptySet()
        val solid = words - blank.toSet()
        val lastRule = finder.lowestRule(layout.exerciseTop, layout.exerciseBottom)
        val end = maxOf(solid.maxOfOrNull { it.box.bottom } ?: 0, lastRule)
        val tinted = solid.mapNotNull { frames[it] }.map { it.box }
        val tolerance = 5 * page.dp
        val spare = blank.filter { word ->
            val frame = frames.getValue(word)!!.box
            val isBelowAll = end > 0 && word.box.top >= end - tolerance
            val isOtherChoice = tinted.any { abs(it.left - frame.left) < tolerance && abs(it.right - frame.right) < tolerance }
            isBelowAll || isOtherChoice
        }.toSet()
        return if (spare.size == words.size) emptySet() else spare
    }

    // --- Text zusammensetzen ---

    private fun compose(allPieces: List<Piece>, judgement: Judgement, layout: ScreenLayout): String {
        val needsOtherScript = ScriptModel.of(judgement.language) != null
        val isForeign = LinkedHashMap<Piece, Boolean>()
        allPieces.forEachIndexed { index, piece ->
            // Was in lateinischer Schrift unsicher ist, war bei Russisch oder Griechisch nur geraten.
            val isGarbage = needsOtherScript && piece.line.confidence < TRUSTED && Script.of(piece.line.text) == Script.LATIN
            if (!isGarbage) isForeign[piece] = decide(index, allPieces, judgement.foreignness)
        }
        fun join(role: Role, foreign: Boolean): String {
            val lines = isForeign.keys.filter { it.role == role && isForeign[it] == foreign }.map { it.line }
            val separator = if (layout.headline?.kind == UiText.Kind.PAIRS) " · " else " "
            return inReadingOrder(lines).joinToString(separator) { it.text }.trim()
        }

        val (sentence, moreForeign) = combine(join(Role.EXERCISE, foreign = true), join(Role.SOLUTION, foreign = true))
        val (meaning, moreNative) = combine(join(Role.EXERCISE, foreign = false), join(Role.SOLUTION, foreign = false))
        return listOf(sentence, meaning, moreForeign, moreNative).filter { it.isNotEmpty() }.joinToString("\n")
    }

    /**
     * Wählt zwischen Übung und Lösungskasten den Haupttext. Was dabei wegfiele, obwohl es etwas anderes sagt,
     * bleibt als Zusatz erhalten, damit man die Frage danach suchen kann.
     */
    private fun combine(exercise: String, solution: String): Pair<String, String> {
        if (solution.isEmpty()) return exercise to ""
        if (exercise.isEmpty()) return solution to ""
        val asked = words(exercise)
        val solved = words(solution)
        val common = asked.count { word -> solved.any { TextKey.distance(word, it) <= word.length / 4 } }
        return when {
            // Dieselbe Aussage, und die im Kasten ist die richtige; die eigene Antwort kann falsch sein.
            common >= asked.size * SAME_SENTENCE -> solution to ""
            // Nur das fehlende Wort oder eine kurze Antwort: Die Frage selbst steht darüber.
            solved.size < asked.size * SAME_SENTENCE -> exercise to solution
            else -> solution to exercise
        }
    }

    private fun words(text: String) = TextKey.of(text).split(' ', '\n').filter { it.isNotEmpty() }

    /** Kurze oder mehrdeutige Zeilen („la“, „Marcus“) richten sich nach der nächsten eindeutigen Zeile. */
    private fun decide(index: Int, pieces: List<Piece>, foreignness: List<Double>): Boolean {
        val own = foreignness[index]
        if (abs(own) >= CLEAR) return own > 0
        val line = pieces[index].line.box
        val neighbour = pieces.indices
            .filter { it != index && pieces[it].role == pieces[index].role && abs(foreignness[it]) >= CLEAR }
            .minByOrNull { abs(pieces[it].line.box.centerY - line.centerY) }
            ?.takeIf { abs(pieces[it].line.box.centerY - line.centerY) < 3 * line.height }
        return if (neighbour != null) foreignness[neighbour] > 0 else own > 0
    }

    private fun inReadingOrder(lines: List<Line>): List<Line> {
        val rows = ArrayList<MutableList<Line>>()
        for (line in lines.sortedBy { it.box.centerY }) {
            val row = rows.lastOrNull()
            if (row != null && abs(row.first().box.centerY - line.box.centerY) < 0.6 * row.first().box.height) {
                row += line
            } else {
                rows += mutableListOf(line)
            }
        }
        return rows.flatMap { row -> row.sortedBy { it.box.left } }
    }

    private val Line.letters: Int get() = text.count { it.isLetter() }
    private val Word.letters: Int get() = text.count { it.isLetter() }

    private companion object {
        /** Darüber liest die schnelle Erkennung lateinische Schrift zuverlässig; andere Schriften bleiben darunter. */
        const val TRUSTED = 0.7f
        const val READABLE = 0.42f
        const val CLEAR = 2.0

        /** Ab diesem Anteil gemeinsamer Wörter gelten Antwort und Lösung als derselbe Satz. */
        const val SAME_SENTENCE = 0.6

        /** Etwa ein deutlich gelesenes Wort mit fünf Buchstaben. */
        const val CONVINCING = 2.2
        const val MAX_SNIPPETS = 14
        val ONE_LETTER_WORDS = "аявскуоиіїєзйηοή".map { it.toString() }.toSet()
    }
}
