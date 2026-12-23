package io.github.jofly.duofly.recognize

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WordPageTest {
    private val question = "The boats left the harbour early\nDie Boote verließen früh den Hafen"

    @Test
    fun `erkennt eine Wörterbuchseite an Überschriften und Wortarten`() {
        val lines = listOf("Übersetzungen DE/EN", "harbour", "Substantive", "harbour Hafen {m}", "harbour Zuflucht {f}")
        assertTrue(WordPage.explains(lines, question, isPlain = true))
        assertTrue("auch ohne gemeinsames Wort", WordPage.explains(lines, "Salve", isPlain = false))
    }

    @Test
    fun `eine schlichte Seite, die das Wort immer wieder nennt, erklärt es`() {
        val lines = listOf("harbour", "ein Harbour ist ein geschützter Platz", "viele harbours liegen am Meer")
        assertTrue(WordPage.explains(lines, question, isPlain = true))
        assertFalse("ein buntes Bild nicht", WordPage.explains(lines, question, isPlain = false))
    }

    @Test
    fun `Nachrichten und Alltagswörter genügen nicht`() {
        val chat = listOf("Kommst du heute noch?", "Ja, ich bin früh da", "Wir treffen uns am Hafen", "Super, bis dann!")
        assertFalse(WordPage.explains(chat, question, isPlain = true))
        assertFalse(WordPage.explains(listOf("nicht", "nicht", "nicht", "immer"), "Ich bin nicht immer da", isPlain = true))
    }

    @Test
    fun `findet das nachgeschlagene Wort auch mit anderer Endung`() {
        assertEquals("harbour" to 2, WordPage.sharedWord(listOf("harbours", "the Harbour", "hardware"), question))
    }

    private fun screen(change: (x: Int, y: Int) -> Int?) = Look(
        IntArray(Look.WIDTH * Look.HEIGHT) { i ->
            val x = i % Look.WIDTH
            val y = i / Look.WIDTH
            change(x, y) ?: when {
                y in 7..12 && x in 8..40 -> 0xFF1CB0F6.toInt()
                y in 30..60 && x in 10..25 -> 0xFFA56EFF.toInt()
                y in 32..56 && x in 32..64 && (x + y) % 3 == 0 -> 0xFF4B4B4B.toInt()
                y in 65..86 && x in 4..60 -> 0xFFD7FFB8.toInt()
                y in 108..118 && x in 8..64 -> 0xFFE5E5E5.toInt()
                else -> -1
            }
        },
    )

    private val exercise = screen { _, _ -> null }

    @Test
    fun `ein graues Fenster über der Übung ändert die Übung nicht`() {
        val popup = screen { x, y -> if (y in 46..78 && x in 30..52) 0xFFF7F7F7.toInt() else null }
        assertTrue(popup.showsSameExercise(exercise, sharedWords = 0.9f))
        assertTrue(popup.isPlain)
    }

    @Test
    fun `gleiche Figur mit anderem Satz oder anderem Fortschritt ist eine andere Übung`() {
        assertFalse(exercise.showsSameExercise(exercise, sharedWords = 0.1f))
        val later = screen { x, y -> if (y in 7..12 && x in 20..40) 0xFFE5E5E5.toInt() else null }
        assertFalse(later.showsSameExercise(exercise, sharedWords = 0.9f))
    }
}
