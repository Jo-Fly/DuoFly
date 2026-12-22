package io.github.jofly.duofly.recognize

import io.github.jofly.duofly.recognize.UiText.Kind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UiTextTest {
    @Test
    fun `Überschriften verraten Aufgabe und Oberflächensprache`() {
        val expected = mapOf(
            "Translate this sentence" to (Kind.TRANSLATION to "en"),
            "Übersetze diesen Satz" to (Kind.TRANSLATION to "de"),
            "Tap what you hear" to (Kind.LISTENING to "en"),
            "Type the missing word" to (Kind.HEADLINE to "en"),
            "Repeat after Lily" to (Kind.LISTENING to "en"),
            "Complete the sentence" to (Kind.HEADLINE to "en"),
            "Sprich 0scar nach" to (Kind.LISTENING to "de"),
            "Was hörst du?" to (Kind.LISTENING to "de"),
            "Schreibe das fehlende Wort" to (Kind.HEADLINE to "de"),
            "Tippe die Paare an" to (Kind.PAIRS to "de"),
            "Tap the matching pairs" to (Kind.PAIRS to "en"),
            "Écris ce que tu entends" to (Kind.LISTENING to "fr"),
            "Traduce esta oración" to (Kind.TRANSLATION to "es"),
            "Completa la frase" to (Kind.HEADLINE to "it"),
        )
        for ((text, match) in expected) {
            val found = UiText.headline(text)
            assertEquals(text, match, found?.let { it.kind to it.language })
        }
    }

    @Test
    fun `gewöhnliche Sätze sind keine Überschriften`() {
        assertNull(UiText.headline("Die Kinder spielen draußen."))
        assertNull(UiText.headline("Pueri in foro ludunt."))
    }

    @Test
    fun `Knöpfe werden trotz Lesefehlern erkannt`() {
        assertEquals("en", UiText.button("cONTINUE")?.language)
        assertEquals("de", UiText.button("ERKLÄR MIR MEINE ANTWO RT")?.language)
        assertEquals("de", UiText.button("ALLES KLAR")?.language)
        assertNull(UiText.button("Ich gehe weiter."))
    }

    @Test
    fun `trennt Einleitung und Lösung`() {
        assertEquals("en", UiText.splitAtLabel("OGood! Meaning:").first?.language)
        assertEquals("", UiText.splitAtLabel("Bedeutung:").second)
        val (label, rest) = UiText.splitAtLabel("Richtige Antwort: Il pleut.")
        assertEquals("de", label?.language)
        assertEquals("Il pleut.", rest)
        assertNull(UiText.splitAtLabel("It is 5:30.").first)
    }

    @Test
    fun `unterscheidet Bedeutung und richtige Antwort`() {
        assertTrue(UiText.isMeaning("Nice! Meaning:"))
        assertTrue(UiText.isMeaning("Bedeutung:"))
        assertFalse(UiText.isMeaning("Richtige Antwort:"))
    }

    @Test
    fun `erkennt Serien und Abzeichen`() {
        assertTrue(UiText.isCombo("COMBO >x3"))
        assertTrue(UiText.isCombo("PERFECT"))
        assertFalse(UiText.isCombo("Combine them"))
        assertEquals("de", UiText.badge("sCHWIERIGE ÜBUNG")?.language)
        assertEquals("en", UiText.badge("NEW WORD")?.language)
    }

    @Test
    fun `Bearbeitungsabstand zählt Änderungen`() {
        assertEquals(0, UiText.editDistance("weiter", "weiter"))
        assertEquals(1, UiText.editDistance("weiter", "welter"))
        assertEquals(3, UiText.editDistance("abc", ""))
    }
}
