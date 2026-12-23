package io.github.jofly.duofly.learn

import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class JQEngineTest {
    private fun engine(count: Int, size: Int = 6, seed: Int = 1, change: (QuizItem) -> Unit = {}) =
        JQEngine(List(count) { QuizItem(it + 1L).also(change) }, size, rand = Random(seed))

    @Test
    fun `die Lernrolle füllt sich zufällig aus dem Fragentopf`() {
        val rolls = (1..5).map { seed -> engine(100, seed = seed).apply { createLearnRoll() }.learnRoll.map { it.id } }
        assertTrue(rolls.all { it.size == 6 })
        assertTrue(rolls.distinct().size > 1)
    }

    @Test
    fun `gibt es weniger Karten als Plätze, liegen alle auf der Rolle`() {
        assertEquals(4, engine(4).apply { createLearnRoll() }.learnRoll.size)
    }

    @Test
    fun `1 bis 5 bleiben auf der Lernrolle, mit keiner bis vier Sperren`() {
        for (rating in 1..5) {
            val engine = engine(50).apply { createLearnRoll() }
            val item = engine.learnRoll.first()
            engine.rate(item, rating)
            assertTrue(item.onLearnRoll)
            assertEquals(rating - 1, item.tasksBlocked)
            assertEquals(6, engine.learnRoll.size)
        }
    }

    @Test
    fun `6 bis 9 fliegen von der Rolle, bleiben im Topf und haben null bis drei Sperren`() {
        for (rating in 6..9) {
            val engine = engine(50).apply { createLearnRoll() }
            val item = engine.learnRoll.first()
            engine.rate(item, rating)
            assertFalse(item.onLearnRoll)
            assertFalse(item.isReady)
            assertEquals(rating - 6, item.tasksBlocked)
            assertEquals("ein neuer rückt nach", 6, engine.learnRoll.size)
            assertEquals(50, engine.unAskedQuestions.size)
        }
    }

    @Test
    fun `10 wirft aus dem Fragentopf`() {
        val engine = engine(50).apply { createLearnRoll() }
        val item = engine.learnRoll.first()
        engine.rate(item, 10)
        assertTrue(item.isReady)
        assertEquals(49, engine.unAskedQuestions.size)
        assertEquals(6, engine.learnRoll.size)
    }

    @Test
    fun `jeder Treffer auf eine gesperrte Karte kostet eine Sperre`() {
        val engine = engine(1) { it.onLearnRoll = true; it.tasksBlocked = 4 }
        assertEquals(1L, engine.getRandomLearnRollQuizItem()?.id)
        assertEquals(0, engine.quizItem(1)?.tasksBlocked)
    }

    @Test
    fun `je schlechter gewusst, desto öfter kommt eine Karte`() {
        val shown = HashMap<Long, Int>()
        val engine = engine(5) { it.onLearnRoll = true }
        repeat(5_000) {
            val item = engine.getRandomLearnRollQuizItem()!!
            engine.setNoAsk(item.id)
            shown.merge(item.id, 1, Int::plus)
            engine.rate(item, item.id.toInt())
        }
        val counts = (1L..5L).map { shown.getValue(it) }
        assertEquals(counts.sortedDescending(), counts)
    }

    @Test
    fun `die gerade gezeigte Karte kommt nicht gleich noch einmal`() {
        val engine = engine(30).apply { createLearnRoll() }
        var last = 0L
        repeat(300) {
            val item = engine.getRandomLearnRollQuizItem()!!
            assertTrue(item.id != last)
            engine.setNoAsk(item.id)
            last = item.id
            engine.rate(item, 1)
        }
    }

    @Test
    fun `sind im Topf nur gesperrte Karten, wartet der Platz auf der Rolle`() {
        val engine = engine(6)
        engine.createLearnRoll()
        val item = engine.learnRoll.first()
        engine.rate(item, 9)
        assertEquals("allein im Topf und gerade erst geflogen", 5, engine.learnRoll.size)
        var tries = 0
        while (!item.onLearnRoll) {
            engine.createLearnRoll()
            tries++
        }
        assertEquals("dreimal übersprungen, beim vierten Mal genommen", 4, tries)
    }

    @Test
    fun `nichts bleibt hängen, auch wenn nur eine gesperrte Karte übrig ist`() {
        val engine = engine(1).apply { createLearnRoll() }
        val item = engine.learnRoll.single()
        engine.rate(item, 9)
        assertNotNull(engine.getRandomLearnRollQuizItem())
        engine.rate(item, 10)
        assertNull(engine.getRandomLearnRollQuizItem())
        assertTrue(engine.unAskedQuestions.isEmpty())
    }

    @Test
    fun `von vorn beginnen legt alles zurück und behält die Bewertung`() {
        val engine = engine(10).apply { createLearnRoll() }
        engine.learnRoll.toList().forEach { engine.rate(it, 10) }
        engine.resetUnAskedQuestions()
        assertEquals(10, engine.unAskedQuestions.size)
        assertEquals(6, engine.learnRoll.size)
        assertEquals(6, (1L..10L).count { engine.quizItem(it)?.rating == 10 })
    }

    @Test
    fun `eine kleinere Rolle gibt zuerst Unbewertetes zurück`() {
        val engine = engine(6) { it.onLearnRoll = true; it.rating = if (it.id <= 3) 2 else null }
        val small = JQEngine((1L..6L).map { engine.quizItem(it)!! }, 3, rand = Random(1))
        small.shortenLearnRoll(keep = emptySet())
        assertEquals(setOf(1L, 2L, 3L), small.learnRoll.map { it.id }.toSet())
    }
}
