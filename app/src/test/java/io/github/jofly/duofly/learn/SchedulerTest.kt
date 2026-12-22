package io.github.jofly.duofly.learn

import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SchedulerTest {
    private val now = 1_800_000_000_000L
    private val hour = 3_600_000L
    private val day = 24 * hour

    private fun scheduler(seed: Int = 1) = Scheduler(Random(seed))

    /** Ungefährer Abstand in Bildern; Tage zählen dabei als sehr viele Bilder. */
    private fun distance(memory: Memory): Double =
        memory.dueStep?.toDouble() ?: ((memory.dueAt!! - now) / day.toDouble() * 1000)

    private fun averageDistance(rating: Int): Double =
        (1..300).map { distance(scheduler(it).rate(rating, null, step = 0, now = now)) }.average()

    @Test
    fun `je schlechter gewusst, desto schneller kommt das Bild wieder`() {
        val distances = (1..10).map(::averageDistance)
        distances.zipWithNext().forEach { (worse, better) ->
            assertTrue("$worse sollte nicht größer sein als $better", worse <= better * 1.1)
        }
        assertTrue("1 kommt nach wenigen Bildern wieder", distances.first() < 8)
        assertTrue("10 bleibt wochenlang weg", distances.last() > 20 * 1000)
    }

    @Test
    fun `die Abstände sind unregelmäßig`() {
        val distances = (1..200).map { scheduler(it).rate(1, null, step = 100, now = now).dueStep!! - 100 }
        assertTrue("nur ${distances.toSet()}", distances.toSet().size >= 4)
        assertTrue("nie sofort wieder", distances.all { it >= 3 })
    }

    @Test
    fun `nicht gewusst holt auch ein sicheres Bild in den kleinen Umlauf zurück`() {
        val safe = Memory(rating = 10, stage = 8, dueStep = null, dueAt = now, ratedAt = now - 80 * day)
        val lapsed = scheduler().rate(1, safe, step = 50, now = now)
        assertEquals(0, lapsed.stage)
        assertNotNull(lapsed.dueStep)
        assertNull(lapsed.dueAt)
    }

    @Test
    fun `halb gewusst schiebt ein wackliges Bild nicht weiter weg`() {
        val shaky = Memory(rating = 1, stage = 0, dueStep = 5, dueAt = null, ratedAt = now - hour)
        assertEquals(0, scheduler().rate(5, shaky, step = 5, now = now).stage)
    }

    @Test
    fun `kurz nach dem Nichtwissen steigt ein Bild nur schrittweise auf`() {
        var memory = scheduler().rate(1, null, step = 0, now = now)
        val stages = (1..4).map {
            memory = scheduler(it).rate(8, memory, step = it * 10L, now = now + it * 60_000L)
            memory.stage
        }
        assertEquals(listOf(2, 4, 6, 8), stages)
    }

    @Test
    fun `nach einer Pause zählt sicheres Wissen sofort`() {
        val shaky = Memory(rating = 2, stage = 0, dueStep = 5, dueAt = null, ratedAt = now - 3 * day)
        assertEquals(6, scheduler().rate(9, shaky, step = 5, now = now).stage)
    }

    @Test
    fun `mehrfach sicher gewusst wird immer seltener gezeigt, aber nie endlos aufgeschoben`() {
        var memory = scheduler().rate(10, null, step = 0, now = now)
        var time = now
        repeat(10) {
            time = memory.dueAt!!
            val next = scheduler(it).rate(10, memory, step = 0, now = time)
            assertTrue(next.stage >= memory.stage)
            memory = next
        }
        assertTrue(memory.dueAt!! - time < 300 * day)
    }

    @Test
    fun `Wiederholungen blockieren neue Bilder nicht`() {
        assertTrue((1..200).none { scheduler(it).prefersReview(reviewsInARow = 3) })
        val share = (1..2000).count { scheduler(it).prefersReview(reviewsInARow = 0) } / 2000.0
        assertTrue("Anteil $share", share in 0.6..0.8)
    }

    @Test
    fun `die Vorschau nennt Bilder oder Zeit in verständlichen Einheiten`() {
        fun images(n: Long) = Memory(1, 0, dueStep = 10 + n, dueAt = null, ratedAt = now)
        fun time(millis: Long) = Memory(8, 5, dueStep = null, dueAt = now + millis, ratedAt = now)
        assertEquals("nach etwa 4 Bildern", Scheduler.describeReturn(images(4), step = 10, now = now))
        assertEquals("beim nächsten Bild", Scheduler.describeReturn(images(1), step = 10, now = now))
        assertEquals("in etwa einem Tag", Scheduler.describeReturn(time(26 * hour), step = 0, now = now))
        assertEquals("in etwa 7 Tagen", Scheduler.describeReturn(time(7 * day), step = 0, now = now))
        assertEquals("in etwa 5 Wochen", Scheduler.describeReturn(time(35 * day), step = 0, now = now))
        assertEquals("in etwa 6 Monaten", Scheduler.describeReturn(time(180 * day), step = 0, now = now))
    }
}
