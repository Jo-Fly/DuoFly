package io.github.jofly.duofly.search

import io.github.jofly.duofly.data.Language
import io.github.jofly.duofly.data.SearchRow
import io.github.jofly.duofly.data.ShotTile
import io.github.jofly.duofly.recognize.TextKey

/** Eine gefundene Frage; [rank] ist die Bildnummer in der Lernreihe ihrer Sprache. */
class Question(val shot: ShotTile, val language: Language, val rank: Int)

class Hits(
    /** Die beste zuerst. */
    val questions: List<Question>,
    /** Jede Frage enthält alle Suchwörter; sonst sind es nur die ähnlichsten. */
    val isExact: Boolean,
    /** Genaue Treffer in jeder Sprache, auch außerhalb der gewählten. */
    val counts: Map<Language, Int>,
) {
    val total: Int = counts.values.sum()

    companion object {
        val NOTHING = Hits(emptyList(), isExact = true, emptyMap())
    }
}

/**
 * Findet Fragen nach Wörtern, die im Screenshot stehen.
 *
 * Jedes Suchwort muss vorkommen: im Satz oder in der Übersetzung, notfalls in der Notiz oder einem selbst
 * vergebenen Dateinamen. Zuerst kommen Fragen mit genau diesen Wörtern, dann solche mit Wörtern, die so
 * anfangen, dann Wortteile. Enthält keine Frage alles, werden die ähnlichsten vorgeschlagen, denn auch die
 * Texterkennung verliest sich manchmal.
 *
 * @param rows je Sprache in Lernreihenfolge
 */
class QuestionSearch(rows: List<SearchRow>) {

    private class Entry(val question: Question, val text: String) {
        val sound: Sound? = Sound.of(question.language)

        // Erst beim Suchen berechnet: Meist wird nur geblättert, und es sind tausende.
        val spoken: String by lazy(LazyThreadSafetyMode.PUBLICATION) { sound?.ofText(Traced.ofSimple(text))?.text.orEmpty() }
        val extra: String by lazy(LazyThreadSafetyMode.PUBLICATION) { extraOf(question.shot) }
    }

    private val entries: List<Entry>

    /** Sprachen, in denen es etwas zu finden gibt. */
    val languages: List<Language>

    init {
        val ranks = HashMap<Language, Int>()
        entries = rows.map { row ->
            val rank = (ranks[row.language] ?: 0) + 1
            ranks[row.language] = rank
            Entry(Question(row.shot, row.language, rank), row.searchText)
        }
        languages = Language.entries.filter { it in ranks }
    }

    /** Berechnet schon vor der ersten Suche, was sie bei tausenden Bildern aufhalten würde. */
    fun prepare() = entries.forEach { it.spoken }

    /**
     * @param only nur in dieser Sprache suchen; null heißt in allen
     * @param onStep wird zwischendurch ständig aufgerufen und darf mit einer Ausnahme abbrechen
     */
    fun find(query: SearchQuery, only: Language? = null, onStep: () -> Unit = {}): Hits {
        if (query.isEmpty) return Hits.NOTHING
        val exact = entries.mapNotNull {
            onStep()
            exactMatch(it, query)
        }
        val counts = exact.groupingBy { it.entry.question.language }.eachCount()
        val best = exact.filter { only == null || it.entry.question.language == only }
            .sortedWith(compareByDescending<Exact> { it.points }.thenByDescending { it.isPhrase }.thenBy { it.entry.text.length })
        return when {
            best.isNotEmpty() -> Hits(best.map { it.entry.question }, isExact = true, counts)
            else -> Hits(similar(query, only, onStep), isExact = false, counts)
        }
    }

    /** Alle Fragen mit diesen Wörtern in Lernreihenfolge; ohne Suchwort einfach alle. */
    fun filter(query: SearchQuery): List<Question> =
        entries.filter { query.isEmpty || exactMatch(it, query) != null }.map { it.question }

    private class Exact(val entry: Entry, val points: Int, val isPhrase: Boolean)

    private fun exactMatch(entry: Entry, query: SearchQuery): Exact? {
        var sum = 0
        for (word in query.words) {
            val points = points(entry, word)
            if (points == 0) return null
            sum += points
        }
        return Exact(entry, sum, isPhrase = query.words.size > 1 && containsPhrase(entry.text, query.phrase))
    }

    /** Ganzes Wort 6, Wortanfang 4, Wortteil 2; in Umschrift getroffen je einen weniger; nur in Notiz oder Name 1. */
    private fun points(entry: Entry, word: SearchWord): Int {
        val direct = when (bestFit(entry.text, word.key, word.isOpen)) {
            Fit.WHOLE -> 6
            Fit.START -> 4
            Fit.INSIDE -> 2
            Fit.NONE -> 0
        }
        val spoken = if (direct == 6 || entry.sound == null) 0 else word.spoken(entry.sound).maxOf { spelling ->
            when (bestFit(entry.spoken, spelling, isOpen = false)) {
                Fit.WHOLE -> 5
                Fit.START -> 3
                else -> 0
            }
        }
        return when {
            direct > 0 || spoken > 0 -> maxOf(direct, spoken)
            entry.extra.isNotEmpty() && bestFit(entry.extra, word.key, word.isOpen) != Fit.NONE -> 1
            else -> 0
        }
    }

    // --- Ähnliches ---

    private class Similar(val entry: Entry, val letters: Int, val typos: Int)

    /** Fragen, in denen wenigstens die Hälfte der gesuchten Buchstaben steckt; Tippfehler eingerechnet. */
    private fun similar(query: SearchQuery, only: Language?, onStep: () -> Unit): List<Question> {
        val wanted = query.words.sumOf { it.key.length }
        val measures = query.words.associateWith(::Measure)
        return entries.filter { only == null || it.question.language == only }
            .mapNotNull { entry ->
                onStep()
                var letters = 0
                var typos = 0
                for (word in query.words) {
                    typos += if (points(entry, word) > 0) 0 else measures.getValue(word).distanceTo(entry) ?: continue
                    letters += word.key.length
                }
                if (letters * 2 >= wanted) Similar(entry, letters, typos) else null
            }
            .sortedWith(compareByDescending<Similar> { it.letters }.thenBy { it.typos }.thenBy { it.entry.text.length })
            .take(MAX_SIMILAR)
            .map { it.entry.question }
    }

    /** Misst, wie weit ein Suchwort danebenliegt. Dieselben Wörter kommen in tausenden Sätzen vor, darum das Gedächtnis. */
    private class Measure(private val word: SearchWord) {
        private val direct = HashMap<String, Int>()
        private val spoken = Sound.entries.associateWith { HashMap<String, Int>() }

        fun distanceTo(entry: Entry): Int? {
            val inText = closest(entry.text, listOf(word.key), direct)
            val inSound = entry.sound?.let { closest(entry.spoken, word.spoken(it), spoken.getValue(it)) } ?: TOO_FAR
            return minOf(inText, inSound).takeIf { it < TOO_FAR }
        }

        private fun closest(text: String, spellings: List<String>, known: HashMap<String, Int>): Int {
            var best = TOO_FAR
            var start = 0
            while (start < text.length) {
                var end = start
                while (end < text.length && !text[end].isGap) end++
                // Viel zu kurze und viel zu lange Wörter gar nicht erst ansehen.
                if (word.mayResemble(end - start)) {
                    val other = text.substring(start, end)
                    best = minOf(best, known.getOrPut(other) { spellings.minOf { word.distance(it, other) ?: TOO_FAR } })
                }
                start = end + 1
            }
            return best
        }
    }
    private companion object {
        const val MAX_SIMILAR = 50
        const val TOO_FAR = Int.MAX_VALUE

        fun extraOf(shot: ShotTile): String = TextKey.of("${shot.note}\n${shot.ownName ?: shot.name.filter { !it.isLetter() }}")
    }
}

internal val ShotTile.name: String get() = path.substringAfterLast('/').substringBeforeLast('.')

/** Der Dateiname, wenn ihn jemand selbst vergeben hat; an „Screenshot_20261222-140001“ zählt nur das Datum. */
internal val ShotTile.ownName: String? get() = name.takeIf { name -> name.count { it.isDigit() } < 8 }
