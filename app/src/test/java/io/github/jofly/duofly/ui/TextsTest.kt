package io.github.jofly.duofly.ui

import io.github.jofly.duofly.ui.settings.ago
import org.junit.Assert.assertEquals
import org.junit.Test

class TextsTest {
    @Test
    fun `Zeitangaben sind immer deutsch`() {
        val minute = 60_000L
        fun after(minutes: Long) = ago(0, minutes * minute)
        assertEquals("gerade eben", after(0))
        assertEquals("vor einer Minute", after(1))
        assertEquals("vor 59 Minuten", after(59))
        assertEquals("vor einer Stunde", after(60))
        assertEquals("vor 23 Stunden", after(24 * 60 - 1))
        assertEquals("gestern", after(24 * 60))
        assertEquals("vor 2 Tagen", after(48 * 60))
    }

    @Test
    fun `eins ist ein Bild und Tausender bekommen einen Punkt`() {
        assertEquals("1 Bild", images(1))
        assertEquals("2 Bilder", images(2))
        assertEquals("3.412 Bilder", images(3412))
    }
}