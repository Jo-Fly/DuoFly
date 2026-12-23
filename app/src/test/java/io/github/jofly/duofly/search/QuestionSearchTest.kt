package io.github.jofly.duofly.search

import io.github.jofly.duofly.data.Language
import io.github.jofly.duofly.data.SearchRow
import io.github.jofly.duofly.data.ShotTile
import io.github.jofly.duofly.recognize.TextKey
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class QuestionSearchTest {

    private val search = QuestionSearch(
        listOf(
            row(1, Language.SPANISH, "El perro duerme en el jardín.\nDer Hund schläft im Garten."),
            row(2, Language.SPANISH, "La perra come.\nDie Hündin frisst."),
            row(3, Language.ENGLISH, "The dog sleeps.\nDer Hund schläft."),
            row(4, Language.RUSSIAN, "Спасибо за помощь!\nDanke für die Hilfe!"),
            row(5, Language.GREEK, "Καλημέρα, τι κάνεις;\nGuten Morgen, wie geht es dir?"),
            row(6, Language.SPANISH, "Hasta mañana.\nBis morgen.", note = "Abschied"),
        ),
    )

    private fun row(id: Long, language: Language, text: String, note: String = "") = SearchRow(
        ShotTile(id, "/Screenshots/Screenshot_20260101-12000$id.jpg", 0, 0, position = id, rating = null, note = note, text = text, groupId = null, isReady = false, onLearnRoll = false),
        language,
        TextKey.of(text),
    )

    private fun find(input: String, only: Language? = null) = search.find(SearchQuery(input), only)

    private val Hits.ids get() = questions.map { it.shot.id }

    @Test
    fun `sucht in allen Sprachen, bei gleich guten Treffern die kürzere Frage zuerst`() {
        val hits = find("Hund")
        assertEquals(listOf(3L, 1L, 2L), hits.ids)
        assertTrue(hits.isExact)
        assertEquals(mapOf(Language.SPANISH to 2, Language.ENGLISH to 1), hits.counts)
    }

    @Test
    fun `eine Sprache allein, die Trefferzahlen gelten weiter für alle`() {
        val hits = find("Hund", only = Language.ENGLISH)
        assertEquals(listOf(3L), hits.ids)
        assertEquals(3, hits.total)
    }

    @Test
    fun `alle Wörter müssen vorkommen, die Reihenfolge ist egal`() {
        assertEquals(listOf(1L), find("garten hund").ids)
        assertEquals(listOf(1L), find("jardin perro").ids)
    }

    @Test
    fun `das ganze Wort steht vor dem Wortanfang, auch wenn die andere Frage kürzer ist`() {
        assertEquals(listOf(1L, 2L), find("Hund", only = Language.SPANISH).ids)
    }

    @Test
    fun `findet Kyrillisch und Griechisch auch in lateinischer Schrift`() {
        assertEquals(listOf(4L), find("spasibo").ids)
        assertEquals(listOf(4L), find("спасибо").ids)
        assertEquals(listOf(5L), find("kalimera").ids)
        assertEquals(listOf(5L), find("καλημερα").ids)
    }

    @Test
    fun `findet auch über die eigene Notiz`() {
        assertEquals(listOf(6L), find("Abschied").ids)
    }

    @Test
    fun `eigene Dateinamen und das Datum im Namen zählen, „Screenshot“ nicht`() {
        val named = SearchRow(
            ShotTile(9, "/Latein/Vokativ 3.jpg", 0, 0, position = 9, rating = null, note = "", text = "Salve, amice!", groupId = null, isReady = false, onLearnRoll = false),
            Language.LATIN, "salve amice",
        )
        val other = row(1, Language.LATIN, "Vale!")
        val search = QuestionSearch(listOf(other, named))
        fun ids(input: String) = search.find(SearchQuery(input)).ids
        assertEquals(listOf(9L), ids("vokativ"))
        assertEquals(listOf(1L), ids("20260101"))
        assertTrue(ids("Screenshot").isEmpty())
    }

    @Test
    fun `Filtern behält die Lernreihenfolge, ohne Suchwort bleiben alle`() {
        assertEquals(listOf(1L, 2L, 3L), search.filter(SearchQuery("hund")).map { it.shot.id })
        assertEquals(6, search.filter(SearchQuery("")).size)
        assertTrue("nur Ähnliches zählt hier nicht", search.filter(SearchQuery("Hubd")).isEmpty())
    }

    @Test
    fun `Anführungszeichen suchen den ganzen Ausdruck`() {
        assertEquals(listOf(5L), find("„wie geht es“").ids)
        assertEquals(false, find("„geht wie“").isExact)
    }

    @Test
    fun `schlägt bei Tippfehlern das Ähnlichste vor`() {
        val hits = find("Hubd")
        assertFalse(hits.isExact)
        assertEquals(listOf(3L, 1L), hits.ids)
    }

    @Test
    fun `leere Eingabe und Unbekanntes finden nichts`() {
        assertTrue(find("  ").ids.isEmpty())
        assertTrue(find("Raumschiffwerft").ids.isEmpty())
    }

    @Test
    fun `hebt die Fundstelle im Original hervor`() {
        fun marks(input: String, text: String, language: Language) = SearchQuery(input).marks(text, language, isExact = true)
        assertEquals(listOf(4..7), marks("hund", "Der Hund schläft", Language.ENGLISH))
        assertEquals(listOf(3..8), marks("jardin", "El jardín", Language.SPANISH))
        assertEquals(listOf(0..6), marks("spasibo", "Спасибо за помощь", Language.RUSSIAN))
    }
}
