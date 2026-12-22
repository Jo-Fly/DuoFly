package io.github.jofly.duofly.files

import io.github.jofly.duofly.data.KeptApart
import io.github.jofly.duofly.data.TextEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DuplicateFinderTest {
    private fun entries(vararg texts: String) = texts.mapIndexed { i, text -> TextEntry(i + 1L, text) }

    @Test
    fun `gleicher Satz mit anderer Übersetzung ist doppelt`() {
        val groups = DuplicateFinder.find(
            entries(
                "pueri in foro ludunt\nthe boys play in the forum",
                "hodie pluit\nit is raining today",
                "pueri in foro ludunt\nboys are playing in the forum",
            ),
        )
        assertEquals(listOf(DuplicateGroup(listOf(1, 3), isExact = true)), groups)
    }

    @Test
    fun `gleiche Übersetzung allein macht noch kein Duplikat`() {
        val groups = DuplicateFinder.find(
            entries("bona nox\ngood night", "dobrou noc\ngood night"),
        )
        assertTrue(groups.isEmpty())
    }

    @Test
    fun `Lesefehler werden als ähnlich gemeldet`() {
        val groups = DuplicateFinder.find(
            entries("la maleta de mi hermana es azul", "la maieta de mi hermana es azul", "la mesa es azul"),
        )
        assertEquals(listOf(DuplicateGroup(listOf(1, 2), isExact = false)), groups)
    }

    @Test
    fun `ein anderes Wort ist ein anderer Satz`() {
        assertFalse(DuplicateFinder.isSimilar("er kauft teure autos", "er kauft teure hauser"))
        assertFalse(DuplicateFinder.isSimilar("il mange une pomme", "elle mange une pomme"))
        assertTrue(DuplicateFinder.isSimilar("ich mochte einen tisch reservieren", "ich mochte einen tisch reserviern"))
    }

    @Test
    fun `bewusst behaltene Bilder werden nicht noch einmal gemeldet`() {
        val texts = entries("hodie pluit", "hodie pluit", "hodie pluit")
        val apart = listOf(KeptApart(1, 2), KeptApart(1, 3), KeptApart(2, 3))
        assertTrue(DuplicateFinder.find(texts, apart).isEmpty())
        // Kommt später ein weiteres dazu, erscheint die Gruppe wieder.
        val more = DuplicateFinder.find(texts + TextEntry(4, "hodie pluit"), apart)
        assertEquals(listOf(1L, 2L, 3L, 4L), more.single().ids)
    }

    @Test
    fun `leere Texte zählen nicht als gleich`() {
        assertTrue(DuplicateFinder.find(entries("", "", "?", "?")).isEmpty())
    }

    @Test
    fun `sichere Treffer stehen vor ähnlichen`() {
        val groups = DuplicateFinder.find(
            entries("mein nachbar repariert sein altes auto", "mein nachbar repariert sein altes autc", "gute nacht", "gute nacht"),
        )
        assertEquals(listOf(true, false), groups.map { it.isExact })
    }

    @Test
    fun `mehrere tausend Sätze gehen schnell genug`() {
        val words = listOf("ich", "du", "er", "sie", "wir", "kaufen", "sehen", "gehen", "haus", "auto", "hund", "katze", "heute", "morgen")
        val random = kotlin.random.Random(7)
        val many = List(5000) { i -> TextEntry(i.toLong(), List(7) { words.random(random) }.joinToString(" ") + " nr$i") }
        val start = System.nanoTime()
        DuplicateFinder.find(many)
        val seconds = (System.nanoTime() - start) / 1e9
        assertTrue("dauerte $seconds s", seconds < 10)
    }
}
