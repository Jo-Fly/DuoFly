package io.github.jofly.duofly.search

import io.github.jofly.duofly.data.Language
import io.github.jofly.duofly.recognize.TextKey

internal class Rule(val from: String, val to: String)

/** Ersetzungsregeln nach ihrem ersten Buchstaben, die längsten zuerst. */
internal typealias SpellingTable = Map<Char, List<Rule>>

/** Umgeformter Text, der zu jedem Zeichen noch weiß, an welcher Stelle des Originals es stand. */
internal class Traced(val text: String, private val origins: IntArray, private val originalLength: Int) {

    /** Die Stelle im Original, samt weggefallenen Zeichen wie Akzenten oder dem russischen ь. */
    fun toOriginal(start: Int, end: Int): IntRange =
        origins[start] until (if (end < origins.size) origins[end] else originalLength)

    /**
     * Ersetzt Buchstabengruppen nach [table], die längste zuerst, und macht aus Doppelbuchstaben einfache.
     *
     * @param keepsOthers was nicht in der Tabelle steht, bleibt stehen; sonst wird es zur Lücke
     */
    fun translate(table: SpellingTable, keepsOthers: Boolean): Traced {
        val result = Builder(text.length + 8)
        var i = 0
        while (i < text.length) {
            val rule = table[text[i]]?.firstOrNull { text.startsWith(it.from, i) }
            when {
                rule != null -> rule.to.forEach { result.addOnce(it, origins[i]) }
                keepsOthers || text[i] == '\n' -> result.addOnce(text[i], origins[i])
                else -> result.addOnce(' ', origins[i])
            }
            i += rule?.from?.length ?: 1
        }
        return result.build(originalLength)
    }

    private class Builder(capacity: Int) {
        private val text = StringBuilder(capacity)
        private var origins = IntArray(capacity)

        fun add(char: Char, origin: Int) {
            if (text.length == origins.size) origins = origins.copyOf(origins.size * 2 + 8)
            origins[text.length] = origin
            text.append(char)
        }

        fun addOnce(char: Char, origin: Int) {
            if (text.isEmpty() || text.last() != char) add(char, origin)
        }

        fun build(originalLength: Int) = Traced(text.toString(), origins.copyOf(text.length), originalLength)
    }

    companion object {
        /** Vereinfacht wie [TextKey.of]: klein, ohne Akzente, statt Satzzeichen eine Lücke. */
        fun of(original: String): Traced {
            val result = Builder(original.length + 8)
            original.forEachIndexed { i, char ->
                when {
                    char == '\n' -> result.add('\n', i)
                    char.isLetterOrDigit() -> TextKey.fold(char.toString()).forEach { result.add(it, i) }
                    char.category != CharCategory.NON_SPACING_MARK -> result.addOnce(' ', i)
                }
            }
            return result.build(original.length)
        }

        /** Für Text, der schon vereinfacht ist. */
        fun ofSimple(text: String) = Traced(text, IntArray(text.length) { it }, text.length)
    }
}

/**
 * Lautschrift, mit der man kyrillische und griechische Wörter auch ohne passende Tastatur findet.
 *
 * Für dasselbe Wort gibt es viele Umschriften: „хорошо“ tippt man „choroscho“, „khorosho“ oder „horosho“.
 * Darum werden Text und Suchwort auf dieselbe grobe Lautschrift gebracht, in der verwandte Laute gleich
 * sind. Lässt sich eine Schreibweise verschieden lesen (deutsches und englisches „ch“), zählen beide.
 */
internal enum class Sound(letters: String, typed: String, second: String, merged: String) {
    CYRILLIC(
        letters = "а=a б=b в=v г=h ґ=h д=d е=e є=e э=e ж=c з=s и=i і=i ы=i к=k л=l м=m н=n о=o п=p р=r с=s т=t у=u " +
            "ф=f х=h ц=s ч=c ш=c щ=c ъ= ь= ю=iu я=ia",
        typed = "schtsch=c stsch=c shch=c tsch=c tch=c sch=c sh=c zh=c ch=c kh=h ck=k tz=s ph=f c=s g=h j=i q=k w=v x=ks y=i z=s",
        second = "ch=h",
        merged = "ie=e io=e ts=s",
    ),
    GREEK(
        letters = "αι=e ει=i οι=i υι=i ου=u αυ=av ευ=ev ηυ=iv μπ=v ντ=d νδ=d γγ=g γκ=g τζ=ts " +
            "α=a β=v γ=g δ=d ε=e ζ=s η=i θ=t ι=i κ=k λ=l μ=m ν=n ξ=ks ο=o π=p ρ=r σ=s τ=t υ=i φ=v χ=h ψ=ps ω=o",
        typed = "th=t ch=h kh=h ph=v ai=e ei=i oi=i yi=i ui=i ou=u au=av eu=ev mp=v mb=v nt=d nd=d gg=g gk=g ng=g ck=k tz=ts " +
            "b=v c=k f=v j=i q=k w=v x=ks y=i z=s",
        second = "x=h",
        // „γεια“ hört man als „ja“, geschrieben wird es „geia“, „gia“ oder „yia“.
        merged = "ge=ie gi=i",
    ),
    ;

    private val letters = table(letters)
    private val typed = listOf(table(typed), table("$second $typed"))
    private val merged = table(merged)

    /** Lautschrift eines vereinfachten Textes; Wörter in lateinischer Schrift fallen weg. */
    fun ofText(text: Traced): Traced = text.translate(letters, keepsOthers = false).translate(merged, keepsOthers = true)

    /** Die möglichen Lautschriften eines Suchworts in lateinischen Buchstaben. */
    fun ofTyped(word: String): List<String> = typed
        .map { Traced.ofSimple(word).translate(it, keepsOthers = true).translate(merged, keepsOthers = true).text }
        .distinct()

    companion object {
        fun of(language: Language): Sound? = when (language) {
            Language.RUSSIAN, Language.UKRAINIAN -> CYRILLIC
            Language.GREEK -> GREEK
            else -> null
        }
    }
}

// Außerhalb der Klasse, denn deren Begleitobjekt gibt es noch nicht, wenn die Einträge entstehen.
private fun table(rules: String): SpellingTable = rules.split(' ')
    .map { Rule(it.substringBefore('='), it.substringAfter('=')) }
    .distinctBy { it.from }
    .sortedByDescending { it.from.length }
    .groupBy { it.from.first() }
