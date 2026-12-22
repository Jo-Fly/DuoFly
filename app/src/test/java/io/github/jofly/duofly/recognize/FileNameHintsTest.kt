package io.github.jofly.duofly.recognize

import java.text.SimpleDateFormat
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FileNameHintsTest {
    private fun millis(text: String) = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.ROOT).parse(text)!!.time

    private fun assertHints(name: String, time: String?, app: String?) {
        val hints = FileNameHints.parse(name)
        assertEquals("Zeit in $name", time?.let(::millis), hints.takenAt)
        assertEquals("App in $name", app, hints.app)
    }

    @Test
    fun `Samsung nennt die App`() {
        assertHints("Screenshot_20261222_200212_Duolingo.jpg", "2026-12-22 20:02:12", "Duolingo")
        assertHints("Screenshot_20190115-123456_Duolingo.jpg", "2019-01-15 12:34:56", "Duolingo")
        assertHints("Screenshot_20261222_200212_Duolingo(1).jpg", "2026-12-22 20:02:12", "Duolingo")
        assertHints("Screenshot_20261222_200212_One UI Home.jpg", "2026-12-22 20:02:12", "One UI Home")
    }

    @Test
    fun `Xiaomi und Huawei nennen den Paketnamen`() {
        assertHints("Screenshot_2024-01-15-12-34-56-789_com.duolingo.jpg", "2024-01-15 12:34:56", "com.duolingo")
        assertHints("Screenshot_20200101_123456_com.whatsapp.jpg", "2020-01-01 12:34:56", "com.whatsapp")
    }

    @Test
    fun `Prüfsummen und Zähler sind keine App`() {
        assertHints(
            "Screenshot_2021-04-22-13-55-05-07_a23b203fd3aafc6dcb84e438dda678b6.jpg", "2021-04-22 13:55:05", null,
        )
        assertHints("Screenshot_20240115-123456.png", "2024-01-15 12:34:56", null)
        assertHints("Screenshot_20240115-123456~2.png", "2024-01-15 12:34:56", null)
        assertHints("Screenshot_2016-01-15-12-34-56.png", "2016-01-15 12:34:56", null)
    }

    @Test
    fun `aus WhatsApp stammende Namen verraten nur die Zeit`() {
        assertHints("WhatsApp Image 2026-12-22 at 13.01.52 (1).jpeg", "2026-12-22 13:01:52", null)
    }

    @Test
    fun `unbrauchbare Namen stören nicht`() {
        assertHints("IMG-20261222-WA0012.jpg", null, null)
        assertHints("Screenshot_20269922_200212_Duolingo.jpg", null, null)
        assertHints("latein.png", null, null)
        assertHints("", null, null)
    }

    @Test
    fun `erkennt Duolingo und schließt andere Apps aus`() {
        assertTrue(FileNameHints.parse("Screenshot_20261222_200212_Duolingo.jpg").saysDuolingo)
        assertTrue(FileNameHints.parse("duolingo latein 3.png").saysDuolingo)
        val other = FileNameHints.parse("Screenshot_20261222_200212_WhatsApp.jpg")
        assertFalse(other.saysDuolingo)
        assertTrue(other.saysOtherApp)
        val unknown = FileNameHints.parse("Screenshot_20240115-123456.png")
        assertFalse(unknown.saysDuolingo)
        assertFalse(unknown.saysOtherApp)
        assertNull(unknown.app)
    }
}
