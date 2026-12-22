package io.github.jofly.duofly.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LanguageTest {
    @Test
    fun `findet vorhandene Sprachordner in üblichen Schreibweisen`() {
        val folders = mapOf(
            "Latein" to Language.LATIN,
            "latin" to Language.LATIN,
            "Duolingo Latein" to Language.LATIN,
            "Franzoesisch" to Language.FRENCH,
            "Français" to Language.FRENCH,
            "Čeština" to Language.CZECH,
            "SPANISCH" to Language.SPANISH,
            "Español" to Language.SPANISH,
            "Українська" to Language.UKRAINIAN,
            "Ελληνικά" to Language.GREEK,
            "Screenshots_Russisch" to Language.RUSSIAN,
        )
        folders.forEach { (name, language) -> assertEquals(name, language, Language.ofFolder(name)) }
    }

    @Test
    fun `fremde Ordner gelten nicht als Sprachordner`() {
        listOf("Urlaub", "WhatsApp Images", "Duolingo", "Englisch Vokabeln Klasse 7", "").forEach {
            assertNull(it, Language.ofFolder(it))
        }
    }

    @Test
    fun `jede Sprache hat einen eigenen Buchstaben, Code und gut unterscheidbaren Farbton`() {
        assertEquals(9, Language.entries.map { it.letter }.toSet().size)
        assertEquals(9, Language.entries.map { it.code }.toSet().size)
        val hues = Language.entries.map { it.hue }.sorted()
        val gaps = hues.zipWithNext { a, b -> b - a } + (hues.first() + 360 - hues.last())
        assertTrue("Farbtöne liegen zu dicht: $hues", gaps.min() >= 30f)
    }
}
