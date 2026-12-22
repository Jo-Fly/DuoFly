package io.github.jofly.duofly.recognize

import io.github.jofly.duofly.data.Language
import io.github.jofly.duofly.data.Language.CZECH
import io.github.jofly.duofly.data.Language.ENGLISH
import io.github.jofly.duofly.data.Language.FRENCH
import io.github.jofly.duofly.data.Language.GREEK
import io.github.jofly.duofly.data.Language.ITALIAN
import io.github.jofly.duofly.data.Language.LATIN
import io.github.jofly.duofly.data.Language.RUSSIAN
import io.github.jofly.duofly.data.Language.SPANISH
import io.github.jofly.duofly.data.Language.UKRAINIAN
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LanguageJudgeTest {

    /** Satz in der Lernsprache und Übersetzung; alle Sätze sind für diesen Test selbst geschrieben. */
    private val overEnglish: Map<Language, List<Pair<String, String>>> = mapOf(
        LATIN to listOf(
            "Psittacus meus vinum bibit." to "My parrot drinks wine.",
            "Ubi est soror tua?" to "Where is your sister?",
            "Pueri in foro ludunt." to "The boys play in the forum.",
            "Mercator novas tunicas vendit." to "The merchant sells new tunics.",
            "Duae mustelae sub lecto dormiunt." to "Two weasels sleep under the bed.",
            "Hodie pluit." to "It is raining today.",
            "Quis fenestram aperuit?" to "Who opened the window?",
            "Uxor mea panem coquit." to "My wife bakes bread.",
            "Senex iratus clamat." to "The angry old man shouts.",
            "Nolite currere, liberi!" to "Do not run, children!",
        ),
        CZECH to listOf(
            "Moje sestra má nového psa." to "My sister has a new dog.",
            "Proč se pořád směješ?" to "Why do you keep laughing?",
            "V zimě tady často sněží." to "It often snows here in winter.",
            "Dáš si ještě polévku?" to "Will you have more soup?",
            "Ten vlak jede do Prahy." to "That train goes to Prague.",
            "Naši sousedé jsou hluční." to "Our neighbors are noisy.",
            "Kolik stojí ta modrá košile?" to "How much is that blue shirt?",
            "Dobrou noc!" to "Good night!",
            "Babička peče koláče." to "Grandma is baking pies.",
            "Hledám svoje klíče." to "I am looking for my keys.",
        ),
        RUSSIAN to listOf(
            "Мой брат живёт в Москве." to "My brother lives in Moscow.",
            "Где находится ближайшая аптека?" to "Where is the nearest pharmacy?",
            "Мы никогда не едим мясо." to "We never eat meat.",
            "У неё три кошки и собака." to "She has three cats and a dog.",
            "Сегодня очень холодно." to "It is very cold today.",
            "Вы говорите по-английски?" to "Do you speak English?",
            "Дети играют в парке." to "The children play in the park.",
            "Это не мой чемодан." to "This is not my suitcase.",
        ),
        UKRAINIAN to listOf(
            "Мій брат живе у Львові." to "My brother lives in Lviv.",
            "Де знаходиться найближча аптека?" to "Where is the nearest pharmacy?",
            "Ми ніколи не їмо м'ясо." to "We never eat meat.",
            "У неї три кішки і собака." to "She has three cats and a dog.",
            "Сьогодні дуже холодно." to "It is very cold today.",
            "Ви розмовляєте англійською?" to "Do you speak English?",
            "Діти граються в парку." to "The children play in the park.",
            "Це не моя валіза." to "This is not my suitcase.",
        ),
        GREEK to listOf(
            "Ο αδερφός μου μένει στην Αθήνα." to "My brother lives in Athens.",
            "Πού είναι το φαρμακείο;" to "Where is the pharmacy?",
            "Καλημέρα!" to "Good morning!",
        ),
    )

    private val overGerman: Map<Language, List<Pair<String, String>>> = mapOf(
        FRENCH to listOf(
            "Mon voisin répare sa vieille voiture." to "Mein Nachbar repariert sein altes Auto.",
            "Il pleut depuis ce matin." to "Es regnet seit heute Morgen.",
            "Nous cherchons un hôtel pas cher." to "Wir suchen ein günstiges Hotel.",
            "Qu'est-ce que tu veux boire ?" to "Was möchtest du trinken?",
            "Elle a oublié son parapluie." to "Sie hat ihren Regenschirm vergessen.",
            "Les enfants jouent dehors." to "Die Kinder spielen draußen.",
            "J'aimerais réserver une table." to "Ich würde gern einen Tisch reservieren.",
            "Bonne nuit !" to "Gute Nacht!",
        ),
        ITALIAN to listOf(
            "Il mio vicino ripara la sua vecchia macchina." to "Mein Nachbar repariert sein altes Auto.",
            "Dove hai messo le chiavi?" to "Wo hast du die Schlüssel hingelegt?",
            "Questa valigia è troppo pesante." to "Dieser Koffer ist zu schwer.",
            "Mia sorella studia medicina." to "Meine Schwester studiert Medizin.",
            "Non abbiamo più zucchero." to "Wir haben keinen Zucker mehr.",
            "Buona notte!" to "Gute Nacht!",
            "I bambini giocano fuori." to "Die Kinder spielen draußen.",
            "Vorrei prenotare un tavolo." to "Ich würde gern einen Tisch reservieren.",
        ),
        SPANISH to listOf(
            "Mi vecino repara su coche viejo." to "Mein Nachbar repariert sein altes Auto.",
            "¿Dónde pusiste las llaves?" to "Wo hast du die Schlüssel hingelegt?",
            "Esta maleta es demasiado pesada." to "Dieser Koffer ist zu schwer.",
            "Mi hermana estudia medicina." to "Meine Schwester studiert Medizin.",
            "Ya no tenemos azúcar." to "Wir haben keinen Zucker mehr.",
            "¡Buenas noches!" to "Gute Nacht!",
            "Los niños juegan afuera." to "Die Kinder spielen draußen.",
            "Quisiera reservar una mesa." to "Ich würde gern einen Tisch reservieren.",
        ),
        ENGLISH to listOf(
            "My neighbor is fixing his old car." to "Mein Nachbar repariert sein altes Auto.",
            "Where did you put the keys?" to "Wo hast du die Schlüssel hingelegt?",
            "We have run out of sugar." to "Wir haben keinen Zucker mehr.",
            "Good night!" to "Gute Nacht!",
        ),
    )

    @Test
    fun `erkennt die Lernsprache mit Übersetzung daneben`() {
        val mistakes = ArrayList<String>()
        for ((ui, courses) in listOf("en" to overEnglish, "de" to overGerman)) {
            for ((language, sentences) in courses) for ((sentence, meaning) in sentences) {
                val result = LanguageJudge.judge(
                    listOf(Evidence(sentence), Evidence(meaning, isExercise = false)),
                    Clues(interfaceLanguage = ui, showsTranslation = true),
                )
                if (result.language != language || !result.isCertain) {
                    mistakes += "$sentence -> ${result.language} (${result.certainty})"
                }
                if (result.language == language) {
                    assertTrue("$sentence ist Lernsprache", result.foreignness[0] > 0)
                    assertTrue("$meaning ist Übersetzung", result.foreignness[1] < 0)
                }
            }
        }
        assertEquals("Falsch oder unsicher erkannt", emptyList<String>(), mistakes)
    }

    @Test
    fun `erkennt den Satz auch ohne Übersetzung`() {
        val mistakes = ArrayList<String>()
        for ((ui, courses) in listOf("en" to overEnglish, "de" to overGerman)) {
            for ((language, sentences) in courses) for ((sentence, _) in sentences) {
                val result = LanguageJudge.judge(listOf(Evidence(sentence)), Clues(interfaceLanguage = ui))
                if (result.language != language) mistakes += "$sentence -> ${result.language} (${result.certainty})"
            }
        }
        assertEquals("Falsch erkannt", emptyList<String>(), mistakes)
    }

    @Test
    fun `trennt Russisch und Ukrainisch an den eigenen Buchstaben`() {
        assertEquals(RUSSIAN, LanguageJudge.judge(listOf(Evidence("Мы были дома"))).language)
        assertEquals(UKRAINIAN, LanguageJudge.judge(listOf(Evidence("Ми були вдома"))).language)
    }

    @Test
    fun `rein englische Übung ist ein Englischkurs`() {
        val clues = Clues(interfaceLanguage = "en")
        val result = LanguageJudge.judge(listOf(Evidence("Their dog barks at every cyclist.")), clues)
        assertEquals(ENGLISH, result.language)
        assertTrue(result.isCertain)
    }

    @Test
    fun `nur die Übersetzung zu sehen genügt nicht`() {
        val onlyMeaning = listOf(Evidence("The old lighthouse is closed.", isExercise = false))
        val clues = Clues(interfaceLanguage = "en", showsTranslation = true)
        assertFalse(LanguageJudge.judge(onlyMeaning, clues).isCertain)
        assertFalse(LanguageJudge.judge(onlyMeaning, Clues(interfaceLanguage = "en")).isCertain)
        assertFalse(LanguageJudge.judge(emptyList(), clues).isCertain)
    }

    @Test
    fun `der Nachbar hilft nur, wenn der Text nichts verrät`() {
        val nothing = LanguageJudge.judge(emptyList(), Clues("en", neighbour = CZECH))
        assertEquals(CZECH, nothing.language)
        assertFalse(nothing.isCertain)
        val clear = LanguageJudge.judge(listOf(Evidence("Pueri in foro ludunt.")), Clues("en", neighbour = CZECH))
        assertEquals(LATIN, clear.language)
        assertTrue(clear.isCertain)
    }

    @Test
    fun `ein falsch gelesenes Wort kippt die Entscheidung nicht`() {
        val lines = listOf(
            Evidence("Mia sorella studia medicina."),
            Evidence("апа", weight = 0.5),
            Evidence("Meine Schwester studiert Medizin.", isExercise = false),
        )
        val result = LanguageJudge.judge(lines, Clues("de", showsTranslation = true))
        assertEquals(ITALIAN, result.language)
        assertTrue(result.isCertain)
    }

    @Test
    fun `beim Hören gehört jedes Wort der Übung zur Lernsprache`() {
        val lines = listOf(
            Evidence("The librarian never talks about her pirates."),
            Evidence("scholars", weight = 0.5),
        )
        val result = LanguageJudge.judge(lines, Clues("en", exerciseIsForeign = true))
        assertEquals(ENGLISH, result.language)
        assertTrue(result.isCertain)
    }

    @Test
    fun `eine feststehende Sprache wird nicht mehr angezweifelt`() {
        val lines = listOf(Evidence("Mia sorella studia medicina."), Evidence("My sister studies medicine."))
        val result = LanguageJudge.judge(lines, Clues("en"), known = ITALIAN)
        assertEquals(ITALIAN, result.language)
        assertTrue(result.foreignness[0] > 0)
        assertTrue(result.foreignness[1] < 0)
    }
}
