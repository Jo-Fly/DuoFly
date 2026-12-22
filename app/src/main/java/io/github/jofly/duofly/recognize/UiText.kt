package io.github.jofly.duofly.recognize

/**
 * Kennt die Beschriftungen der Duolingo-Oberfläche. Sie verraten, dass es Duolingo ist und in welcher
 * Sprache die App eingestellt ist, gehören aber nicht zum Lerntext.
 *
 * Verglichen wird ohne Akzente und mit etwas Spielraum, weil die Texterkennung gelegentlich ein Zeichen
 * verwechselt („Sprich 0scar nach“).
 */
internal object UiText {

    enum class Kind {
        HEADLINE,
        PAIRS,
        TRANSLATION,

        /** Hören oder Nachsprechen: In der Übung steht nur die Lernsprache. */
        LISTENING,
        BUTTON,
        LABEL,
        BADGE,
    }

    /** @param isDistinctive so formuliert es praktisch nur Duolingo */
    data class Match(val kind: Kind, val language: String?, val isDistinctive: Boolean = false)

    /** Überschrift einer Übung, etwa „Translate this sentence“ oder „Sprich Lilli nach“. */
    fun headline(text: String): Match? {
        val key = key(text)
        if (key.length < 5) return null
        for ((language, patterns) in HEADLINES) {
            val isDistinctive = DISTINCTIVE.matches(key)
            if (patterns.pairs.matches(key)) return Match(Kind.PAIRS, language, isDistinctive = true)
            if (patterns.translation.matches(key)) return Match(Kind.TRANSLATION, language, isDistinctive)
            if (patterns.listening.matches(key)) return Match(Kind.LISTENING, language, isDistinctive)
            if (patterns.others.matches(key)) return Match(Kind.HEADLINE, language, isDistinctive)
        }
        return null
    }

    /**
     * Knöpfe am unteren Rand, etwa „CONTINUE“ oder „ERKLÄR MIR MEINE ANTWORT“. Sie sind immer groß
     * geschrieben; „weiter“ auf einer Wortkachel ist ein Lernwort.
     */
    fun button(text: String): Match? =
        if (isAllCaps(text)) lookUp(BUTTONS, key(text))?.let { Match(Kind.BUTTON, it) } else null

    /** „Meaning:“, „Richtige Antwort:“ und ähnliche Einleitungen in der Rückmeldung. */
    fun label(text: String): Match? = lookUp(LABELS, key(text))?.let { Match(Kind.LABEL, it) }

    /** Kündigt die Zeile die Übersetzung an (und nicht etwa die richtige Antwort)? */
    fun isMeaning(text: String): Boolean = MEANINGS.containsMatchIn(key(text))

    /** Trennt „Nice! Meaning:“ oder „Richtige Antwort: Je …“ in Einleitung und Rest. */
    fun splitAtLabel(text: String): Pair<Match?, String> {
        val colon = text.indexOf(':')
        if (colon < 0) return label(text) to if (label(text) != null) "" else text
        val before = text.substring(0, colon)
        val match = label(before) ?: label(before.substringAfterLast('!').substringAfterLast('.'))
        return if (match != null) match to text.substring(colon + 1).trim() else null to text
    }

    /** „NEW WORD“, „SCHWIERIGE ÜBUNG“ und andere Abzeichen über der Überschrift. */
    fun badge(text: String): Match? = lookUp(BADGES, key(text))?.let { Match(Kind.BADGE, it) }

    /** Die Serie richtiger Antworten ganz oben. */
    fun isCombo(text: String): Boolean = COMBO.containsMatchIn(key(text))

    fun isAllCaps(text: String): Boolean {
        val letters = text.filter { it.isLetter() }
        return letters.length >= 3 && letters.count { it.isUpperCase() } >= letters.length * 0.8
    }

    private fun lookUp(phrases: Map<String, List<String>>, key: String): String? {
        if (key.length < 3) return null
        for ((language, list) in phrases) if (list.any { isSimilar(it, key) }) return language
        return null
    }

    private fun isSimilar(expected: String, actual: String): Boolean {
        if (expected == actual) return true
        val allowed = expected.length / 6
        if (allowed == 0 || kotlin.math.abs(expected.length - actual.length) > allowed) return false
        return editDistance(expected, actual) <= allowed
    }

    private fun key(text: String) = TextKey.of(text.replace("'", "").replace("’", "")).replace('\n', ' ')

    fun editDistance(a: String, b: String): Int {
        var previous = IntArray(b.length + 1) { it }
        for (i in 1..a.length) {
            val current = IntArray(b.length + 1)
            current[0] = i
            for (j in 1..b.length) {
                val change = previous[j - 1] + if (a[i - 1] == b[j - 1]) 0 else 1
                current[j] = minOf(change, previous[j] + 1, current[j - 1] + 1)
            }
            previous = current
        }
        return previous[b.length]
    }

    private class Patterns(pairs: String, translation: String, listening: String, others: String) {
        val pairs = Regex(pairs)
        val translation = Regex(translation)
        val listening = Regex(listening)
        val others = Regex(others)
    }

    private val COMBO = Regex("^(combo|kombo)\\b|^(perfect|perfekt|parfait|perfecto|perfetto)$")

    private val DISTINCTIVE = Regex(
        "translate this sentence|(tap|type) (what|the words) you hear|what do you hear|type the missing word|" +
            "complete the (sentence|chat|translation)|repeat after .+|speak this sentence|" +
            "(select|mark|choose) the correct (meaning|translation)|select the missing word|" +
            "ubersetze diesen satz|tippe was du horst|was horst du|schreibe? was du horst|" +
            "schreibe das fehlende wort|vervollstandige (den satz|den chat|die ubersetzung)|sprich .+ nach|" +
            "sprich diesen satz|wahle (die richtige (bedeutung|ubersetzung)|das fehlende wort)( aus)?|" +
            "ecris ce que tu entends|traduis cette phrase|traduce esta (oracion|frase)|escribe lo que (oigas|escuches)|" +
            "traduci questa frase|scrivi (cio|quello) che senti",
    )

    private val MEANINGS = Regex("\\b(meaning|bedeutung|signification|traduction|significado|traduccion|significato|traduzione)\\b")

    private val HEADLINES: Map<String, Patterns> = mapOf(
        "en" to Patterns(
            pairs = "(tap|match|select|find) the (matching )?(pairs?|words)",
            translation = "translate .*|write this in .*|how do you say .*|(select|choose|mark) the (correct |right )?(translation|meaning)s?",
            listening = "(tap|type|write|select) (what|the words?) you hear|what (do|did) you hear|" +
                "repeat after .*|(speak|say|read) this .*",
            others = "complete the .*|finish the .*|type the .*|fill in the .*|(select|choose|pick|mark) the .*|" +
                "(speak|say|read) the .*|listen (and|for|to) .*|read and .*|" +
                "which (one )?(of these|word|sentence|is) .*|what (sound|is|does|comes) .*|answer the .*|" +
                "respond to .*|order the .*|put the .*|tap the .*|arrange the .*|trace the .*|build .*|spot the .*",
        ),
        "de" to Patterns(
            pairs = "(tippe|wahle|finde|verbinde|ordne)( auf)?( die)?( passenden| richtigen)? paare( .*)?",
            translation = "ubersetze .*|schreibe? (das|dies|diesen satz) auf .*|wie sagt man .*|" +
                "wahle die (richtige |korrekte )?(ubersetzung|bedeutung)( aus)?",
            listening = "(tippe|schreibe?|wahle) was du horst|was horst du|sprich .+ nach|(sprich|lies) diesen satz.*",
            others = "tippe .*|schreibe? .*|vervollstandige .*|erganze .*|fulle .*|wahle .*|markiere .*|" +
                "welche[rs]? .*|sprich .*|lies .*|hore? .*|beantworte .*|antworte .*|ordne .*|verbinde .*|bilde .*|" +
                "was (ist|bedeutet|passt|fehlt) .*",
        ),
        "fr" to Patterns(
            pairs = "(touche|associe|trouve|selectionne) les (bonnes )?paires",
            translation = "traduis .*|traduisez .*|ecris (ceci|cela|ca) en .*|comment dit on .*",
            listening = "ecris ce que tu entends|quentends tu|repete .*|prononce .*",
            others = "ecris .*|complete .*|appuie sur .*|choisis .*|selectionne .*|ecoute .*|" +
                "touche .*|lis et .*|reponds .*|coche .*",
        ),
        "es" to Patterns(
            pairs = "(toca|empareja|une|selecciona) (los|las) (pares|parejas)",
            translation = "traduce .*|escribe esto en .*|como se dice .*",
            listening = "escribe lo que (oigas|oyes|escuches|escuchas)|que (escuchas|oyes)|repite .*|di esta .*",
            others = "escribe (lo|la|el|en) .*|selecciona .*|toca (lo|la|las|los|el) .*|elige .*|escucha y .*|lee y .*|completa (la oracion|el) .*|completa la oracion|" +
                "responde .*|marca .*",
        ),
        "it" to Patterns(
            pairs = "(tocca|abbina|seleziona|trova) le (coppie|paia)( corrispondenti)?",
            translation = "traduci .*|scrivi (questo|questa frase) in .*|come si dice .*",
            listening = "scrivi (cio|quello) che senti|cosa senti|ripeti .*|pronuncia .*",
            others = "scrivi .*|seleziona .*|tocca .*|scegli .*|ascolta .*|leggi e .*|" +
                "completa (la frase|il|lo) ?.*|rispondi .*",
        ),
    )

    private val BUTTONS: Map<String, List<String>> = mapOf(
        "en" to listOf(
            "continue", "check", "skip", "got it", "cant listen now", "cant speak now", "explain my answer",
            "explain my mistake", "why", "discuss", "see discussion", "no thanks", "try again", "finish",
        ),
        "de" to listOf(
            "weiter", "prufen", "uberprufen", "uberspringen", "alles klar", "verstanden", "kann gerade nicht zuhoren",
            "kann gerade nicht sprechen", "ich kann gerade nicht zuhoren", "ich kann gerade nicht sprechen",
            "erklar mir meinen fehler", "erklar mir meine antwort", "nein danke", "beenden",
        ),
        "fr" to listOf(
            "continuer", "verifier", "passer", "jai compris", "compris", "je ne peux pas ecouter",
            "je ne peux pas parler", "explique ma reponse", "explique mon erreur",
        ),
        "es" to listOf(
            "continuar", "comprobar", "verificar", "saltar", "entendido", "no puedo escuchar ahora",
            "no puedo hablar ahora", "explicar mi respuesta", "explicar mi error",
        ),
        "it" to listOf(
            "continua", "controlla", "verifica", "salta", "ho capito", "non posso ascoltare ora",
            "non posso parlare ora", "spiega la mia risposta", "spiega il mio errore",
        ),
    )

    private val LABELS: Map<String, List<String>> = mapOf(
        "en" to listOf(
            "meaning", "correct solution", "correct answer", "another correct solution", "another correct answer",
            "you have a typo in your answer", "you have a typo", "pay attention to the accents", "watch out for accents",
            "you missed a space", "you have an extra space", "you used the wrong word", "almost correct", "answer",
        ),
        "de" to listOf(
            "bedeutung", "richtige antwort", "richtige losung", "korrekte losung", "andere richtige losung",
            "andere richtige antwort", "weitere richtige losung", "eine weitere richtige losung", "losung",
            "du hast einen tippfehler in deiner antwort", "du hast einen tippfehler", "achte auf die akzente",
            "beachte die akzente", "du hast ein leerzeichen vergessen", "fast richtig",
        ),
        "fr" to listOf(
            "signification", "bonne reponse", "solution correcte", "autre solution correcte", "solution",
            "attention aux accents", "traduction",
        ),
        "es" to listOf(
            "significado", "solucion correcta", "respuesta correcta", "otra solucion correcta", "presta atencion a los acentos",
            "traduccion",
        ),
        "it" to listOf(
            "significato", "soluzione corretta", "risposta corretta", "altra soluzione corretta",
            "fai attenzione agli accenti", "traduzione",
        ),
    )

    private val BADGES: Map<String, List<String>> = mapOf(
        "en" to listOf("new word", "hard exercise", "previous mistake", "difficult exercise", "review", "legendary"),
        "de" to listOf("neues wort", "schwierige ubung", "fruherer fehler", "vorheriger fehler", "legendar"),
        "fr" to listOf("nouveau mot", "exercice difficile", "erreur precedente"),
        "es" to listOf("palabra nueva", "ejercicio dificil", "error anterior"),
        "it" to listOf("parola nuova", "nuova parola", "esercizio difficile", "errore precedente"),
    )
}
