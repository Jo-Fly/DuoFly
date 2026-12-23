package io.github.jofly.duofly.recognize

/**
 * Erkennt Seiten, auf denen man ein Wort aus der Übung nachgeschlagen hat: Wörterbücher, Übersetzer,
 * Konjugationstabellen, Erklärungen.
 */
object WordPage {
    private val MARKERS = listOf(
        "übersetzung(en)?|translations?|translator|übersetzer",
        "wörterbuch|dictionary|dict|wiktionary|wiktionär|leo|pons|linguee|langenscheidt|reverso|deepl|glosbe",
        "substantive?|nomen|nouns?", "verben|verbs?", "adjektive?|adjectives?|adj", "adverb(ien)?|adverbs?|adv", "präpositionen",
        "konjugation|conjugation", "deklination|declension", "synonyme?|synonyms?", "beispiele?|beispielsätze|examples?",
        "bedeutung(en)?|definitions?|meanings?", "wortart|herkunft|etymologie|etymology", "aussprache|pronunciation",
        "singular|plural", "nominativ|genitiv|dativ|akkusativ", "infinitiv|präsens|präteritum|partizip|perfekt|imperativ",
        "maskulin|feminin|neutrum|masculine|feminine",
    ).map(::Regex)

    /** Wie dict.cc das Geschlecht und die Wortart angibt. */
    private val BRACKETS = Regex("""[{(\[](f|m|n|pl|sg|adj|adv|verb|prep|conj)\.?[})\]]""")
    private val DIRECTION = Regex("""\b(DE|EN|FR|IT|ES|RU|UK|EL|LA|CS|CZ)\s?[/↔⇄→>|-]+\s?(DE|EN|FR|IT|ES|RU|UK|EL|LA|CS|CZ)\b""")
    private val WORD = Regex("""\p{L}+""")

    /** Alltagswörter, die auf jeder Seite stehen und darum nichts beweisen. */
    private val COMMON = (
        "aber alle auch dann dass deine dein denn dich diese dieser dieses doch eine einem einen einer eines etwas habe haben " +
            "hast heute hier ihre immer jetzt kann keine mein meine mich mehr nach nicht noch oder schon sehr sein seine sich " +
            "sind ueber unser unter viel viele wenn wird about also been dont from have here into just like more much not only " +
            "that their them then there these they this very want what when where which will with your"
        ).split(' ').toSet()

    /**
     * @param lines alles, was auf der Seite zu lesen ist
     * @param question Satz und Übersetzung der Übung davor
     * @param isPlain eher einfarbige Seite, siehe [Look.isPlain]
     */
    fun explains(lines: List<String>, question: String, isPlain: Boolean): Boolean {
        val markers = markers(lines)
        if (markers >= SURE) return true
        val repeats = sharedWord(lines, question)?.second ?: return false
        return repeats >= 2 && isPlain && markers >= 1 || repeats >= 3 && isPlain
    }

    /** Wie viele verschiedene Merkmale eines Wörterbuchs die Seite zeigt. */
    internal fun markers(lines: List<String>): Int {
        val words = lines.flatMapTo(HashSet()) { line -> WORD.findAll(line.lowercase()).map { it.value } }
        val brackets = lines.flatMapTo(HashSet()) { line -> BRACKETS.findAll(line.lowercase()).map { it.groupValues[1] } }
        return MARKERS.count { marker -> words.any(marker::matches) } +
            brackets.size.coerceAtMost(2) + if (lines.any(DIRECTION::containsMatchIn)) 1 else 0
    }

    /** Das Wort aus der Übung, das auf der Seite am häufigsten steht, und wie oft; Endungen dürfen abweichen. */
    fun sharedWord(lines: List<String>, question: String): Pair<String, Int>? {
        val found = lines.flatMap { TextKey.of(it).split(' ') }.filter { it.length >= MIN_LENGTH }
        return TextKey.of(question).split(' ', '\n').distinct()
            .filter { it.length >= MIN_LENGTH && it !in COMMON }
            .map { word -> word to found.count { isSameWord(it, word) } }
            .filter { it.second > 0 }
            .maxByOrNull { it.second }
    }

    private fun isSameWord(a: String, b: String): Boolean =
        a.commonPrefixWith(b).length >= maxOf(MIN_LENGTH, (maxOf(a.length, b.length) * 3 + 3) / 4)

    private const val SURE = 3
    private const val MIN_LENGTH = 4
}
