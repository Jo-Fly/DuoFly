package io.github.jofly.duofly.recognize

import io.github.jofly.duofly.data.Language
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Prüft die Auswertung an gemalten Seiten, die wie eine Duolingo-Übung aufgebaut sind. */
class RecognizerTest {

    /**
     * Eine Seite im Maßstab eines üblichen Handys (1 dp = 1 Punkt). Wörter werden als Balken gemalt; was
     * die Texterkennung daraus lesen würde, steht in [lines].
     */
    private class Painting(private val background: Int = WHITE, private val text: Int = 0x4B4B4B) {
        val pixels = IntArray(WIDTH * HEIGHT) { background }
        val lines = ArrayList<Line>()

        fun fill(left: Int, top: Int, right: Int, bottom: Int, color: Int) {
            for (y in top until bottom) for (x in left until right) pixels[y * WIDTH + x] = color
        }

        /** Eine Zeile; jeder Buchstabe ist ein Strich, damit Lücken wie bei Schrift entstehen. */
        fun line(left: Int, top: Int, content: String, confidence: Float = 0.9f, isRead: Boolean = true): Line {
            var x = left
            val words = content.split(' ').map { word ->
                val start = x
                for (letter in word) {
                    fill(x, top, x + 6, top + LETTER_HEIGHT, text)
                    x += 8
                }
                Word(word, confidence, Box(start, top, x - 2, top + LETTER_HEIGHT)).also { x += 5 }
            }
            return Line(words).also { if (isRead) lines += it }
        }

        fun chip(left: Int, top: Int, word: String, isTinted: Boolean = false, isRead: Boolean = true): Line {
            val width = word.length * 8 + 28
            fill(left, top, left + width, top + 46, if (isTinted) 0xA6E676 else 0xE4E4E2)
            fill(left + 2, top + 2, left + width - 2, top + 43, if (isTinted) 0xD7FFB4 else background)
            return line(left + 14, top + 15, word, isRead = isRead)
        }

        fun rule(y: Int) = fill(17, y, WIDTH - 17, y + 2, 0xE4E4E2)

        fun banner(top: Int, isWrong: Boolean = false) {
            fill(0, top, WIDTH, HEIGHT, if (isWrong) 0xFFDFE0 else 0xD7FFB8)
            fill(17, 780, WIDTH - 17, 830, if (isWrong) 0xEE3333 else 0x58CC02)
            lines += Line(listOf(Word("CONTINUE", 0.9f, Box(170, 797, 240, 811))))
        }

        val page get() = Page(WIDTH, HEIGHT, pixels)
    }

    private val noScript = ScriptReader { _, _ -> emptyList() }

    private fun read(painting: Painting, scriptReader: ScriptReader = noScript, known: Boolean = true) =
        Recognizer(scriptReader).recognize(painting.page, painting.lines, known)

    @Test
    fun `übrige Kacheln gehören nicht zum Satz`() {
        val painting = Painting().apply {
            line(17, 105, "Übersetze diesen Satz")
            line(190, 220, "Die Kinder spielen draußen.")
            rule(360)
            chip(20, 366, "Los")
            chip(90, 366, "niños")
            chip(180, 366, "juegan")
            chip(280, 366, "afuera")
            rule(416)
            rule(480)
            chip(60, 540, "mesa")
            chip(150, 540, "zapatos")
            banner(690)
            line(60, 715, "Gut gemacht!")
        }
        val reading = read(painting)
        assertEquals(Language.SPANISH, reading.language)
        assertEquals("Los niños juegan afuera\nDie Kinder spielen draußen.", reading.text)
    }

    @Test
    fun `alle Antwortzeilen zählen, auch wenn keine Kachel übrig ist`() {
        val painting = Painting().apply {
            line(17, 105, "Tap what you hear")
            chip(20, 366, "Pueri")
            chip(110, 366, "in")
            rule(416)
            chip(20, 426, "foro")
            chip(110, 426, "ludunt")
            rule(476)
            rule(536)
            banner(690)
        }
        assertEquals("Pueri in foro ludunt", read(painting).text)
    }

    @Test
    fun `nach einem Fehler zählt die richtige Antwort`() {
        val painting = Painting().apply {
            line(17, 105, "Type what you hear")
            line(30, 380, "Dej sestra má psa")
            banner(640, isWrong = true)
            line(17, 665, "Correct answer:")
            line(17, 700, "Moje sestra má nového psa.")
        }
        val reading = read(painting)
        assertEquals(Language.CZECH, reading.language)
        assertEquals("Moje sestra má nového psa.", reading.text)
    }

    @Test
    fun `steht im Kasten nur das fehlende Wort, bleibt die Frage erhalten`() {
        val painting = Painting().apply {
            line(17, 105, "Wähle das fehlende Wort")
            line(30, 220, "Mi hermana bebe leche por la mañana.")
            banner(640, isWrong = true)
            line(17, 665, "Richtige Antwort:")
            line(17, 700, "desayuna")
        }
        assertEquals("Mi hermana bebe leche por la mañana.\ndesayuna", read(painting).text)
    }

    @Test
    fun `im Chat bleibt neben der richtigen Antwort auch die Frage erhalten`() {
        val painting = Painting().apply {
            line(17, 105, "Vervollständige den Chat")
            line(30, 220, "¿Dónde está tu hermano?")
            banner(640, isWrong = true)
            line(17, 665, "Richtige Antwort:")
            line(17, 700, "Mi padre trabaja en el hospital.")
        }
        assertEquals("Mi padre trabaja en el hospital.\n¿Dónde está tu hermano?", read(painting).text)
    }

    @Test
    fun `ein Wort in der Überschrift gehört zur Frage`() {
        for (question in listOf("Was bedeutet „ventana“?", "Was bedeutet ,,ventana\"?")) {
            val painting = Painting().apply {
                line(17, 105, question)
                line(30, 260, "Fenster")
                banner(690)
            }
            assertEquals("ventana\nFenster", read(painting).text)
        }
    }

    @Test
    fun `ein Ausdruck in der Überschrift bleibt ganz`() {
        val painting = Painting().apply {
            line(17, 105, "Wie sagt man „das alte Haus“?")
            line(30, 260, "la casa vieja")
            banner(690)
        }
        assertEquals("la casa vieja\ndas alte Haus", read(painting).text)
    }

    @Test
    fun `beim Ankreuzen zählt nur die markierte Antwort`() {
        val painting = Painting().apply {
            line(17, 105, "Wähle die richtige Übersetzung")
            line(190, 200, "Gute Nacht!")
            for ((i, text) in listOf("buonasera", "buonanotte", "arrivederci").withIndex()) {
                val top = 330 + i * 70
                val isChosen = i == 1
                fill(17, top, WIDTH - 17, top + 56, if (isChosen) 0xA6E676 else 0xE4E4E2)
                fill(19, top + 2, WIDTH - 19, top + 53, if (isChosen) 0xD7FFB4 else WHITE)
                line(150, top + 20, text)
            }
            banner(690)
        }
        assertEquals("buonanotte\nGute Nacht!", read(painting).text)
    }

    @Test
    fun `Kyrillisch wird mit den passenden Sprachdaten nachgelesen`() {
        val sentence = listOf("Діти", "граються", "в", "парку.")
        val painting = Painting().apply {
            line(17, 105, "Type what you hear")
            // Die schnelle Erkennung sieht hier nur Buchstabensalat.
            line(60, 380, "Aitn rpaiotbcr B napky.", confidence = 0.45f)
            banner(620)
            line(17, 650, "Meaning:")
            line(17, 690, "The children play in the park.")
        }
        val asked = ArrayList<ScriptModel>()
        val reading = read(
            painting,
            { snippet, model ->
                asked += model
                val isUkrainian = model == ScriptModel.UKRAINIAN
                sentence.mapIndexed { i, word ->
                    val box = Box(snippet.box.left + i * 50, snippet.box.top, snippet.box.left + i * 50 + 45, snippet.box.bottom)
                    Word(if (isUkrainian) word else word.replace('і', 'и'), if (isUkrainian) 0.95f else 0.7f, box)
                }
            },
        )
        assertEquals(Language.UKRAINIAN, reading.language)
        assertEquals("Діти граються в парку.\nThe children play in the park.", reading.text)
        assertTrue("fragt alle Schriften", asked.toSet().size == 3)
    }

    @Test
    fun `sicher gelesene lateinische Schrift braucht kein zweites Lesen`() {
        val painting = Painting().apply {
            line(17, 105, "Übersetze diesen Satz")
            line(190, 220, "Mia sorella studia medicina.")
            line(30, 380, "Meine Schwester studiert Medizin")
            banner(690)
        }
        val reading = read(painting, { _, _ -> error("sollte nicht gefragt werden") })
        assertEquals(Language.ITALIAN, reading.language)
        assertEquals("Mia sorella studia medicina.\nMeine Schwester studiert Medizin", reading.text)
    }

    @Test
    fun `andere Apps werden erkannt und bleiben liegen`() {
        val chat = Painting().apply {
            line(60, 60, "Familie")
            line(30, 200, "Kommst du heute zum Essen?")
            line(150, 300, "Ja, ich bringe Kuchen mit.")
        }
        val reading = read(chat, known = false)
        assertEquals(Reading.Origin.SOMETHING_ELSE, reading.origin)
        assertNull(reading.language)
    }

    @Test
    fun `Duolingo wird auch ohne passenden Dateinamen erkannt`() {
        val painting = Painting().apply {
            line(17, 105, "Translate this sentence")
            line(190, 220, "Ubi est soror tua?")
            line(30, 380, "Where is your sister")
            banner(690)
        }
        val reading = read(painting, known = false)
        assertEquals(Reading.Origin.DUOLINGO, reading.origin)
        assertEquals(Language.LATIN, reading.language)
    }

    @Test
    fun `dunkles Design`() {
        val painting = Painting(background = 0x131F24, text = 0xF1F7FB).apply {
            line(17, 105, "Translate this sentence")
            line(190, 220, "Babička peče koláče.")
            line(30, 380, "Grandma is baking pies")
            fill(0, 690, WIDTH, HEIGHT, 0x202F36)
            fill(17, 780, WIDTH - 17, 830, 0x93D333)
            lines += Line(listOf(Word("CONTINUE", 0.9f, Box(170, 797, 240, 811))))
        }
        val layout = ScreenLayout.of(painting.page, painting.lines)
        assertTrue(painting.page.isDark)
        assertEquals(690, layout.feedbackTop)
        assertFalse(layout.wasWrong)
        assertEquals("Babička peče koláče.\nGrandma is baking pies", read(painting, known = false).text)
    }

    private companion object {
        const val WIDTH = 411
        const val HEIGHT = 890
        const val WHITE = 0xFFFFFF
        const val LETTER_HEIGHT = 15
    }
}
